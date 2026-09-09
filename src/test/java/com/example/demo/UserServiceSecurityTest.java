package com.example.demo;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;

import com.example.demo.model.AppUser;
import com.example.demo.model.AppUserPrincipal;
import com.example.demo.repository.UserRepository;
import com.example.demo.service.UserService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Proves the @PreAuthorize / @PostAuthorize rules on {@link UserService} fire.
 * The proxy only enforces them when the call goes through the injected bean, so
 * these tests autowire UserService and drive the SecurityContext directly
 * instead of going through HTTP login. @Transactional rolls back the seed rows.
 */
@SpringBootTest
@Transactional
class UserServiceSecurityTest {

	@Autowired
	private UserService userService;

	@Autowired
	private UserRepository userRepository;

	private Long aliceId;
	private Long bobId;

	@BeforeEach
	void seed() {
		aliceId = userRepository.save(new AppUser("alice", "x", "USER")).getId();
		bobId = userRepository.save(new AppUser("bob", "x", "USER")).getId();
	}

	@AfterEach
	void clearContext() {
		SecurityContextHolder.clearContext();
	}

	private void authenticateAs(Long id, String username, String role) {
		AppUserPrincipal principal = new AppUserPrincipal(id, username, "x",
				List.of(new SimpleGrantedAuthority("ROLE_" + role)));
		SecurityContextHolder.getContext().setAuthentication(
				new UsernamePasswordAuthenticationToken(principal, "x", principal.getAuthorities()));
	}

	@Test
	void ownerCanReadOwnRecord() {
		authenticateAs(aliceId, "alice", "USER");
		assertThat(userService.getUser(aliceId).getUsername()).isEqualTo("alice");
	}

	@Test
	void nonOwnerNonAdminIsDenied() {
		authenticateAs(aliceId, "alice", "USER");
		assertThatThrownBy(() -> userService.getUser(bobId))
				.isInstanceOf(AccessDeniedException.class);
	}

	@Test
	void adminCanReadAnyRecord() {
		authenticateAs(999L, "root", "ADMIN");
		assertThat(userService.getUser(bobId).getUsername()).isEqualTo("bob");
	}

	@Test
	void deleteUserIsAdminOnly() {
		authenticateAs(aliceId, "alice", "USER");
		assertThatThrownBy(() -> userService.deleteUser(bobId))
				.isInstanceOf(AccessDeniedException.class);

		authenticateAs(999L, "root", "ADMIN");
		assertThatCode(() -> userService.deleteUser(bobId)).doesNotThrowAnyException();
	}

	@Test
	void postAuthorizeBlocksReturningAnotherUsersRow() {
		authenticateAs(aliceId, "alice", "USER");
		assertThat(userService.getUserByUsername("alice").getId()).isEqualTo(aliceId);
		assertThatThrownBy(() -> userService.getUserByUsername("bob"))
				.isInstanceOf(AccessDeniedException.class);
	}

}
