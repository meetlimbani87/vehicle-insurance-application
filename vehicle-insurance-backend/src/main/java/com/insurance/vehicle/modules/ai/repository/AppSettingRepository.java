package com.insurance.vehicle.modules.ai.repository;

import com.insurance.vehicle.modules.ai.entity.AppSetting;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppSettingRepository extends JpaRepository<AppSetting, String> {
}
