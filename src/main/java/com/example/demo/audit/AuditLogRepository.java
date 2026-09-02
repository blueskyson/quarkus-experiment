package com.example.demo.audit;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Explicitly excluded from {@link RepositoryAuditAspect}'s pointcut (it
 * checks {@code pjp.getTarget() instanceof AuditLogRepository}) to avoid
 * auditing the act of writing an audit record — otherwise every save here
 * would trigger another audit event, forever.
 */
public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

	List<AuditLog> findTop50ByOrderByIdDesc();

}
