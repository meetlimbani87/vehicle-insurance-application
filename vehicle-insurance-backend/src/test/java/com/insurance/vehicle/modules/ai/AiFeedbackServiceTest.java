package com.insurance.vehicle.modules.ai;

import com.insurance.vehicle.modules.ai.entity.AiFeedback;
import com.insurance.vehicle.modules.ai.repository.AiFeedbackRepository;
import com.insurance.vehicle.modules.ai.service.AiFeedbackService;
import com.insurance.vehicle.modules.claim.entity.Claim;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AiFeedbackServiceTest {
    @Mock
    private AiFeedbackRepository repository;

    @InjectMocks
    private AiFeedbackService service;

    private List<AiFeedback> rows(int count, String decision, int aiProbability) {
        List<AiFeedback> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            list.add(AiFeedback.builder()
                    .claim(Claim.builder().id(UUID.randomUUID()).description("desc " + i).build())
                    .aiEligibility("Eligible")
                    .aiProbability(aiProbability)
                    .decision(decision)
                    .agreed("Approved".equals(decision))
                    .build());
        }
        return list;
    }

    @Test
    void calibrate_withTooLittleFeedback_changesNothing() {
        when(repository.findAllByOrderByUpdatedAtDesc(any(Pageable.class))).thenReturn(rows(9, "Rejected", 90));
        assertEquals(0.90, service.calibrate(0.90, "Eligible"), 1e-9);
    }

    @Test
    void calibrate_withTonsOfContraryFeedback_isCappedAtTenPoints() {
        when(repository.findAllByOrderByUpdatedAtDesc(any(Pageable.class))).thenReturn(rows(50, "Rejected", 90));
        double result = service.calibrate(0.90, "Eligible");
        assertEquals(0.80, result, 1e-9, "adjustment must never exceed 0.10");
        assertTrue(result > 0.5, "feedback must not flip a clear judgment");
    }

    @Test
    void calibrate_neverAdjustsIneligible() {
        lenient().when(repository.findAllByOrderByUpdatedAtDesc(any(Pageable.class))).thenReturn(rows(50, "Approved", 5));
        assertEquals(0.05, service.calibrate(0.05, "Ineligible"), 1e-9);
    }

    @Test
    void calibrate_whenHumansAgreeWithAi_staysPut() {
        when(repository.findAllByOrderByUpdatedAtDesc(any(Pageable.class))).thenReturn(rows(20, "Approved", 100));
        assertEquals(0.90, service.calibrate(0.90, "Eligible"), 1e-9);
    }

    @Test
    void promptContext_needsEnoughHistory() {
        when(repository.findAllByOrderByUpdatedAtDesc(any(Pageable.class))).thenReturn(rows(3, "Rejected", 90));
        assertNull(service.buildPromptContext(Claim.builder().id(UUID.randomUUID()).build()));
    }

    @Test
    void promptContext_listsAtMostThreeExamples_andTellsAiToJudgeOnEvidence() {
        when(repository.findAllByOrderByUpdatedAtDesc(any(Pageable.class))).thenReturn(rows(30, "Rejected", 90));
        String ctx = service.buildPromptContext(Claim.builder().id(UUID.randomUUID()).build());
        assertNotNull(ctx);
        assertEquals(3, ctx.lines().filter(l -> l.startsWith("- Claim")).count());
        assertTrue(ctx.contains("Do not change your verdict only because of past reviewer decisions"));
    }
}
