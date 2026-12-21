package com.insurance.vehicle.modules.ai;

import com.insurance.vehicle.modules.ai.dto.PolicyExtractionResult;
import com.insurance.vehicle.modules.ai.repository.AppSettingRepository;
import com.insurance.vehicle.modules.ai.service.AiModeService;
import com.insurance.vehicle.modules.ai.service.LocalPolicyExtractor;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class LocalModeTest {
    private AiModeService modeService(String stored) {
        AppSettingRepository repo = mock(AppSettingRepository.class);
        when(repo.findById("ai.mode")).thenReturn(stored == null ? Optional.empty()
                : Optional.of(com.insurance.vehicle.modules.ai.entity.AppSetting.builder().key("ai.mode").value(stored).build()));
        return new AiModeService(repo);
    }

    @Test
    void defaultsToApi_andUserCanAskForLocalPerRequest() {
        AiModeService s = modeService(null);
        assertEquals("api", s.getDefaultMode());
        assertFalse(s.useLocal(null));
        assertFalse(s.useLocal("api"));
        assertTrue(s.useLocal("local"));
    }

    @Test
    void whenAdminSetsLocal_everythingRunsLocal() {
        AiModeService s = modeService("local");
        assertTrue(s.useLocal(null));
        assertTrue(s.useLocal("api"));
    }

    @Test
    void settingModeIsSavedAndValidated() {
        AppSettingRepository repo = mock(AppSettingRepository.class);
        AiModeService s = new AiModeService(repo);
        s.setDefaultMode("LOCAL");
        verify(repo).save(any());
        assertEquals("local", s.getDefaultMode());
        assertThrows(IllegalArgumentException.class, () -> s.setDefaultMode("turbo"));
    }

    @Test
    void localPolicyExtractor_readsKnownFormats_andAlwaysWarnsAboutAccuracy() {
        String text = "Policy Number: POL-12345\nInsurance Company: Acme General\nPolicyholder: Rahul Mehta\n"
                + "Registration Number: GJ05AB1234\nMake: Maruti\nModel: Swift\nYear: 2022\n"
                + "Start Date: 2026-01-01\nEnd Date: 2026-12-31\nPremium: 15000\n";
        PolicyExtractionResult r = new LocalPolicyExtractor().extract(text);
        assertEquals("POL-12345", r.getPolicyNumber());
        assertEquals("2026-01-01", r.getCoverage().getStartDate());
        assertEquals("local", r.getSource());
        assertTrue(r.getWarnings().get(0).contains("80%"));
    }

    @Test
    void localPolicyExtractor_withNoText_returnsEmptyResultWithWarning() {
        PolicyExtractionResult r = new LocalPolicyExtractor().extract("   ");
        assertNull(r.getPolicyNumber());
        assertEquals("local", r.getSource());
        assertFalse(r.getWarnings().isEmpty());
    }
}
