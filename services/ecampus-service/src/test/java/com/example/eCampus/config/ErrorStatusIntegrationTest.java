package com.example.eCampus.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/**
 * Regression test: errors must keep their real status instead of all becoming 401.
 *
 * Needs a REAL server (RANDOM_PORT): on an error, the servlet container forwards the request to /error,
 * and that forward is where the bug was (/error required authentication). MockMvc has no servlet
 * container and never does this forward, so a MockMvc test would pass even with the bug.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
        "jwt.secret=integration-test-secret-at-least-32-bytes-long",
        "ecampus.notifications.cron=-"
    }
)
class ErrorStatusIntegrationTest {

    @LocalServerPort
    private int port;

    @Test
    void writeWithoutCsrfTokenIsForbiddenNotUnauthenticated() {
        String jwtCookie = loginAsBootstrapAdmin();

        // Authenticated admin, but no X-CSRF-TOKEN header: the CSRF filter rejects it with 403
        HttpStatusCode status = client().post().uri("/programs")
            .contentType(MediaType.APPLICATION_JSON)
            .header(HttpHeaders.COOKIE, jwtCookie)
            .body("{\"title\":\"no csrf token\"}")
            .exchange((request, response) -> response.getStatusCode());

        assertThat(status).isEqualTo(HttpStatus.FORBIDDEN);   // was 401 before the fix
    }

    @Test
    void anonymousRequestIsStillUnauthenticated() {
        // Guards the fix: permitting /error must not open the real endpoints
        HttpStatusCode status = client().get().uri("/programs")
            .exchange((request, response) -> response.getStatusCode());

        assertThat(status).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    // Logs in as the admin created by AdminDataSeeder and returns "jwt=<token>" for a Cookie header
    private String loginAsBootstrapAdmin() {
        String setCookie = client().post().uri("/admin/login")
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"username\":\"admin\",\"password\":\"admin\"}")
            .retrieve()
            .toBodilessEntity()
            .getHeaders()
            .getFirst(HttpHeaders.SET_COOKIE);           // "jwt=<token>; Path=/; Max-Age=...; HttpOnly; ..."
        assertThat(setCookie).startsWith("jwt=");
        return setCookie.split(";")[0];                  // keep only "jwt=<token>"
    }

    private RestClient client() {
        return RestClient.create("http://localhost:" + port);
    }
}
