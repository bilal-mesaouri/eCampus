package com.example.eCampus.config;

import com.example.eCampus.Auth.JwtFilter;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfig {

    private static final String[] LEARNING_OBJECT_PATHS = {"/programs/**", "/modules/**", "/activities/**"};

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtFilter jwtFilter) throws Exception {
        http
            .csrf(csrf -> csrf.ignoringRequestMatchers(
                "/login", "/register", "/learner/login", "/learner/register", "/admin/login"))
            .formLogin(form -> form.disable())
            .httpBasic(basic -> basic.disable())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(ex -> ex.authenticationEntryPoint((request, response, authException) -> {
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType("application/json");
                response.setCharacterEncoding("UTF-8");
                response.getWriter().write("{\"message\":\"Authentication required\"}");
            }))
            .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/login", "/register", "/learner/login", "/learner/register",
                    "/admin/login", "/csrf").permitAll()
                .requestMatchers("/admin/register", "/admin/learning-objects/**").hasAuthority("ADMIN_LEVEL_1")
                .requestMatchers("/admin/**").hasRole("ADMIN")
                // Writes on learning objects (create, update, delete, compose, duplicate): admins level 1 and 2 only.
                .requestMatchers(HttpMethod.POST, LEARNING_OBJECT_PATHS).hasAnyAuthority("ADMIN_LEVEL_1", "ADMIN_LEVEL_2")
                .requestMatchers(HttpMethod.PUT, LEARNING_OBJECT_PATHS).hasAnyAuthority("ADMIN_LEVEL_1", "ADMIN_LEVEL_2")
                .requestMatchers(HttpMethod.DELETE, LEARNING_OBJECT_PATHS).hasAnyAuthority("ADMIN_LEVEL_1", "ADMIN_LEVEL_2")
                .anyRequest().authenticated()
            );

        return http.build();
    }
}
