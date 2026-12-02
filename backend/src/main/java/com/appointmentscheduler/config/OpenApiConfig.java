package com.appointmentscheduler.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.OAuthFlow;
import io.swagger.v3.oas.models.security.OAuthFlows;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.Scopes;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    public static final String BEARER_AUTH_SCHEME = "bearerAuth";
    public static final String OAUTH2_PKCE_SCHEME = "oauth2Pkce";
    public static final String API_V1_GROUP = "api-v1";

    @Bean
    public OpenAPI schedulingOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Unified Service Scheduler API")
                        .version("1.0.0")
                        .description("Resource-constrained dealership appointment booking. "
                                + "Anonymous access with optional Bearer JWT."))
                .components(new Components()
                        .addSecuritySchemes(
                                BEARER_AUTH_SCHEME,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT"))
                        .addSecuritySchemes(
                                OAUTH2_PKCE_SCHEME,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.OAUTH2)
                                        .flows(new OAuthFlows()
                                                .authorizationCode(new OAuthFlow()
                                                        .authorizationUrl(
                                                                "http://localhost:8081/realms/appointment-scheduler/protocol/openid-connect/auth")
                                                        .tokenUrl(
                                                                "http://localhost:8081/realms/appointment-scheduler/protocol/openid-connect/token")
                                                        .scopes(new Scopes()
                                                                .addString("openid", "OpenID Connect")
                                                                .addString(
                                                                        OAuthSecuritySupport.BOOKING_SCOPE,
                                                                        "Book appointments"))))))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH_SCHEME))
                .addServersItem(new Server()
                        .url("http://localhost:8080/api/v1")
                        .description("Local dev (normative paths in specs/001-unified-service-scheduler/contracts/openapi.yaml)"));
    }

    @Bean
    public GroupedOpenApi schedulingApiV1Group() {
        return GroupedOpenApi.builder()
                .group(API_V1_GROUP)
                .pathsToMatch("/api/v1/**")
                .build();
    }
}
