package com.example.demo;

import java.util.List;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * Minimal user management for the app.html demo UI — lets the audit log
 * demo exercise a real INSERT (via {@link AuthController#register}) and a
 * real DELETE (here), both intercepted by {@code RepositoryAuditAspect}.
 */
@RestController
public class UserController {

	private final UserRepository userRepository;

	public UserController(UserRepository userRepository) {
		this.userRepository = userRepository;
	}

	@GetMapping("/api/users")
	public List<UserSummary> list() {
		return userRepository.findAll().stream()
				.map(u -> new UserSummary(u.getId(), u.getUsername(), u.getRole()))
				.toList();
	}

	@DeleteMapping("/api/users/{id}")
	public void delete(@PathVariable Long id) {
		userRepository.deleteById(id);
	}

	// Excludes the password hash that AppUser itself carries.
	public record UserSummary(Long id, String username, String role) {
	}

}
