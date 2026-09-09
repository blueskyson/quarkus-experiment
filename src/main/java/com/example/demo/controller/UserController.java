package com.example.demo.controller;

import java.util.List;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.example.demo.model.AppUser;
import com.example.demo.repository.UserRepository;
import com.example.demo.service.UserService;

/**
 * Minimal user management for the app.html demo UI — lets the audit log
 * demo exercise a real INSERT (via {@link AuthController#register}) and a
 * real DELETE (here), both intercepted by {@code RepositoryAuditAspect}.
 *
 * <p>The single-record and delete endpoints delegate to {@link UserService},
 * whose {@code @PreAuthorize} rules do the authorization — this controller
 * carries no security logic of its own.
 */
@RestController
public class UserController {

	private final UserRepository userRepository;
	private final UserService userService;

	public UserController(UserRepository userRepository, UserService userService) {
		this.userRepository = userRepository;
		this.userService = userService;
	}

	@GetMapping("/api/users")
	public List<UserSummary> list() {
		return userRepository.findAll().stream()
				.map(u -> new UserSummary(u.getId(), u.getUsername(), u.getRole()))
				.toList();
	}

	// Owner-or-admin: enforced inside userService.getUser(..).
	@GetMapping("/api/users/{id}")
	public UserSummary get(@PathVariable Long id) {
		AppUser user = userService.getUser(id);
		return new UserSummary(user.getId(), user.getUsername(), user.getRole());
	}

	// Admin-only: enforced inside userService.deleteUser(..).
	@DeleteMapping("/api/users/{id}")
	public void delete(@PathVariable Long id) {
		userService.deleteUser(id);
	}

	// Excludes the password hash that AppUser itself carries.
	public record UserSummary(Long id, String username, String role) {
	}

}
