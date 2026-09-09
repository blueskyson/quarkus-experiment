package com.example.demo.model;

import java.util.Collection;
import java.util.List;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import lombok.Getter;

/**
 * Custom principal so SpEL in {@code @PreAuthorize} can read
 * {@code authentication.principal.id}. The framework's default
 * {@link org.springframework.security.core.userdetails.User} only exposes the
 * username, which forces ownership checks to compare on username instead.
 */
@Getter
public class AppUserPrincipal implements UserDetails {

	private final Long id;
	private final String username;
	private final String password;
	private final Collection<? extends GrantedAuthority> authorities;

	public AppUserPrincipal(Long id, String username, String password,
			Collection<? extends GrantedAuthority> authorities) {
		this.id = id;
		this.username = username;
		this.password = password;
		this.authorities = authorities;
	}

	public static AppUserPrincipal from(AppUser user) {
		return new AppUserPrincipal(user.getId(), user.getUsername(), user.getPassword(),
				List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole())));
	}

}
