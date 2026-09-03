package com.example.demo.audit;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Read-only view over the audit trail, for app.html's audit log table. */
@RestController
public class AuditLogController {

	private final AuditLogRepository auditLogRepository;

	public AuditLogController(AuditLogRepository auditLogRepository) {
		this.auditLogRepository = auditLogRepository;
	}

	@GetMapping("/api/audit-logs")
	public List<AuditLog> recent() {
		return auditLogRepository.findTop50ByOrderByTimestampDescIdDesc();
	}

}
