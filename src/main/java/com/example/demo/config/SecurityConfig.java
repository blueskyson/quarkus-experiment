package com.example.demo.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.http.HttpStatus;

@Configuration
@EnableMethodSecurity // turns on @PreAuthorize / @PostAuthorize on Spring beans
public class SecurityConfig {

	// AppUserDetailsService (backed by UserRepository/SQLite) is picked up
	// automatically as the UserDetailsService bean for the DaoAuthenticationProvider.

	@Bean
	public PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	@Bean
	public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
		return config.getAuthenticationManager();
	}

	@Bean
	public SecurityContextRepository securityContextRepository() {
		return new HttpSessionSecurityContextRepository();
	}

	@Bean
	public SecurityFilterChain securityFilterChain(HttpSecurity http, SecurityContextRepository securityContextRepository) throws Exception {
		http
			.authorizeHttpRequests(auth -> auth
				.requestMatchers("/hello", "/app.html", "/api/login", "/api/csrf", "/api/register").permitAll()
				.anyRequest().authenticated()
			)
			.sessionManagement(session -> session
				.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
			)
			.securityContext(context -> context
				.securityContextRepository(securityContextRepository)
			)
			// Browser navigation to a protected page still redirects to /login;
			// JSON API calls under /api/** get a plain 401 instead. Two matchers,
			// most-specific first, rather than one .authenticationEntryPoint(...):
			// setting that field directly makes DefaultLoginPageConfigurer skip
			// registering the auto-generated login page filter entirely (it only
			// adds the filter when no explicit entry point is set), which would
			// break plain GET /login.
			.exceptionHandling(ex -> ex
				.defaultAuthenticationEntryPointFor(
					new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
					PathPatternRequestMatcher.pathPattern("/api/**")
				)
				.defaultAuthenticationEntryPointFor(
					new LoginUrlAuthenticationEntryPoint("/login"),
					PathPatternRequestMatcher.pathPattern("/**")
				)
			)
			.formLogin(form -> form
				.defaultSuccessUrl("/", true)
				.permitAll()
			);
		return http.build();
	}

}
