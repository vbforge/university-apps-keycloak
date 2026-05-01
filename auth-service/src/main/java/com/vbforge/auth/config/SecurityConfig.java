package com.vbforge.auth.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;


/**
 * Security configuration for auth-service.
 *
 * WHY we permit all requests here:
 *   Auth-service is an internal registration endpoint, not a protected user app.
 *   It does NOT protect its own pages with Keycloak SSO — instead it CALLS Keycloak
 *   as an admin client to create users.
 *
 *   In a real production system you would add IP allowlisting or a secret API key
 *   to prevent public access to /api/auth/register.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                // Disable CSRF for the REST API endpoint (fine for a server-to-server service)
                .csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(authorize -> authorize
                        .anyRequest().permitAll()   // registration page + API are public
                )
                // No form login, no OAuth2 client — this service doesn't log users IN, it registers them
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable);

        return http.build();
    }

}
