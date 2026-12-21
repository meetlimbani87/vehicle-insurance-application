package com.insurance.vehicle.modules.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.insurance.vehicle.common.exception.AiProviderException;
import com.insurance.vehicle.common.storage.InMemoryStoredFiles;
import com.insurance.vehicle.common.storage.StoredFile;
import com.insurance.vehicle.modules.ai.service.OpenAiDamageVisionClient;
import com.insurance.vehicle.modules.ai.service.OpenAiDamageVisionClient.VisionAnalysisResponse;
import com.insurance.vehicle.modules.ai.service.OpenAiHttpClient;
import com.insurance.vehicle.modules.claim.entity.Claim;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class OpenAiDamageVisionClientTest {

    private static final byte[] PNG = new byte[]{(byte) 0x89, 'P', 'N', 'G', 1, 2, 3, 4, 5, 6, 7, 8};

    private static final String REPLY = "{\"containsVehicle\":true,\"imageClear\":true,\"detectedMake\":\"Hyundai\",\"detectedModel\":\"Creta\","
            + "\"detectedRegistration\":\"GJ05AB1234\",\"photoConsistencyScore\":88,\"note\":\"front right damage\","
            + "\"damageItems\":[{\"component\":\"Front bumper\",\"location\":\"front\",\"damageType\":\"crack\",\"severity\":\"High\",\"confidence\":92,\"description\":\"cracked\"},"
            + "{\"component\":\"Right headlight\",\"location\":\"front-right\",\"damageType\":\"broken\",\"severity\":\"Medium\",\"confidence\":70,\"description\":\"broken\"}]}";

    private OpenAiHttpClient http;
    private InMemoryStoredFiles files;
    private OpenAiDamageVisionClient client;

    @BeforeEach
    void setUp() {
        files = new InMemoryStoredFiles();
        http = mock(OpenAiHttpClient.class);
        client = new OpenAiDamageVisionClient(new ObjectMapper(), http, files.service);
    }

    private String storePhoto(String name, boolean image) {
        String path = "claims/c1/photos/" + name;
        files.service.save(path, StoredFile.Kind.FILE, image ? "image/png" : "application/pdf", PNG);
        return "/uploads/" + path;
    }

    private Claim claim(List<String> photos) {
        return Claim.builder().claimNumber("CLM-1").description("front bumper hit").vehicleMake("Hyundai").vehicleModel("Creta")
                .photos(new ArrayList<>(photos)).build();
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> sentUserParts() {
        ArgumentCaptor<List<Map<String, Object>>> cap = ArgumentCaptor.forClass(List.class);
        verify(http).chatJson(eq("damage-vision"), cap.capture());
        return (List<Map<String, Object>>) cap.getValue().get(1).get("content");
    }

    @Test
    void anEncryptedPhotoIsDecryptedAndSentToTheAiAsAnImage() throws Exception {
        when(http.chatJson(eq("damage-vision"), any())).thenReturn(REPLY);
        client.analyzeDamagePhotos(claim(List.of(storePhoto("a.png", true))));

        List<Map<String, Object>> parts = sentUserParts();
        assertEquals("text", parts.get(0).get("type"));
        assertEquals("image_url", parts.get(1).get("type"));
        String url = (String) ((Map<?, ?>) parts.get(1).get("image_url")).get("url");
        assertEquals("data:image/png;base64," + Base64.getEncoder().encodeToString(PNG), url);
    }

    @Test
    void aStoredFileThatIsNotAnImageIsNotSentToTheAi() {
        VisionAnalysisResponse r = client.analyzeDamagePhotos(claim(List.of(storePhoto("report.pdf", false))));
        assertEquals(0, r.getPhotosAnalysed());
        verifyNoInteractions(http);
    }

    @Test
    void parsesTheVehicleFindingsAndTheComponentLevelDamage() throws Exception {
        when(http.chatJson(eq("damage-vision"), any())).thenReturn(REPLY);
        VisionAnalysisResponse r = client.analyzeDamagePhotos(claim(List.of(storePhoto("a.png", true))));
        assertEquals(1, r.getPhotosAnalysed());
        assertTrue(r.getContainsVehicle());
        assertTrue(r.getImageClear());
        assertEquals("Hyundai", r.getDetectedMake());
        assertEquals("GJ05AB1234", r.getDetectedRegistration());
        assertEquals(88, r.getPhotoConsistencyScore());
        assertEquals(2, r.getDamageItems().size());
        assertEquals("Front bumper", r.getDamageItems().get(0).getComponent());
        assertEquals(92, r.getDamageItems().get(0).getConfidence());
        assertNull(r.getDamageItems().get(0).getVerification());
    }

    @Test
    void aNonVehicleReplyIsPassedThroughAsFalse() throws Exception {
        when(http.chatJson(eq("damage-vision"), any())).thenReturn("{\"containsVehicle\":false,\"imageClear\":true,\"damageItems\":[]}");
        VisionAnalysisResponse r = client.analyzeDamagePhotos(claim(List.of(storePhoto("a.png", true))));
        assertFalse(r.getContainsVehicle());
        assertTrue(r.getDamageItems().isEmpty());
    }

    @Test
    void missingFieldsStayUnknownInsteadOfBeingInvented() throws Exception {
        when(http.chatJson(eq("damage-vision"), any())).thenReturn("{\"damageItems\":[]}");
        VisionAnalysisResponse r = client.analyzeDamagePhotos(claim(List.of(storePhoto("a.png", true))));
        assertNull(r.getContainsVehicle());
        assertNull(r.getImageClear());
        assertNull(r.getPhotoConsistencyScore());
    }

    @Test
    void noPhotos_noAiCall_andAnEmptyResult() {
        VisionAnalysisResponse r = client.analyzeDamagePhotos(claim(List.of()));
        assertEquals(0, r.getPhotosAnalysed());
        verifyNoInteractions(http);
    }

    @Test
    void photosThatAreNotInTheDatabase_noAiCall_andAnEmptyResult() {
        VisionAnalysisResponse r = client.analyzeDamagePhotos(claim(List.of("/uploads/claims/c1/photos/missing.png")));
        assertEquals(0, r.getPhotosAnalysed());
        verifyNoInteractions(http);
    }

    @Test
    void atMostThreePhotosAreSent() throws Exception {
        when(http.chatJson(eq("damage-vision"), any())).thenReturn(REPLY);
        List<String> five = new ArrayList<>();
        for (int i = 0; i < 5; i++) five.add(storePhoto("p" + i + ".png", true));
        VisionAnalysisResponse r = client.analyzeDamagePhotos(claim(five));
        assertEquals(3, r.getPhotosAnalysed());
        assertEquals(4, sentUserParts().size());
    }

    @Test
    void anUnreadableReplyIsAnError() throws Exception {
        when(http.chatJson(eq("damage-vision"), any())).thenReturn("this is not json");
        assertThrows(AiProviderException.class, () -> client.analyzeDamagePhotos(claim(List.of(storePhoto("a.png", true)))));
    }

    @Test
    void aProviderFailureIsNotHidden() throws Exception {
        when(http.chatJson(eq("damage-vision"), any())).thenThrow(new AiProviderException("Gemini returned HTTP 503."));
        AiProviderException e = assertThrows(AiProviderException.class, () -> client.analyzeDamagePhotos(claim(List.of(storePhoto("a.png", true)))));
        assertTrue(e.getMessage().contains("503"));
    }
}
