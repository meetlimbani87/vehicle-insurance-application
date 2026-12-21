package com.insurance.vehicle.modules.audit.service;

import com.insurance.vehicle.common.enums.AuditAction;
import com.insurance.vehicle.modules.audit.dto.AuditLogResponse;
import com.insurance.vehicle.modules.user.entity.User;

import java.util.List;

public interface AuditLogService {
    void record(User actor, AuditAction action, String entity, String entityId, String ipAddress);

    List<AuditLogResponse> getAllLogs();
}
