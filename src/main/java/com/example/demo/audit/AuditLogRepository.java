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

	// Sorted by timestamp, not id: each row is written via a separate
	// @Async call, dispatched across a multi-threaded executor, so rows can
	// commit (and get their auto-increment id) in a different order than
	// they were logically created in — sorting by id could then show e.g. a
	// REPOSITORY row's write racing ahead of the HTTP_REQUEST row that
	// logically preceded it. id is kept as a tiebreaker for rows with the
	// same millisecond timestamp.
	List<AuditLog> findTop50ByOrderByTimestampDescIdDesc();

}
