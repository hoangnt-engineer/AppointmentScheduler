package com.appointmentscheduler.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.appointmentscheduler.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.yaml.snakeyaml.Yaml;

/**
 * T053 — springdoc group {@code api-v1} must stay aligned with the committed normative contract.
 */
@AutoConfigureMockMvc
class SpringdocOpenApiContractIT extends AbstractIntegrationTest {

    private static final Path COMMITTED_CONTRACT = Path.of(
            "specs/001-unified-service-scheduler/contracts/openapi.yaml");

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Test
    void springdocMatchesCommittedOpenApi() throws Exception {
        MvcResult result = mockMvc.perform(get("/v3/api-docs/api-v1")).andExpect(status().isOk()).andReturn();

        JsonNode live = objectMapper.readTree(result.getResponse().getContentAsByteArray());
        JsonNode contractRoot = loadCommittedContract();

        assertThat(live.path("info").path("title").asText()).isEqualTo(contractRoot.path("info").path("title").asText());
        assertThat(live.path("info").path("version").asText()).isEqualTo(contractRoot.path("info").path("version").asText());

        JsonNode contractSchemes = contractRoot.path("components").path("securitySchemes");
        assertThat(live.path("components").path("securitySchemes").path("bearerAuth")).isNotEmpty();
        assertThat(contractSchemes.path("bearerAuth").path("scheme").asText()).isEqualTo("bearer");

        Set<String> contractPathMethods = contractPathMethods(contractRoot);
        Set<String> livePathMethods = livePathMethods(live);

        for (String liveEntry : livePathMethods) {
            assertThat(contractPathMethods)
                    .as("springdoc path/method must exist in committed openapi: %s", liveEntry)
                    .contains(liveEntry);
        }

        assertThat(livePathMethods)
                .as("implemented booking and availability operations should appear in springdoc")
                .contains(
                        "POST /api/v1/appointments",
                        "GET /api/v1/appointments/{appointmentId}",
                        "POST /api/v1/appointments/{appointmentId}/cancel",
                        "POST /api/v1/appointments/{appointmentId}/reschedule",
                        "GET /api/v1/dealerships/{dealershipId}",
                        "GET /api/v1/dealerships/{dealershipId}/availability",
                        "GET /api/v1/dealerships/{dealershipId}/availability/check",
                        "GET /api/v1/dealerships/{dealershipId}/service-types",
                        "GET /api/v1/appointments");
    }

    private static JsonNode loadCommittedContract() throws IOException {
        Yaml yaml = new Yaml();
        try (InputStream in = Files.newInputStream(COMMITTED_CONTRACT.toAbsolutePath())) {
            @SuppressWarnings("unchecked")
            Map<String, Object> raw = yaml.load(in);
            ObjectMapper mapper = new ObjectMapper();
            return mapper.valueToTree(raw);
        }
    }

  private static Set<String> contractPathMethods(JsonNode contract) {
        Set<String> entries = new HashSet<>();
        JsonNode paths = contract.path("paths");
        Iterator<String> pathNames = paths.fieldNames();
        while (pathNames.hasNext()) {
            String relative = pathNames.next();
            String apiPath = "/api/v1" + (relative.startsWith("/") ? relative : "/" + relative);
            appendMethods(entries, apiPath, paths.path(relative));
        }
        return entries;
    }

    private static Set<String> livePathMethods(JsonNode live) {
        Set<String> entries = new HashSet<>();
        JsonNode paths = live.path("paths");
        Iterator<String> pathNames = paths.fieldNames();
        while (pathNames.hasNext()) {
            String apiPath = pathNames.next();
            appendMethods(entries, apiPath, paths.path(apiPath));
        }
        return entries;
    }

    private static void appendMethods(Set<String> entries, String path, JsonNode pathItem) {
        Iterator<String> verbs = pathItem.fieldNames();
        while (verbs.hasNext()) {
            String verb = verbs.next();
            if (isHttpVerb(verb)) {
                entries.add(verb.toUpperCase() + " " + path);
            }
        }
    }

    private static boolean isHttpVerb(String verb) {
        return switch (verb.toLowerCase()) {
            case "get", "post", "put", "patch", "delete", "head", "options" -> true;
            default -> false;
        };
    }
}