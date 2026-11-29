package com.insurance.vehicle.modules.ai.service;

import com.insurance.vehicle.modules.ai.entity.AppSetting;
import com.insurance.vehicle.modules.ai.repository.AppSettingRepository;
import org.springframework.stereotype.Service;

@Service
public class AiModeService {
    public static final String API = "api";
    public static final String LOCAL = "local";
    private static final String KEY = "ai.mode";

    private final AppSettingRepository repository;
    private volatile String cached;

    public AiModeService(AppSettingRepository repository) {
        this.repository = repository;
    }

    public String getDefaultMode() {
        String m = cached;
        if (m == null) {
            m = repository.findById(KEY).map(AppSetting::getValue).orElse(API);
            cached = m;
        }
        return m;
    }

    public void setDefaultMode(String mode) {
        String normalized = normalize(mode);
        if (normalized == null) {
            throw new IllegalArgumentException("Mode must be 'api' or 'local'");
        }
        repository.save(AppSetting.builder().key(KEY).value(normalized).build());
        cached = normalized;
    }

    public boolean useLocal(String requestedMode) {
        if (LOCAL.equals(getDefaultMode())) return true;
        return LOCAL.equals(normalize(requestedMode));
    }

    public static String normalize(String mode) {
        if (mode == null) return null;
        String m = mode.trim().toLowerCase();
        return (API.equals(m) || LOCAL.equals(m)) ? m : null;
    }
}
