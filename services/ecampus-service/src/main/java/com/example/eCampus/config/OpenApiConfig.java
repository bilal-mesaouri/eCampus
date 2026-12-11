package com.example.eCampus.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Metadata of the generated OpenAPI spec (/v3/api-docs). springdoc finds the endpoints by itself from the
 * controllers; this bean only adds what it cannot guess: a description of the auth flow and how requests
 * are authenticated (JWT cookie) and protected (CSRF header).
 */
@Configuration
public class OpenApiConfig {

    static final String JWT_COOKIE = "jwtCookie";
    static final String CSRF_HEADER = "csrfHeader";

    private static final String DESCRIPTION = """
            REST API of eCampus.

            **Authentication flow**
            1. `POST /login` (learner) or `POST /admin/login` with `{"username": "...", "password": "..."}`.
               On success the server sets an httpOnly cookie `jwt`: the browser sends it automatically
               (Angular: `withCredentials: true` when the API is on another origin).
            2. `GET /csrf` returns `{"headerName": "X-CSRF-TOKEN", "token": "..."}`. Fetch it after login.
            3. Every POST, PUT and DELETE (except login/register) must send the header `X-CSRF-TOKEN: <token>`.

            **Errors**: `401 {"message": "Authentication required"}` when not logged in, `403` when the role
            or admin level is not allowed, or when the CSRF token is missing or stale.

            **Roles**: learners read learning objects; admins level 1 and 2 also write them;
            `/admin/**` is admin only; `/admin/register` and `/admin/learning-objects/**` need admin level 1.
            """;

    @Bean
    public OpenAPI eCampusOpenApi() {
        return new OpenAPI()
                .info(new Info().title("eCampus API").version("v1").description(DESCRIPTION))
                .components(new Components()
                        .addSecuritySchemes(JWT_COOKIE, new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY).in(SecurityScheme.In.COOKIE).name("jwt"))
                        .addSecuritySchemes(CSRF_HEADER, new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY).in(SecurityScheme.In.HEADER).name("X-CSRF-TOKEN")))
                // Applies to every operation; login, register and /csrf work without it.
                .addSecurityItem(new SecurityRequirement().addList(JWT_COOKIE).addList(CSRF_HEADER));
    }
}
