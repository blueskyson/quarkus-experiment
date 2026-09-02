package com.example.demo.audit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

/**
 * Captures two {@code AuditLog} rows per request, correlated by
 * {@link #REQUEST_ID_MDC_KEY requestId} — transparently, no controller
 * annotations needed. A plain {@code @Component}: Spring Boot
 * auto-registers any {@code Filter} bean, so no manual wiring is required.
 *
 * <p>Written as two separate rows rather than one row filled in after the
 * fact: the {@code HTTP_REQUEST} row is saved <em>before</em>
 * {@code filterChain.doFilter} runs, so it survives even if the request
 * never finishes cleanly (an uncaught crash, a killed thread, the process
 * dying mid-request) — a single "log everything at the end" row would
 * silently vanish in exactly those cases, which is when an audit trail
 * matters most. The {@code HTTP_RESPONSE} row is saved afterwards, in a
 * {@code finally}, and carries the status/duration/body.
 *
 * <p>Response bodies are captured via {@link ContentCachingResponseWrapper},
 * with known-sensitive JSON fields masked and the result capped at
 * {@link #MAX_BODY_LENGTH} chars before it's stored.
 */
@Component
public class AuditFilter extends OncePerRequestFilter {

	private static final int MAX_BODY_LENGTH = 2000;
	private static final List<String> SENSITIVE_FIELDS = List.of("password", "token", "secret");

	private final AuditService auditService;

	public AuditFilter(AuditService auditService) {
		this.auditService = auditService;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
			throws ServletException, IOException {

		String requestId = UUID.randomUUID().toString();
		// Read by RepositoryAuditAspect on this same thread (synchronous
		// Spring MVC request handling) to correlate repository operations
		// triggered by this request with this same requestId.
		MDC.put("requestId", requestId);

		String method = request.getMethod();
		String uri = request.getRequestURI();

		AuditLog requestEvent = new AuditLog();
		requestEvent.setType("HTTP_REQUEST");
		requestEvent.setRequestId(requestId);
		requestEvent.setTimestamp(Instant.now());
		requestEvent.setHttpMethod(method);
		requestEvent.setUri(uri);
		auditService.save(requestEvent);

		ContentCachingResponseWrapper wrappedResponse = new ContentCachingResponseWrapper(response);

		long startNanos = System.nanoTime();
		try {
			filterChain.doFilter(request, wrappedResponse);
		}
		finally {
			long durationMs = (System.nanoTime() - startNanos) / 1_000_000;

			AuditLog responseEvent = new AuditLog();
			responseEvent.setType("HTTP_RESPONSE");
			responseEvent.setRequestId(requestId);
			responseEvent.setTimestamp(Instant.now());
			responseEvent.setHttpMethod(method);
			responseEvent.setUri(uri);
			responseEvent.setHttpStatus(wrappedResponse.getStatus());
			responseEvent.setDurationMs(durationMs);
			if (shouldCaptureBody(uri)) {
				responseEvent.setResponseBody(maskAndTruncate(wrappedResponse.getContentAsByteArray()));
			}
			auditService.save(responseEvent);

			// Must happen before the outer response is committed, or the
			// client gets an empty body — ContentCachingResponseWrapper only
			// buffers, it doesn't write through automatically.
			wrappedResponse.copyBodyToResponse();
			MDC.remove("requestId");
		}
	}

	// Only worth capturing our own JSON API responses: static pages (e.g.
	// app.html) just dump their HTML source as noise, and /api/audit-logs
	// capturing its own response would recursively embed prior audit rows,
	// growing every time the table is refreshed.
	private boolean shouldCaptureBody(String uri) {
		return uri.startsWith("/api/") && !uri.equals("/api/audit-logs");
	}

	private String maskAndTruncate(byte[] content) {
		if (content == null || content.length == 0) {
			return null;
		}
		String body = new String(content, 0, Math.min(content.length, MAX_BODY_LENGTH), StandardCharsets.UTF_8);
		for (String field : SENSITIVE_FIELDS) {
			body = body.replaceAll(
					"(?i)(\"" + Pattern.quote(field) + "\"\\s*:\\s*)\"[^\"]*\"",
					"$1\"***\"");
		}
		return content.length > MAX_BODY_LENGTH ? body + "...(truncated)" : body;
	}

}
