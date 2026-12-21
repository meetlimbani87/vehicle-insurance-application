package com.insurance.vehicle.modules.audit.service;

import com.insurance.vehicle.common.enums.AuditAction;
import com.insurance.vehicle.modules.audit.dto.AuditLogResponse;
import com.insurance.vehicle.modules.audit.entity.AuditLog;
import com.insurance.vehicle.modules.audit.repository.AuditLogRepository;
import com.insurance.vehicle.modules.user.entity.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class AuditLogServiceImpl implements AuditLogService {
    private final AuditLogRepository auditLogRepository;

    public AuditLogServiceImpl(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Override
    @Transactional
    public void record(User actor, AuditAction action, String entity, String entityId, String ipAddress) {
        AuditLog log = AuditLog.builder()
                .user(actor)
                .userName(actor.getName())
                .action(action)
                .entity(entity)
                .entityId(entityId)
                .ipAddress(ipAddress)
                .build();

        auditLogRepository.save(log);
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.List<AuditLogResponse> getAllLogs() {
        return auditLogRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(this::toResponse)
                .toList();
    }

    private AuditLogResponse toResponse(AuditLog log) {
        UUID userId = log.getUser() != null ? log.getUser().getId() : null;
        return new AuditLogResponse(
                log.getId().toString(),
                log.getCreatedAt().toString(),
                userId != null ? userId.toString() : null,
                log.getUserName(),
                log.getAction().name(),
                log.getEntity(),
                log.getEntityId(),
                log.getIpAddress()
        );
    }
}
