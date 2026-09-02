package com.example.demo.audit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Called from {@link AuditFilter} and {@link RepositoryAuditAspect}, always
 * from a different bean (never self-invoked), so both {@link Async} and
 * {@link Transactional} apply correctly via Spring's proxy.
 *
 * <p>{@code @Async} means the calling thread (an HTTP request thread) only
 * hands the event off and continues immediately — the actual DB write
 * happens on a separate thread pool, never blocking the request.
 *
 * <p>{@code REQUIRES_NEW} gives every audit write its own transaction,
 * independent of whatever business transaction (if any) is in progress on
 * the calling thread: an audit failure here cannot roll back business work,
 * and a business rollback does not undo an audit row already committed.
 */
@Service
public class AuditService {

	private static final Logger log = LoggerFactory.getLogger(AuditService.class);

	private final AuditLogRepository auditLogRepository;

	public AuditService(AuditLogRepository auditLogRepository) {
		this.auditLogRepository = auditLogRepository;
	}

	@Async
	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void save(AuditLog event) {
		try {
			auditLogRepository.save(event);
		}
		catch (Exception e) {
			// Audit failures must never surface to the business request that
			// triggered them (already long returned by the time this runs).
			log.warn("Failed to persist audit log ({}): {}", event.getType(), e.toString());
		}
	}

}
