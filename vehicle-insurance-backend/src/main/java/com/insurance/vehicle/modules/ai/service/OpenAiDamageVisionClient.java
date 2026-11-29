package com.insurance.vehicle.modules.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.insurance.vehicle.common.exception.AiProviderException;
import com.insurance.vehicle.common.storage.FileEncryptionService;
import com.insurance.vehicle.modules.ai.assessment.ClaimAssessment;
import com.insurance.vehicle.modules.ai.dto.VisualDamagePointDto;
import com.insurance.vehicle.modules.claim.entity.Claim;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;

@Service
public class OpenAiDamageVisionClient {
    private static final Logger log = LoggerFactory.getLogger(OpenAiDamageVisionClient.class);

    private static final String VISION_SYSTEM_PROMPT = """
        You are a vehicle damage inspector looking at accident photographs submitted with an insurance claim.

        Look only at what is visible in the photographs. Compare them with the claim description.

        Rules:
        - Do NOT say or imply that a photograph proves the accident happened or who was at fault.
        - If the image does not show a motor vehicle, set containsVehicle to false and return no damage items.
        - If the image is too dark, blurred or cropped to inspect, set imageClear to false.
        - Report a registration number ONLY if it is clearly readable. Never guess one.
        - Report make and model only if you can identify them visually; otherwise return null.
        - Only list damage you can actually see. Give an honest confidence (0-100) for each item.

        Return ONLY a JSON object with this exact shape:
        {
          "containsVehicle": true or false,
          "imageClear": true or false,
          "detectedMake": "string or null",
          "detectedModel": "string or null",
          "detectedRegistration": "string or null",
          "photoConsistencyScore": integer 0 to 100 (how well the visible damage fits the description),
          "note": "short plain-language remark about the photos",
          "damageItems": [
            {
              "component": "e.g. Front bumper, Right front fender, Right headlight",
              "location": "front | rear | left | right | front-left | front-right | rear-left | rear-right | roof | underbody | unknown",
              "damageType": "crack | dent | scratch | broken | detached | deformation | paint damage | other",
              "severity": "Low | Medium | High | Critical",
              "confidence": integer 0 to 100,
              "description": "what is visible"
            }
          ]
        }
        """;

    @Value("${app.upload.dir:uploads}")
    private String uploadDir;

    private final ObjectMapper objectMapper;
    private final OpenAiHttpClient openAi;
    private final FileEncryptionService encryption;

    public OpenAiDamageVisionClient(ObjectMapper objectMapper, OpenAiHttpClient openAi, FileEncryptionService encryption) {
        this.objectMapper = objectMapper;
        this.openAi = openAi;
        this.encryption = encryption;
    }

    public VisionAnalysisResponse analyzeDamagePhotos(Claim claim) {
        List<String> photos = claim.getPhotos();
        if (photos == null || photos.isEmpty()) {
            return emptyResult();
        }

        List<Map<String, Object>> userContent = new ArrayList<>();
        userContent.add(Map.of(
                "type", "text",
                "text", "Claim Description: " + claim.getDescription()
                        + "\nVehicle: " + claim.getVehicleMake() + " " + claim.getVehicleModel()));

        int count = 0;
        for (String photoUrl : photos) {
            if (count >= 3) break;
            String base64Image = encodeFileToBase64(photoUrl);
            if (base64Image != null) {
                userContent.add(Map.of("type", "image_url", "image_url", Map.of("url", base64Image)));
                count++;
            }
        }
        if (count == 0) {
            log.warn("Claim {} has photos but none could be read from disk; skipping vision analysis.", claim.getClaimNumber());
            return emptyResult();
        }

        List<Map<String, Object>> messages = List.of(
                Map.of("role", "system", "content", VISION_SYSTEM_PROMPT),
                Map.of("role", "user", "content", userContent));

        String rawJson = openAi.chatJson("damage-vision", messages);
        try {
            JsonNode json = objectMapper.readTree(rawJson);
            Integer score = json.hasNonNull("photoConsistencyScore") ? json.path("photoConsistencyScore").asInt() : null;
            List<ClaimAssessment.DamageItem> items = new ArrayList<>();
            List<VisualDamagePointDto> points = new ArrayList<>();
            for (JsonNode p : json.path("damageItems")) {
                Integer conf = p.hasNonNull("confidence") ? p.path("confidence").asInt() : null;
                items.add(ClaimAssessment.DamageItem.builder()
                        .component(p.path("component").asText(null)).location(p.path("location").asText(null))
                        .damageType(p.path("damageType").asText(null)).severity(p.path("severity").asText(null))
                        .confidence(conf).description(p.path("description").asText(null)).build());
                points.add(VisualDamagePointDto.builder()
                        .area(p.path("component").asText(null)).severity(p.path("severity").asText(null))
                        .visualConfidence(conf).description(p.path("description").asText(null)).detectedFromPhoto("Uploaded photos").build());
            }
            return VisionAnalysisResponse.builder()
                    .photoConsistencyScore(score).visualDamagePoints(points).damageItems(items)
                    .photosAnalysed(count)
                    .containsVehicle(json.hasNonNull("containsVehicle") ? json.path("containsVehicle").asBoolean() : null)
                    .imageClear(json.hasNonNull("imageClear") ? json.path("imageClear").asBoolean() : null)
                    .detectedMake(json.path("detectedMake").asText(null)).detectedModel(json.path("detectedModel").asText(null))
                    .detectedRegistration(json.path("detectedRegistration").asText(null))
                    .note(json.path("note").asText(null)).build();
        } catch (Exception e) {
            throw new AiProviderException("AI returned a photo analysis that could not be read: " + e.getMessage(), e);
        }
    }

    private VisionAnalysisResponse emptyResult() {
        return VisionAnalysisResponse.builder().photoConsistencyScore(null).visualDamagePoints(new ArrayList<>()).build();
    }

    private String encodeFileToBase64(String photoUrl) {
        try {
            String filename = photoUrl;
            if (filename.contains("/uploads/")) {
                filename = filename.substring(filename.indexOf("/uploads/") + 9);
            } else if (filename.contains("/api/uploads/")) {
                filename = filename.substring(filename.indexOf("/api/uploads/") + 13);
            }
            Path filePath = Paths.get(uploadDir, filename);
            File file = filePath.toFile();
            if (file.exists() && file.isFile()) {
                byte[] bytes = encryption.readDecrypted(filePath);
                String base64 = Base64.getEncoder().encodeToString(bytes);
                String mimeType = filename.endsWith(".png") ? "image/png" : "image/jpeg";
                return "data:" + mimeType + ";base64," + base64;
            }
        } catch (Exception e) {
            log.debug("Could not encode photo file to base64: {}", e.getMessage());
        }
        return null;
    }

    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class VisionAnalysisResponse {
        private Integer photoConsistencyScore;
        private List<VisualDamagePointDto> visualDamagePoints;
        private int photosAnalysed;
        private Boolean containsVehicle;
        private Boolean imageClear;
        private String detectedMake;
        private String detectedModel;
        private String detectedRegistration;
        private String note;
        private List<ClaimAssessment.DamageItem> damageItems;
    }
}
