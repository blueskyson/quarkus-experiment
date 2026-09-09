package com.example.demo.service;

import org.springframework.security.access.prepost.PostAuthorize;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import com.example.demo.model.AppUser;
import com.example.demo.repository.UserRepository;

/**
 * Demonstrates method-level authorization on the service layer.
 *
 * <p>The rules live on the method, so every caller (controller, another service,
 * a scheduled job) is covered by the same check. The current user is pulled from
 * the {@code SecurityContext} inside the SpEL expression — callers never pass an
 * {@code Authentication} or {@code AppUser} in as an argument.
 *
 * <p>Enforced by Spring AOP proxies, so {@code this.getUser(...)} from inside this
 * class would bypass the check; the annotations only fire on calls that arrive
 * through the injected bean.
 */
@Service
public class UserService {

	private final UserRepository userRepository;

	public UserService(UserRepository userRepository) {
		this.userRepository = userRepository;
	}

	/**
	 * Readable by an ADMIN, or by the user whose own id matches {@code userId}.
	 * {@code #userId} binds to the method parameter; {@code authentication} and
	 * {@code principal} come from the thread-bound SecurityContext.
	 */
	@PreAuthorize("hasRole('ADMIN') or #userId == authentication.principal.id")
	public AppUser getUser(Long userId) {
		return userRepository.findById(userId)
				.orElseThrow(() -> new IllegalArgumentException("No user " + userId));
	}

	/**
	 * ADMIN only. A non-admin caller gets an {@code AuthorizationDeniedException}
	 * (a subtype of {@code AccessDeniedException}) before the body runs, which the
	 * security filter chain turns into an HTTP 403.
	 */
	@PreAuthorize("hasRole('ADMIN')")
	public void deleteUser(Long userId) {
		userRepository.deleteById(userId);
	}

	/**
	 * When the ownership key is not a method argument, check the returned row
	 * instead: {@code @PostAuthorize} runs after the body and exposes the result
	 * as {@code returnObject}. Note the method still executes — only the return is
	 * blocked — so use it for reads, not for anything with side effects.
	 */
	@PostAuthorize("hasRole('ADMIN') or returnObject.username == authentication.name")
	public AppUser getUserByUsername(String username) {
		return userRepository.findByUsername(username)
				.orElseThrow(() -> new IllegalArgumentException("No user " + username));
	}

}
