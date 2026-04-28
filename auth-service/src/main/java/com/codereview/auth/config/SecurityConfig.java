package com.codereview.auth.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Security configuration for the Auth Service.
 *
 * The auth service itself is mostly public — its job IS to authenticate users.
 * - POST /api/auth/firebase-login is open (it's where users arrive with a Firebase token).
 * - GET  /api/users/** requires a valid JWT (called by other internal services).
 * - GET  /actuator/health is open (required for Consul health checks).
 *
 * We use STATELESS sessions — no HTTP session stored on the server.
 * Every request carries its own JWT.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)          // REST APIs don't need CSRF
            .sessionManagement(session -> session
                .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                // Public endpoints
                .requestMatchers("/api/auth/**").permitAll()
                .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                // Admin-only
                .requestMatchers("/api/users").hasRole("ADMIN")
                // Internal service calls (secured by JWT)
                .requestMatchers("/api/users/**").authenticated()
                .anyRequest().authenticated()
            );

        return http.build();
    }
}
