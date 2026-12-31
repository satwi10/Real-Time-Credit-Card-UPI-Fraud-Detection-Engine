package com.project087.fraud.service;

import com.project087.fraud.entity.AuditEventEntity;
import com.project087.fraud.repository.AuditEventRepository;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;

@Service
public class AuditService {

    private final AuditEventRepository auditEventRepository;

    public AuditService(AuditEventRepository auditEventRepository) {
        this.auditEventRepository = auditEventRepository;
    }

    public String record(String requestId,
                         String actorEmail,
                         String action,
                         String entityType,
                         String entityId,
                         Map<String, Object> metadata) {
        String auditId = "aud-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        AuditEventEntity event = new AuditEventEntity();
        event.setAuditId(auditId);
        event.setRequestId(requestId);
        event.setActorEmail(actorEmail);
        event.setAction(action);
        event.setEntityType(entityType);
        event.setEntityId(entityId);
        event.setMetadataJson(metadata != null ? metadata : Map.of());
        auditEventRepository.save(event);
        return auditId;
    }
}
