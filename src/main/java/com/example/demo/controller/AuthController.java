package com.example.demo.controller;

import java.util.List;
import java.util.Map;

import com.example.demo.model.AppUser;
import com.example.demo.repository.UserRepository;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AuthController {

	private final AuthenticationManager authenticationManager;
	private final SecurityContextRepository securityContextRepository;
	private final UserRepository userRepository;
	private final PasswordEncoder passwordEncoder;

	public AuthController(AuthenticationManager authenticationManager, SecurityContextRepository securityContextRepository,
			UserRepository userRepository, PasswordEncoder passwordEncoder) {
		this.authenticationManager = authenticationManager;
		this.securityContextRepository = securityContextRepository;
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
	}

	// Exists mainly so the AuditLog POC has a POST endpoint that actually
	// performs a repository INSERT to audit (login only reads).
	@PostMapping("/api/register")
	public ResponseEntity<UserResponse> register(@RequestBody LoginRequest registration) {
		AppUser user = userRepository.save(
				new AppUser(registration.username(), passwordEncoder.encode(registration.password()), "USER"));
		return ResponseEntity.status(HttpStatus.CREATED).body(new UserResponse(user.getUsername(), List.of("ROLE_USER")));
	}

	@GetMapping("/api/csrf")
	public Map<String, String> csrf(HttpServletRequest request) {
		CsrfToken token = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
		return Map.of(
				"token", token.getToken(),
				"headerName", token.getHeaderName(),
				"parameterName", token.getParameterName());
	}

	@PostMapping("/api/login")
	public ResponseEntity<UserResponse> login(@RequestBody LoginRequest login, HttpServletRequest request, HttpServletResponse response) {
		try {
			Authentication authentication = authenticationManager.authenticate(
					UsernamePasswordAuthenticationToken.unauthenticated(login.username(), login.password()));

			SecurityContext context = SecurityContextHolder.createEmptyContext();
			context.setAuthentication(authentication);
			SecurityContextHolder.setContext(context);
			securityContextRepository.saveContext(context, request, response);

			return ResponseEntity.ok(UserResponse.from(authentication));
		}
		catch (AuthenticationException e) {
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
		}
	}

	@PostMapping("/api/logout")
	public ResponseEntity<Void> logout(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
		new SecurityContextLogoutHandler().logout(request, response, authentication);
		return ResponseEntity.ok().build();
	}

	@GetMapping("/api/me")
	public UserResponse me(Authentication authentication) {
		return UserResponse.from(authentication);
	}

	public record LoginRequest(String username, String password) {
	}

	public record UserResponse(String username, List<String> roles) {
		static UserResponse from(Authentication authentication) {
			List<String> roles = authentication.getAuthorities().stream()
					.map(GrantedAuthority::getAuthority)
					.toList();
			return new UserResponse(authentication.getName(), roles);
		}
	}

}
