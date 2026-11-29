package com.insurance.vehicle.modules.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.insurance.vehicle.common.exception.AiProviderException;
import com.insurance.vehicle.modules.ai.entity.AiUsageLog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Component
public class OpenAiHttpClient {
    private static final Logger log = LoggerFactory.getLogger(OpenAiHttpClient.class);

    private static final Set<Integer> RETRYABLE = Set.of(429, 500, 502, 503, 504, 529);
    private static final long[] BACKOFF_MS = {1000, 3000};
    private static final int CLAUDE_MAX_TOKENS = 8192;
    private static final Pattern KEY_LIKE = Pattern.compile("(sk-[A-Za-z0-9_\\-*.]{6,}|AIza[A-Za-z0-9_\\-*]{6,}|AQ\\.[A-Za-z0-9_\\-*]{6,})");

    private final ObjectMapper objectMapper;
    private final AiKeyConfigService keyConfig;
    private final AiUsageService usageService;
    private final RestTemplate restTemplate;

    public OpenAiHttpClient(ObjectMapper objectMapper, AiKeyConfigService keyConfig, AiUsageService usageService) {
        this.objectMapper = objectMapper;
        this.keyConfig = keyConfig;
        this.usageService = usageService;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10_000);
        factory.setReadTimeout(120_000);
        this.restTemplate = new RestTemplate(factory);
    }

    public String providerLabel() {
        return keyConfig.isConfigured() ? keyConfig.getProvider().toLowerCase() + "-" + keyConfig.getModel() : "not-configured";
    }

    public String chatJson(String feature, List<Map<String, Object>> messages) {
        String key = keyConfig.getApiKey();
        if (key == null || key.isBlank()) {
            throw new AiProviderException("AI is not configured. Add an AI API key (OpenAI, Gemini or Claude) in the Admin Dashboard AI settings.");
        }
        String provider = keyConfig.getProvider();
        String model = keyConfig.getModel();
        boolean claude = AiKeyConfigService.CLAUDE.equals(provider);

        long started = System.currentTimeMillis();
        AiUsageLog.AiUsageLogBuilder entry = AiUsageLog.builder().feature(feature).provider(provider).model(model);

        try {
            HttpEntity<String> request = claude ? claudeRequest(key, model, messages) : openAiStyleRequest(key, model, messages);
            ResponseEntity<String> response = sendWithRetry(keyConfig.getChatUrl(), request);
            applyRateLimit(entry, response.getHeaders(), claude);

            JsonNode root = objectMapper.readTree(response.getBody());
            int prompt, completion;
            String content;
            if (claude) {
                prompt = root.path("usage").path("input_tokens").asInt(0);
                completion = root.path("usage").path("output_tokens").asInt(0);
                content = extractJson(claudeText(root));
            } else {
                prompt = root.path("usage").path("prompt_tokens").asInt(0);
                completion = root.path("usage").path("completion_tokens").asInt(0);
                content = root.path("choices").path(0).path("message").path("content").asText("");
            }
            int total = claude ? prompt + completion : root.path("usage").path("total_tokens").asInt(prompt + completion);

            usageService.record(entry.promptTokens(prompt).completionTokens(completion).totalTokens(total)
                    .success(!content.isBlank())
                    .errorMessage(content.isBlank() ? provider + " returned an empty response." : null)
                    .durationMs((int) (System.currentTimeMillis() - started)).build());

            if (content.isBlank()) {
                throw new AiProviderException(provider + " returned an empty response.");
            }
            return content;
        } catch (HttpStatusCodeException e) {
            applyRateLimit(entry, e.getResponseHeaders(), claude);
            String msg = explain(e, provider, key);
            fail(entry, started, msg);
            throw new AiProviderException(msg, e);
        } catch (AiProviderException e) {
            throw e;
        } catch (RestClientException | java.io.IOException e) {
            String msg = "Could not reach " + provider + ": " + scrub(e.getMessage(), key);
            fail(entry, started, msg);
            throw new AiProviderException(msg, e);
        }
    }

    private ResponseEntity<String> sendWithRetry(String url, HttpEntity<String> request) {
        for (int attempt = 0; ; attempt++) {
            try {
                return restTemplate.exchange(url, HttpMethod.POST, request, String.class);
            } catch (HttpStatusCodeException e) {
                if (!RETRYABLE.contains(e.getStatusCode().value()) || attempt >= BACKOFF_MS.length) throw e;
                log.info("AI provider returned {} (attempt {}); retrying", e.getStatusCode().value(), attempt + 1);
            } catch (ResourceAccessException e) {
                if (attempt >= BACKOFF_MS.length) throw e;
                log.info("AI provider unreachable (attempt {}); retrying", attempt + 1);
            }
            pause(BACKOFF_MS[attempt]);
        }
    }

    private void pause(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new AiProviderException("The AI request was interrupted.");
        }
    }

    private HttpEntity<String> openAiStyleRequest(String key, String model, List<Map<String, Object>> messages) throws java.io.IOException {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("model", model);
        body.set("messages", objectMapper.valueToTree(messages));
        body.put("temperature", 0.0);
        body.set("response_format", objectMapper.createObjectNode().put("type", "json_object"));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(key.trim());
        return new HttpEntity<>(objectMapper.writeValueAsString(body), headers);
    }

    private HttpEntity<String> claudeRequest(String key, String model, List<Map<String, Object>> messages) throws java.io.IOException {
        StringBuilder system = new StringBuilder();
        ArrayNode out = objectMapper.createArrayNode();

        for (Map<String, Object> m : messages) {
            String role = String.valueOf(m.get("role"));
            Object content = m.get("content");
            if ("system".equals(role)) {
                if (system.length() > 0) system.append("\n\n");
                system.append(content);
                continue;
            }
            ArrayNode blocks = objectMapper.createArrayNode();
            if (content instanceof String text) {
                blocks.add(objectMapper.createObjectNode().put("type", "text").put("text", text));
            } else if (content instanceof List<?> parts) {
                for (Object p : parts) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> part = (Map<String, Object>) p;
                    if ("text".equals(part.get("type"))) {
                        blocks.add(objectMapper.createObjectNode().put("type", "text").put("text", String.valueOf(part.get("text"))));
                    } else if ("image_url".equals(part.get("type"))) {
                        @SuppressWarnings("unchecked")
                        String dataUri = String.valueOf(((Map<String, Object>) part.get("image_url")).get("url"));
                        int semi = dataUri.indexOf(';');
                        int comma = dataUri.indexOf(',');
                        if (dataUri.startsWith("data:") && semi > 0 && comma > semi) {
                            ObjectNode source = objectMapper.createObjectNode()
                                    .put("type", "base64")
                                    .put("media_type", dataUri.substring(5, semi))
                                    .put("data", dataUri.substring(comma + 1));
                            blocks.add(objectMapper.createObjectNode().put("type", "image").set("source", source));
                        }
                    }
                }
            }
            out.add(objectMapper.createObjectNode().put("role", role).set("content", blocks));
        }

        ObjectNode body = objectMapper.createObjectNode();
        body.put("model", model);
        body.put("max_tokens", CLAUDE_MAX_TOKENS);
        if (system.length() > 0) body.put("system", system.toString());
        body.set("messages", out);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("x-api-key", key.trim());
        headers.set("anthropic-version", "2023-06-01");
        return new HttpEntity<>(objectMapper.writeValueAsString(body), headers);
    }

    private String claudeText(JsonNode root) {
        StringBuilder sb = new StringBuilder();
        for (JsonNode block : root.path("content")) {
            if ("text".equals(block.path("type").asText())) sb.append(block.path("text").asText(""));
        }
        return sb.toString();
    }

    private String extractJson(String text) {
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        return (start >= 0 && end > start) ? text.substring(start, end + 1) : text.trim();
    }

    private void fail(AiUsageLog.AiUsageLogBuilder entry, long started, String message) {
        log.warn("AI call failed: {}", message);
        usageService.record(entry.success(false).errorMessage(message)
                .durationMs((int) (System.currentTimeMillis() - started)).build());
    }

    private String explain(HttpStatusCodeException e, String provider, String key) {
        int code = e.getStatusCode().value();
        if (code == 401 || code == 403) {
            return provider + " rejected the API key (" + code + "). Check the key, and that it belongs to " + provider + ".";
        }
        String detail = null;
        try {
            JsonNode errBody = objectMapper.readTree(e.getResponseBodyAsString());
            if (errBody.isArray() && errBody.size() > 0) errBody = errBody.get(0);
            detail = errBody.path("error").path("message").asText(null);
        } catch (Exception ignored) {
        }
        String prefix = switch (code) {
            case 429 -> provider + " rate limit or quota exceeded (429).";
            case 400 -> provider + " rejected the request (400).";
            case 404 -> provider + " could not find that model (404).";
            default -> provider + " returned HTTP " + code + ".";
        };
        return detail != null ? prefix + " " + scrub(detail, key) : prefix;
    }

    private String scrub(String text, String key) {
        if (text == null) return "";
        String out = text;
        if (key != null && !key.isBlank()) out = out.replace(key.trim(), "[hidden]");
        return KEY_LIKE.matcher(out).replaceAll("[hidden]");
    }

    private void applyRateLimit(AiUsageLog.AiUsageLogBuilder entry, HttpHeaders h, boolean claude) {
        if (h == null) return;
        String p = claude ? "anthropic-ratelimit-" : "x-ratelimit-";
        String limReq = claude ? "requests-limit" : "limit-requests";
        String remReq = claude ? "requests-remaining" : "remaining-requests";
        String limTok = claude ? "tokens-limit" : "limit-tokens";
        String remTok = claude ? "tokens-remaining" : "remaining-tokens";
        String rstReq = claude ? "requests-reset" : "reset-requests";
        String rstTok = claude ? "tokens-reset" : "reset-tokens";
        entry.limitRequests(intHeader(h, p + limReq))
             .remainingRequests(intHeader(h, p + remReq))
             .limitTokens(intHeader(h, p + limTok))
             .remainingTokens(intHeader(h, p + remTok))
             .resetRequests(shorten(h.getFirst(p + rstReq)))
             .resetTokens(shorten(h.getFirst(p + rstTok)));
    }

    private String shorten(String v) {
        return v == null ? null : (v.length() > 30 ? v.substring(0, 30) : v);
    }

    private Integer intHeader(HttpHeaders h, String name) {
        String v = h.getFirst(name);
        if (v == null) return null;
        try {
            return Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
