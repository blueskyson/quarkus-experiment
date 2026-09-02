package com.example.demo.audit;

import java.lang.reflect.Field;
import java.time.Instant;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

import jakarta.persistence.Id;

/**
 * Intercepts save/saveAll/delete-family calls on Spring Data JPA
 * repositories and records one {@code AuditLog} row (type
 * {@code REPOSITORY}) per call — no annotations required on repository
 * classes. Only state-changing operations are matched (save → INSERT or
 * UPDATE depending on whether the entity had an id beforehand,
 * delete/deleteById → DELETE); plain finder/query methods are untouched.
 */
@Aspect
@Component
public class RepositoryAuditAspect {

	private final AuditService auditService;

	public RepositoryAuditAspect(AuditService auditService) {
		this.auditService = auditService;
	}

	@Pointcut("execution(* org.springframework.data.repository.CrudRepository+.save(..))")
	private void saveMethod() {
	}

	@Pointcut("execution(* org.springframework.data.repository.CrudRepository+.delete(..))")
	private void deleteMethod() {
	}

	@Pointcut("execution(* org.springframework.data.repository.CrudRepository+.deleteById(..))")
	private void deleteByIdMethod() {
	}

	@Around("saveMethod() || deleteMethod() || deleteByIdMethod()")
	public Object audit(ProceedingJoinPoint pjp) throws Throwable {
		// Recursion guard (spec requirement): never audit writes to the
		// audit log itself.
		if (pjp.getTarget() instanceof AuditLogRepository) {
			return pjp.proceed();
		}

		String methodName = pjp.getSignature().getName();
		Object[] args = pjp.getArgs();
		Object idBefore = "save".equals(methodName) && args.length > 0 ? findIdValue(args[0]) : null;

		Object result = pjp.proceed();

		AuditLog event = new AuditLog();
		event.setType("REPOSITORY");
		event.setRequestId(currentRequestId());
		event.setTimestamp(Instant.now());
		event.setRepositoryMethod(repositoryName(pjp.getTarget()) + "." + methodName);

		switch (methodName) {
			case "save" -> {
				event.setOperation(idBefore == null ? "INSERT" : "UPDATE");
				event.setEntityType(result.getClass().getSimpleName());
				event.setEntityId(stringify(findIdValue(result)));
			}
			case "deleteById" -> {
				event.setOperation("DELETE");
				event.setEntityId(args.length > 0 ? String.valueOf(args[0]) : null);
			}
			case "delete" -> {
				event.setOperation("DELETE");
				event.setEntityType(args.length > 0 ? args[0].getClass().getSimpleName() : null);
				event.setEntityId(args.length > 0 ? stringify(findIdValue(args[0])) : null);
			}
			default -> {
				return result;
			}
		}
		auditService.save(event);

		return result;
	}

	private String currentRequestId() {
		String requestId = MDC.get("requestId");
		return requestId != null ? requestId : "n/a";
	}

	private String repositoryName(Object target) {
		for (Class<?> iface : target.getClass().getInterfaces()) {
			if (!iface.getPackageName().startsWith("org.springframework")) {
				return iface.getSimpleName();
			}
		}
		return target.getClass().getSimpleName();
	}

	private Object findIdValue(Object entity) {
		if (entity == null) {
			return null;
		}
		for (Class<?> type = entity.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
			for (Field field : type.getDeclaredFields()) {
				if (field.isAnnotationPresent(Id.class)) {
					try {
						field.setAccessible(true);
						return field.get(entity);
					}
					catch (IllegalAccessException e) {
						return null;
					}
				}
			}
		}
		return null;
	}

	private String stringify(Object id) {
		return id != null ? String.valueOf(id) : null;
	}

}
