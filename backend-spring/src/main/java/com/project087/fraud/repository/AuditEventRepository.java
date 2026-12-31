package com.project087.fraud.repository;

import com.project087.fraud.entity.AuditEventEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditEventRepository extends JpaRepository<AuditEventEntity, Long> {
    Page<AuditEventEntity> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
