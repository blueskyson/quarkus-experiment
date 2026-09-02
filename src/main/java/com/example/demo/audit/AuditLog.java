package com.example.demo.audit;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

/**
 * One row per audited event, correlated by {@link #requestId}. Per request,
 * {@link AuditFilter} writes two rows — {@code type="HTTP_REQUEST"} right
 * as the request arrives, {@code type="HTTP_RESPONSE"} once it completes —
 * plus zero or more {@code type="REPOSITORY"} rows in between, one per
 * intercepted save/delete call (written by {@link RepositoryAuditAspect}).
 * Fields that don't apply to a given {@link #type} are left null.
 */
@Entity
@Table(name = "audit_log")
public class AuditLog {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String requestId;
	private Instant timestamp;
	private String type; // "HTTP" or "REPOSITORY"

	// HTTP fields
	private String httpMethod;
	private String uri;
	private Integer httpStatus;
	private Long durationMs;

	@Lob
	private String responseBody; // sensitive fields masked, truncated — see AuditFilter

	// REPOSITORY fields
	private String operation; // INSERT / UPDATE / DELETE
	private String entityType;
	private String entityId;
	private String repositoryMethod;

	public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public String getRequestId() {
		return requestId;
	}

	public void setRequestId(String requestId) {
		this.requestId = requestId;
	}

	public Instant getTimestamp() {
		return timestamp;
	}

	public void setTimestamp(Instant timestamp) {
		this.timestamp = timestamp;
	}

	public String getType() {
		return type;
	}

	public void setType(String type) {
		this.type = type;
	}

	public String getHttpMethod() {
		return httpMethod;
	}

	public void setHttpMethod(String httpMethod) {
		this.httpMethod = httpMethod;
	}

	public String getUri() {
		return uri;
	}

	public void setUri(String uri) {
		this.uri = uri;
	}

	public Integer getHttpStatus() {
		return httpStatus;
	}

	public void setHttpStatus(Integer httpStatus) {
		this.httpStatus = httpStatus;
	}

	public Long getDurationMs() {
		return durationMs;
	}

	public void setDurationMs(Long durationMs) {
		this.durationMs = durationMs;
	}

	public String getResponseBody() {
		return responseBody;
	}

	public void setResponseBody(String responseBody) {
		this.responseBody = responseBody;
	}

	public String getOperation() {
		return operation;
	}

	public void setOperation(String operation) {
		this.operation = operation;
	}

	public String getEntityType() {
		return entityType;
	}

	public void setEntityType(String entityType) {
		this.entityType = entityType;
	}

	public String getEntityId() {
		return entityId;
	}

	public void setEntityId(String entityId) {
		this.entityId = entityId;
	}

	public String getRepositoryMethod() {
		return repositoryMethod;
	}

	public void setRepositoryMethod(String repositoryMethod) {
		this.repositoryMethod = repositoryMethod;
	}

}
