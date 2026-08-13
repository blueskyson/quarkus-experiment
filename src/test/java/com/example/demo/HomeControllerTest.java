package com.example.demo;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs against a real embedded server (RANDOM_PORT) so the JSESSIONID cookie is a
 * genuine HTTP Set-Cookie/Cookie exchange, not a mocked HttpSession.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class HomeControllerTest {

	@LocalServerPort
	private int port;

	private String baseUrl() {
		return "http://localhost:" + port;
	}

	@Test
	void homeWithoutAnyCookieRedirectsToLogin() throws Exception {
		HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();

		HttpResponse<Void> response = client.send(
				HttpRequest.newBuilder(URI.create(baseUrl() + "/")).GET().build(),
				BodyHandlers.discarding());

		assertThat(response.statusCode()).isEqualTo(302);
		assertThat(response.headers().firstValue("Location")).contains(baseUrl() + "/login");
	}

	@Test
	void successfulLoginAuthenticatesUserAndRedirectsToHome() throws Exception {
		CookieManager cookieJar = new CookieManager();
		HttpClient client = HttpClient.newBuilder()
				.cookieHandler(cookieJar)
				.followRedirects(HttpClient.Redirect.NEVER)
				.build();

		HttpResponse<Void> loginResponse = login(client, "admin", "admin");

		// A correct login redirects to "/" ...
		assertThat(loginResponse.statusCode()).isEqualTo(302);
		assertThat(loginResponse.headers().firstValue("Location")).contains(baseUrl() + "/");

		// ... and the session that login created is now actually authenticated.
		HttpResponse<String> home = client.send(
				HttpRequest.newBuilder(URI.create(baseUrl() + "/")).GET().build(),
				BodyHandlers.ofString());
		assertThat(home.statusCode()).isEqualTo(200);
		assertThat(home.body()).contains("Hello, admin!");
	}

	@Test
	void loginCookieUnlocksHomeButRequestsWithoutItStayAnonymous() throws Exception {
		// A browser-like client that keeps whatever cookies the server hands it.
		CookieManager cookieJar = new CookieManager();
		HttpClient client = HttpClient.newBuilder()
				.cookieHandler(cookieJar)
				.followRedirects(HttpClient.Redirect.NEVER)
				.build();

		login(client, "admin", "admin");

		// Same client, same cookie -> now authenticated as "admin".
		HttpResponse<String> home = client.send(
				HttpRequest.newBuilder(URI.create(baseUrl() + "/")).GET().build(),
				BodyHandlers.ofString());
		assertThat(home.statusCode()).isEqualTo(200);
		assertThat(home.body()).contains("Hello, admin!");

		// A brand-new client that never received the cookie is anonymous, even
		// though the server just authenticated "admin" moments ago. This is the
		// part that shows the cookie -- not some server-wide flag -- is what
		// carries the login.
		HttpClient noCookieClient = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
		HttpResponse<Void> homeWithoutCookie = noCookieClient.send(
				HttpRequest.newBuilder(URI.create(baseUrl() + "/")).GET().build(),
				BodyHandlers.discarding());
		assertThat(homeWithoutCookie.statusCode()).isEqualTo(302);
	}

	/**
	 * Loads the login page to obtain a session + CSRF token, then submits the given
	 * credentials on that same session (the client's cookie handler carries the
	 * JSESSIONID between the two requests, exactly like a browser would).
	 */
	private HttpResponse<Void> login(HttpClient client, String username, String password) throws Exception {
		HttpResponse<String> loginPage = client.send(
				HttpRequest.newBuilder(URI.create(baseUrl() + "/login")).GET().build(),
				BodyHandlers.ofString());
		String csrfToken = extractCsrfToken(loginPage.body());

		String form = "username=" + username + "&password=" + password + "&_csrf=" + csrfToken;
		return client.send(
				HttpRequest.newBuilder(URI.create(baseUrl() + "/login"))
						.header("Content-Type", "application/x-www-form-urlencoded")
						.POST(BodyPublishers.ofString(form))
						.build(),
				BodyHandlers.discarding());
	}

	@Test
	void forgedSessionCookieIsRejected() throws Exception {
		HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();

		HttpResponse<Void> response = client.send(
				HttpRequest.newBuilder(URI.create(baseUrl() + "/"))
						.header("Cookie", "JSESSIONID=00000000-0000-0000-0000-000000000000")
						.GET().build(),
				BodyHandlers.discarding());

		assertThat(response.statusCode()).isEqualTo(302);
	}

	private static String extractCsrfToken(String html) {
		Matcher tag = Pattern.compile("<input[^>]*name=\"_csrf\"[^>]*>").matcher(html);
		if (!tag.find()) {
			throw new IllegalStateException("No _csrf input found on login page:\n" + html);
		}
		Matcher value = Pattern.compile("value=\"([^\"]*)\"").matcher(tag.group());
		if (!value.find()) {
			throw new IllegalStateException("_csrf input has no value attribute: " + tag.group());
		}
		return value.group(1);
	}

}
