package com.insurance.vehicle.modules.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.insurance.vehicle.common.exception.AiProviderException;
import com.insurance.vehicle.modules.ai.entity.AiUsageLog;
import com.insurance.vehicle.modules.ai.service.AiKeyConfigService;
import com.insurance.vehicle.modules.ai.service.AiUsageService;
import com.insurance.vehicle.modules.ai.service.OpenAiHttpClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class OpenAiHttpClientTest {

    private static final String OPENAI_OK = "{\"choices\":[{\"message\":{\"content\":\"{\\\"ok\\\":true}\"}}],"
            + "\"usage\":{\"prompt_tokens\":5,\"completion_tokens\":2,\"total_tokens\":7}}";

    private AiKeyConfigService keys;
    private AiUsageService usage;
    private OpenAiHttpClient client;
    private MockRestServiceServer server;

    private final List<Map<String, Object>> messages = List.of(
            Map.of("role", "system", "content", "be brief"),
            Map.of("role", "user", "content", "say hi"));

    @BeforeEach
    void setUp() {
        keys = new AiKeyConfigService();
        ReflectionTestUtils.setField(keys, "defaultApiKey", "");
        ReflectionTestUtils.setField(keys, "defaultOpenAiModel", "gpt-4o-mini");
        ReflectionTestUtils.setField(keys, "defaultGeminiModel", "gemini-x");
        ReflectionTestUtils.setField(keys, "defaultClaudeModel", "claude-x");
        usage = mock(AiUsageService.class);
        client = new OpenAiHttpClient(new ObjectMapper(), keys, usage);
        RestTemplate rt = new RestTemplate();
        ReflectionTestUtils.setField(client, "restTemplate", rt);
        server = MockRestServiceServer.bindTo(rt).build();
    }

    private AiUsageLog lastLog() {
        ArgumentCaptor<AiUsageLog> cap = ArgumentCaptor.forClass(AiUsageLog.class);
        verify(usage, atLeastOnce()).record(cap.capture());
        return cap.getValue();
    }

    @Test
    void notConfigured_failsWithoutAnyHttpCall() {
        AiProviderException e = assertThrows(AiProviderException.class, () -> client.chatJson("t", messages));
        assertTrue(e.getMessage().contains("not configured"));
        server.verify();
    }

    @Test
    void openAiStyleRequest_usesBearerKey_jsonMode_andLogsRealTokens() {
        keys.setConfig("openai", "gpt-test", "sk-test-abcdefghijkl");
        server.expect(requestTo("https://api.openai.com/v1/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer sk-test-abcdefghijkl"))
                .andExpect(jsonPath("$.model").value("gpt-test"))
                .andExpect(jsonPath("$.response_format.type").value("json_object"))
                .andRespond(withSuccess(OPENAI_OK, MediaType.APPLICATION_JSON));

        assertEquals("{\"ok\":true}", client.chatJson("policy-extraction", messages));

        AiUsageLog log = lastLog();
        assertTrue(log.isSuccess());
        assertEquals(7, log.getTotalTokens());
        assertEquals("policy-extraction", log.getFeature());
        server.verify();
    }

    @Test
    void geminiKey_goesToGoogleEndpoint_withItsCheapestDefaultModel() {
        keys.setConfig(null, null, "AQ.some-google-key-value");
        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/openai/chat/completions"))
                .andExpect(jsonPath("$.model").value("gemini-x"))
                .andRespond(withSuccess(OPENAI_OK, MediaType.APPLICATION_JSON));
        client.chatJson("t", messages);
        server.verify();
    }

    @Test
    void temporaryOverload503_isRetriedAndThenSucceeds() {
        keys.setConfig("openai", null, "sk-test-abcdefghijkl");
        server.expect(ExpectedCount.once(), requestTo("https://api.openai.com/v1/chat/completions")).andRespond(withStatus(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(ExpectedCount.once(), requestTo("https://api.openai.com/v1/chat/completions")).andRespond(withSuccess(OPENAI_OK, MediaType.APPLICATION_JSON));

        assertEquals("{\"ok\":true}", client.chatJson("t", messages));
        server.verify();
        verify(usage, times(1)).record(any());
    }

    @Test
    void persistent503_givesUpAfterThreeAttempts_withAReadableMessage() {
        keys.setConfig("openai", null, "sk-test-abcdefghijkl");
        server.expect(ExpectedCount.times(3), requestTo("https://api.openai.com/v1/chat/completions"))
                .andRespond(withStatus(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE));

        AiProviderException e = assertThrows(AiProviderException.class, () -> client.chatJson("t", messages));
        assertTrue(e.getMessage().contains("OpenAI returned HTTP 503"));
        assertFalse(lastLog().isSuccess());
        server.verify();
    }

    @Test
    void rejectedKey401_isNotRetried_andNeverEchoesTheProvidersKeyFragment() {
        keys.setConfig("openai", null, "sk-test-abcdefghijkl");
        server.expect(ExpectedCount.once(), requestTo("https://api.openai.com/v1/chat/completions"))
                .andRespond(withStatus(org.springframework.http.HttpStatus.UNAUTHORIZED).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":{\"message\":\"Incorrect API key provided: sk-test-abcd****ijkl\"}}"));

        AiProviderException e = assertThrows(AiProviderException.class, () -> client.chatJson("t", messages));
        assertTrue(e.getMessage().contains("rejected the API key"));
        assertFalse(e.getMessage().contains("sk-test"));
        assertFalse(lastLog().getErrorMessage().contains("sk-test"));
        server.verify();
    }

    @Test
    void keyAppearingInAnErrorBody_isScrubbedFromTheMessageAndTheLog() {
        keys.setConfig("openai", null, "sk-test-abcdefghijkl");
        server.expect(requestTo("https://api.openai.com/v1/chat/completions"))
                .andRespond(withStatus(org.springframework.http.HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":{\"message\":\"bad request made with sk-test-abcdefghijkl\"}}"));

        AiProviderException e = assertThrows(AiProviderException.class, () -> client.chatJson("t", messages));
        assertTrue(e.getMessage().contains("[hidden]"));
        assertFalse(e.getMessage().contains("abcdefghijkl"));
        assertFalse(lastLog().getErrorMessage().contains("abcdefghijkl"));
    }

    @Test
    void claude_usesNativeMessagesApi_withHeaders_systemPrompt_andExtractsTheJsonFromTheReply() {
        keys.setConfig("claude", null, "sk-ant-test-value-123456");
        String reply = "{\"content\":[{\"type\":\"text\",\"text\":\"Sure! {\\\"ok\\\": true} Hope that helps\"}],"
                + "\"usage\":{\"input_tokens\":10,\"output_tokens\":4}}";
        server.expect(requestTo("https://api.anthropic.com/v1/messages"))
                .andExpect(header("x-api-key", "sk-ant-test-value-123456"))
                .andExpect(header("anthropic-version", "2023-06-01"))
                .andExpect(jsonPath("$.model").value("claude-x"))
                .andExpect(jsonPath("$.system").value("be brief"))
                .andExpect(jsonPath("$.messages[0].role").value("user"))
                .andExpect(jsonPath("$.messages[0].content[0].text").value("say hi"))
                .andRespond(withSuccess(reply, MediaType.APPLICATION_JSON));

        assertEquals("{\"ok\": true}", client.chatJson("t", messages));
        assertEquals(14, lastLog().getTotalTokens());
        server.verify();
    }

    @Test
    void claude_convertsAnImageDataUriIntoABase64SourceBlock() {
        keys.setConfig("claude", null, "sk-ant-test-value-123456");
        List<Map<String, Object>> withImage = List.of(
                Map.of("role", "user", "content", List.of(
                        Map.of("type", "text", "text", "look"),
                        Map.of("type", "image_url", "image_url", Map.of("url", "data:image/png;base64,QUJD")))));
        server.expect(requestTo("https://api.anthropic.com/v1/messages"))
                .andExpect(jsonPath("$.messages[0].content[1].type").value("image"))
                .andExpect(jsonPath("$.messages[0].content[1].source.media_type").value("image/png"))
                .andExpect(jsonPath("$.messages[0].content[1].source.data").value("QUJD"))
                .andRespond(withSuccess("{\"content\":[{\"type\":\"text\",\"text\":\"{}\"}],\"usage\":{}}", MediaType.APPLICATION_JSON));
        client.chatJson("damage-vision", withImage);
        server.verify();
    }

    @Test
    void emptyReply_isAnErrorButTheSpentTokensAreStillLogged() {
        keys.setConfig("openai", null, "sk-test-abcdefghijkl");
        server.expect(requestTo("https://api.openai.com/v1/chat/completions"))
                .andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":\"\"}}],\"usage\":{\"total_tokens\":9}}", MediaType.APPLICATION_JSON));
        assertThrows(AiProviderException.class, () -> client.chatJson("t", messages));
        AiUsageLog log = lastLog();
        assertEquals(9, log.getTotalTokens());
        assertFalse(log.isSuccess());
    }
}
