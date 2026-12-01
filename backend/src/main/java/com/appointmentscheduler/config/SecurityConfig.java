package com.appointmentscheduler.config;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.actuate.autoconfigure.security.servlet.EndpointRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    @Order(0)
    SecurityFilterChain openApiDocsSecurity(HttpSecurity http) throws Exception {
        http.securityMatcher("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html")
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .csrf(AbstractHttpConfigurer::disable);
        return http.build();
    }

    @Bean
    @Order(1)
    SecurityFilterChain actuatorSecurity(HttpSecurity http) throws Exception {
        http.securityMatcher("/actuator/**")
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(EndpointRequest.to("health")).permitAll()
                        .anyRequest().denyAll())
                .csrf(AbstractHttpConfigurer::disable);
        return http.build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain schedulingApiSecurity(
            HttpSecurity http,
            ObjectProvider<JwtDecoder> jwtDecoder,
            RejectBearerWithoutJwtDecoderFilter rejectBearerWithoutJwtDecoderFilter,
            ApiAccessDeniedHandler apiAccessDeniedHandler)
            throws Exception {
        BookingScopeAuthorizationManager bookingScopes = new BookingScopeAuthorizationManager();
        AdminScopeAuthorizationManager adminScopes = new AdminScopeAuthorizationManager();
        http.securityMatcher("/api/**")
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/v1/admin/**")
                        .access(adminScopes)
                        .requestMatchers(HttpMethod.POST, "/api/v1/appointments")
                        .access(bookingScopes)
                        .requestMatchers(HttpMethod.POST, "/api/v1/appointments/*/cancel")
                        .access(bookingScopes)
                        .requestMatchers(HttpMethod.POST, "/api/v1/appointments/*/reschedule")
                        .access(bookingScopes)
                        .anyRequest()
                        .permitAll())
                .exceptionHandling(ex -> ex.accessDeniedHandler(apiAccessDeniedHandler))
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(rejectBearerWithoutJwtDecoderFilter, AnonymousAuthenticationFilter.class);
        JwtDecoder decoder = jwtDecoder.getIfAvailable();
        if (decoder != null) {
            http.oauth2ResourceServer(oauth2 -> oauth2.jwt(jwt -> jwt.decoder(decoder)));
        }
        return http.build();
    }
}