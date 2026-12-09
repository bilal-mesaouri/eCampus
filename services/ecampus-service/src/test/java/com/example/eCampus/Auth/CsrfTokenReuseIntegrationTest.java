package com.example.eCampus.Auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Regression test: a CSRF token fetched once must stay valid for the following writes.
 *
 * The bug: JwtFilter authenticates every request, and SessionManagementFilter took each one for a fresh
 * login, so it changed the session id and replaced the CSRF token on every authenticated request.
 * Real server (RANDOM_PORT) and hand-managed cookies, because the bug lives in sessions and cookies.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
        "jwt.secret=integration-test-secret-at-least-32-bytes-long",
        "ecampus.notifications.cron=-"
    }
)
class CsrfTokenReuseIntegrationTest {

    private static final ObjectMapper JSON = JsonMapper.builder().build();

    @LocalServerPort
    private int port;

    @Test
    void csrfTokenFetchedOnceStaysValidForSeveralWrites() {
        String jwt = cookie(client().post().uri("/admin/login")
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"username\":\"admin\",\"password\":\"admin\"}")
            .retrieve().toBodilessEntity(), "jwt");

        // Fetch the CSRF token ONCE, like a front-end does after login
        ResponseEntity<String> csrf = client().get().uri("/csrf")
            .header(HttpHeaders.COOKIE, jwt)
            .retrieve().toEntity(String.class);
        String session = cookie(csrf, "JSESSIONID");
        String token = JSON.readTree(csrf.getBody()).get("token").asString();

        // Write 1: create a program
        ResponseEntity<String> created = client().post().uri("/programs")
            .contentType(MediaType.APPLICATION_JSON)
            .header(HttpHeaders.COOKIE, jwt + "; " + session)
            .header("X-CSRF-TOKEN", token)
            .body("{\"title\":\"CSRF token reuse\"}")
            .exchange((request, response) -> ResponseEntity.status(response.getStatusCode())
                .headers(response.getHeaders()).body(new String(response.getBody().readAllBytes())));
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        long programId = JSON.readTree(created.getBody()).get("id").asLong();

        // Like a browser: if the server sent a new session cookie, use it from now on
        String newSession = cookie(created, "JSESSIONID");
        if (newSession != null) {
            session = newSession;
        }

        // Write 2: delete it, with the SAME token (was 403 before the fix, since the token had been replaced)
        HttpStatus deleted = client().delete().uri("/programs/" + programId)
            .header(HttpHeaders.COOKIE, jwt + "; " + session)
            .header("X-CSRF-TOKEN", token)
            .exchange((request, response) -> HttpStatus.valueOf(response.getStatusCode().value()));
        assertThat(deleted).isEqualTo(HttpStatus.NO_CONTENT);
    }

    @Test
    void csrfTokenFetchedBeforeLoginIsRejectedAfterLogin() {
        // Anonymous visitor (or an attacker who planted this session): gets a session and a token
        ResponseEntity<String> csrf = client().get().uri("/csrf").retrieve().toEntity(String.class);
        String sessionBeforeLogin = cookie(csrf, "JSESSIONID");
        String tokenBeforeLogin = JSON.readTree(csrf.getBody()).get("token").asString();

        // Logs in while sending that session cookie: the login must throw the old session away
        String jwt = cookie(client().post().uri("/admin/login")
            .contentType(MediaType.APPLICATION_JSON)
            .header(HttpHeaders.COOKIE, sessionBeforeLogin)
            .body("{\"username\":\"admin\",\"password\":\"admin\"}")
            .retrieve().toBodilessEntity(), "jwt");

        // A write with the pre-login session and token: refused (a missing id, so nothing is changed
        // even if CSRF wrongly let it through: that would answer 404, not 403)
        HttpStatus status = client().delete().uri("/programs/999999")
            .header(HttpHeaders.COOKIE, jwt + "; " + sessionBeforeLogin)
            .header("X-CSRF-TOKEN", tokenBeforeLogin)
            .exchange((request, response) -> HttpStatus.valueOf(response.getStatusCode().value()));
        assertThat(status).isEqualTo(HttpStatus.FORBIDDEN);
    }

    // "name=value" from the response's Set-Cookie headers, or null when the server didn't set that cookie
    private static String cookie(ResponseEntity<?> response, String name) {
        List<String> setCookies = response.getHeaders().getOrEmpty(HttpHeaders.SET_COOKIE);
        return setCookies.stream()
            .filter(setCookie -> setCookie.startsWith(name + "="))
            .map(setCookie -> setCookie.split(";")[0])
            .findFirst()
            .orElse(null);
    }

    private RestClient client() {
        return RestClient.create("http://localhost:" + port);
    }
}
