package com.museotek.box.infrastructure.catalogue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.museotek.box.infrastructure.security.CurrentPrincipal;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.net.InetSocketAddress;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Exercises {@link CatalogueClient} against a real (in-process, JDK {@code HttpServer})
 * HTTP backend rather than mocking the internal {@code RestClient} — this is the only
 * way to genuinely test the {@code .onStatus(...)} mappings and the {@code /me/authorization}
 * ETag cache, since {@link CatalogueClient} builds its own {@code RestClient} internally.
 */
class CatalogueClientTest {

    private HttpServer server;
    private String baseUrl;
    private final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    void startServer() throws Exception {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        baseUrl = "http://localhost:" + server.getAddress().getPort();
    }

    @AfterEach
    void stopServerAndClearContext() {
        server.stop(0);
        SecurityContextHolder.clearContext();
    }

    private CatalogueClient client() {
        return new CatalogueClient(baseUrl, Clock.systemUTC());
    }

    private void authenticateAs(String subject) {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(subject)
                .claim("aud", java.util.List.of("uniche-platform"))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    private void respondJson(com.sun.net.httpserver.HttpExchange exchange, int status, Object body) throws java.io.IOException {
        byte[] bytes = mapper.writeValueAsBytes(body);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private Map<String, Object> projectBody(UUID id, UUID orgId, String name) {
        return Map.of(
                "id", id.toString(),
                "orgId", orgId.toString(),
                "name", name,
                "slug", "ancient-egypt",
                "status", "ACTIVE",
                "tool", Map.of("slug", "museotek-box"),
                "createdAt", "2026-01-01T10:00:00Z",
                "updatedAt", "2026-01-02T11:30:00Z"
        );
    }

    @Test
    void getProject_success_returnsDeserialisedDto() throws Exception {
        UUID id = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        server.createContext("/api/v1/projects/" + id, exchange ->
                respondJson(exchange, 200, projectBody(id, orgId, "Ancient Egypt Wing")));
        server.start();
        authenticateAs("user-1");

        CatalogueProjectDto result = client().getProject(id);

        assertThat(result.id()).isEqualTo(id.toString());
        assertThat(result.orgId()).isEqualTo(orgId.toString());
        assertThat(result.name()).isEqualTo("Ancient Egypt Wing");
        assertThat(result.tool().slug()).isEqualTo("museotek-box");
        assertThat(result.createdAt()).isEqualTo(Instant.parse("2026-01-01T10:00:00Z"));
        assertThat(result.updatedAt()).isEqualTo(Instant.parse("2026-01-02T11:30:00Z"));
    }

    private Map<String, Object> organisationBody(UUID id, String name) {
        return Map.of("id", id.toString(), "name", name, "slug", "benaki", "status", "ACTIVE",
                "hasImage", false, "createdAt", "2026-01-01T10:00:00Z", "updatedAt", "2026-01-02T11:30:00Z");
    }

    @Test
    void organisationWrites_useCataloguesMethodsAndPaths_andReadTheOrganisationBack() throws Exception {
        UUID id = UUID.randomUUID();
        java.util.List<String> seen = new java.util.concurrent.CopyOnWriteArrayList<>();
        server.createContext("/api/v1/organisations", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes());
            seen.add(exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath() + " " + body);
            if ("DELETE".equals(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(204, -1);
                exchange.close();
            } else if (exchange.getRequestURI().getPath().endsWith("/deleted")) {
                respondJson(exchange, 200, java.util.List.of(organisationBody(id, "Benaki")));
            } else {
                respondJson(exchange, 200, organisationBody(id, "Benaki"));
            }
        });
        server.start();
        authenticateAs("admin");
        CatalogueClient client = client();

        CatalogueOrganisationDto created = client.createOrganisation("Benaki", "benaki");
        client.renameOrganisation(id, "Benaki");
        client.deleteOrganisation(id);
        client.restoreOrganisation(id);
        assertThat(client.listDeletedOrganisations()).hasSize(1);

        assertThat(created.createdAt()).isEqualTo(Instant.parse("2026-01-01T10:00:00Z"));
        assertThat(seen.get(0)).startsWith("POST /api/v1/organisations ")
                .contains("\"name\":\"Benaki\"").contains("\"slug\":\"benaki\"");
        assertThat(seen.get(1)).isEqualTo("PUT /api/v1/organisations/" + id + " {\"name\":\"Benaki\"}");
        assertThat(seen.get(2)).isEqualTo("DELETE /api/v1/organisations/" + id + " ");
        assertThat(seen.get(3)).isEqualTo("POST /api/v1/organisations/" + id + "/restore ");
        assertThat(seen.get(4)).isEqualTo("GET /api/v1/organisations/deleted ");
    }

    @Test
    void managersAndImage_useCataloguesPaths_andTheImageGoesAsMultipartFile() throws Exception {
        UUID id = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        java.util.List<String> seen = new java.util.concurrent.CopyOnWriteArrayList<>();
        server.createContext("/api/v1/organisations/" + id, exchange -> {
            String method = exchange.getRequestMethod();
            String path = exchange.getRequestURI().getPath();
            String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
            String body = new String(exchange.getRequestBody().readAllBytes(), java.nio.charset.StandardCharsets.ISO_8859_1);
            seen.add(method + " " + path + " " + (contentType == null ? "" : contentType.split(";")[0]) + " " + body);
            if ("DELETE".equals(method)) {
                exchange.sendResponseHeaders(204, -1);
                exchange.close();
            } else if (path.endsWith("/managers")) {
                respondJson(exchange, 200, Map.of("userId", userId.toString(), "email", "maria@museum.gr",
                        "displayName", "Maria", "grantedAt", "2026-01-01T10:00:00Z"));
            } else if ("GET".equals(method)) {
                byte[] png = {(byte) 0x89, 'P', 'N', 'G'};
                exchange.getResponseHeaders().add("Content-Type", "image/png");
                exchange.sendResponseHeaders(200, png.length);
                exchange.getResponseBody().write(png);
                exchange.close();
            } else {
                respondJson(exchange, 200, organisationBody(id, "Benaki"));
            }
        });
        server.start();
        authenticateAs("manager");
        CatalogueClient client = client();

        CatalogueManagerDto added = client.addOrgManager(id, "maria@museum.gr");
        client.removeOrgManager(id, userId);
        CatalogueImage image = client.getOrganisationImage(id);
        client.setOrganisationImage(id, "LOGO-BYTES".getBytes(), "logo.png", "image/png");
        client.removeOrganisationImage(id);

        assertThat(added.userId()).isEqualTo(userId.toString());
        assertThat(image.contentType()).isEqualTo("image/png");
        assertThat(image.bytes()).containsExactly((byte) 0x89, 'P', 'N', 'G');
        String base = "/api/v1/organisations/" + id;
        assertThat(seen.get(0)).isEqualTo("POST " + base + "/managers application/json {\"email\":\"maria@museum.gr\"}");
        assertThat(seen.get(1)).startsWith("DELETE " + base + "/managers/" + userId + " ");
        assertThat(seen.get(2)).startsWith("GET " + base + "/image ");
        assertThat(seen.get(3)).startsWith("POST " + base + "/image multipart/form-data ")
                .contains("name=\"file\"").contains("filename=\"logo.png\"").contains("image/png")
                .contains("LOGO-BYTES");
        assertThat(seen.get(4)).startsWith("DELETE " + base + "/image ");
    }

    @Test
    void getProject_404_mapsToCatalogueNotFoundException() throws Exception {
        UUID id = UUID.randomUUID();
        server.createContext("/api/v1/projects/" + id, exchange -> respondJson(exchange, 404, Map.of("error", "not found")));
        server.start();
        authenticateAs("user-1");

        assertThatThrownBy(() -> client().getProject(id))
                .isInstanceOf(CatalogueNotFoundException.class)
                .hasMessageContaining(id.toString());
    }

    @Test
    void getProject_503_mapsToCatalogueUnavailableException() throws Exception {
        UUID id = UUID.randomUUID();
        server.createContext("/api/v1/projects/" + id, exchange -> respondJson(exchange, 503, Map.of("error", "unavailable")));
        server.start();
        authenticateAs("user-1");

        assertThatThrownBy(() -> client().getProject(id))
                .isInstanceOf(CatalogueUnavailableException.class);
    }

    @Test
    void createProject_409_mapsToCatalogueConflictException() throws Exception {
        UUID orgId = UUID.randomUUID();
        server.createContext("/api/v1/organisations/" + orgId + "/projects", exchange -> {
            if ("POST".equals(exchange.getRequestMethod())) {
                respondJson(exchange, 409, Map.of("error", "conflict"));
            }
        });
        server.start();
        authenticateAs("user-1");

        CatalogueCreateProjectRequest request = new CatalogueCreateProjectRequest("Wing", "wing", "museotek-box");
        assertThatThrownBy(() -> client().createProject(orgId, request))
                .isInstanceOf(CatalogueConflictException.class);
    }

    @Test
    void createProject_toolNotFound_mapsToCatalogueNotFoundException() throws Exception {
        // Regression test for the toolSlug mismatch bug: createProject previously only mapped 403,
        // so a 404 (unrecognised toolSlug) leaked as a raw HttpClientErrorException instead of a
        // clean domain exception. The status handler is now registered once for every call.
        UUID orgId = UUID.randomUUID();
        server.createContext("/api/v1/organisations/" + orgId + "/projects", exchange -> {
            if ("POST".equals(exchange.getRequestMethod())) {
                respondJson(exchange, 404, Map.of("code", "NOT_FOUND", "message", "Authoring tool not found"));
            }
        });
        server.start();
        authenticateAs("user-1");

        CatalogueCreateProjectRequest request = new CatalogueCreateProjectRequest("Wing", "wing", "not-a-real-tool");
        assertThatThrownBy(() -> client().createProject(orgId, request))
                .isInstanceOf(CatalogueNotFoundException.class);
    }

    @Test
    void getProject_408_mapsToCatalogueTimeoutException() throws Exception {
        UUID id = UUID.randomUUID();
        server.createContext("/api/v1/projects/" + id, exchange -> respondJson(exchange, 408, Map.of("error", "timeout")));
        server.start();
        authenticateAs("user-1");

        assertThatThrownBy(() -> client().getProject(id))
                .isInstanceOf(CatalogueTimeoutException.class);
    }

    @Test
    void getProject_422_mapsToCatalogueUnprocessableException() throws Exception {
        UUID id = UUID.randomUUID();
        server.createContext("/api/v1/projects/" + id, exchange -> respondJson(exchange, 422, Map.of("error", "unprocessable")));
        server.start();
        authenticateAs("user-1");

        assertThatThrownBy(() -> client().getProject(id))
                .isInstanceOf(CatalogueUnprocessableException.class);
    }

    @Test
    void getProject_unexpected4xx_mapsToCatalogueBadResponseException() throws Exception {
        UUID id = UUID.randomUUID();
        server.createContext("/api/v1/projects/" + id, exchange -> respondJson(exchange, 418, Map.of("error", "teapot")));
        server.start();
        authenticateAs("user-1");

        assertThatThrownBy(() -> client().getProject(id))
                .isInstanceOf(CatalogueBadResponseException.class);
    }

    @Test
    void getProject_connectionRefused_mapsToCatalogueUnavailableException() {
        // No server started at all — the RestClient never receives a status code, so this
        // exercises the transport-failure path (ResourceAccessException) rather than mapError().
        authenticateAs("user-1");
        CatalogueClient client = new CatalogueClient("http://localhost:1", Clock.systemUTC());

        assertThatThrownBy(() -> client.getProject(UUID.randomUUID()))
                .isInstanceOf(CatalogueUnavailableException.class);
    }

    @Test
    void createProject_403_mapsToCatalogueForbiddenException() throws Exception {
        UUID orgId = UUID.randomUUID();
        server.createContext("/api/v1/organisations/" + orgId + "/projects", exchange -> {
            if ("POST".equals(exchange.getRequestMethod())) {
                respondJson(exchange, 403, Map.of("error", "forbidden"));
            }
        });
        server.start();
        authenticateAs("user-1");

        CatalogueCreateProjectRequest request = new CatalogueCreateProjectRequest("Wing", "wing", "museotek-box");
        assertThatThrownBy(() -> client().createProject(orgId, request))
                .isInstanceOf(CatalogueForbiddenException.class)
                .hasMessageContaining(orgId.toString());
    }

    @Test
    void deleteProject_404_mapsToCatalogueNotFoundException() throws Exception {
        UUID id = UUID.randomUUID();
        server.createContext("/api/v1/projects/" + id, exchange -> {
            exchange.sendResponseHeaders(404, -1);
            exchange.close();
        });
        server.start();
        authenticateAs("user-1");

        assertThatThrownBy(() -> client().deleteProject(id))
                .isInstanceOf(CatalogueNotFoundException.class);
    }

    @Test
    void listOrganisations_success_sendsBearerAndReturnsDeserialisedList() throws Exception {
        UUID orgA = UUID.randomUUID();
        UUID orgB = UUID.randomUUID();
        java.util.concurrent.atomic.AtomicReference<String> authorization = new java.util.concurrent.atomic.AtomicReference<>();
        server.createContext("/api/v1/organisations", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            respondJson(exchange, 200, java.util.List.of(
                    Map.of("id", orgA.toString(), "name", "Benaki Museum", "slug", "benaki", "status", "ACTIVE"),
                    Map.of("id", orgB.toString(), "name", "Museum of Antiquities", "slug", "moa", "status", "ACTIVE")));
        });
        server.start();
        authenticateAs("admin-1");

        java.util.List<CatalogueOrganisationDto> result = client().listOrganisations();

        assertThat(authorization.get()).isEqualTo("Bearer test-token");
        assertThat(result).extracting(CatalogueOrganisationDto::id).containsExactly(orgA.toString(), orgB.toString());
        assertThat(result).extracting(CatalogueOrganisationDto::name).containsExactly("Benaki Museum", "Museum of Antiquities");
    }

    @Test
    void getOrganisation_404_mapsToCatalogueNotFoundException() throws Exception {
        UUID orgId = UUID.randomUUID();
        server.createContext("/api/v1/organisations/" + orgId, exchange -> respondJson(exchange, 404, Map.of("error", "not found")));
        server.start();
        authenticateAs("user-1");

        assertThatThrownBy(() -> client().getOrganisation(orgId))
                .isInstanceOf(CatalogueNotFoundException.class);
    }

    @Test
    void catalogueMemberRoleFields_areRead_andMissingOnesAreEmptyOrNull() throws Exception {
        UUID projectId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        Map<String, Object> project = new java.util.HashMap<>(projectBody(projectId, orgId, "Ancient Egypt Wing"));
        project.put("permissions", Map.of("edit", true, "delete", false, "inviteCurators", true));
        Map<String, Object> organisation = new java.util.HashMap<>(organisationBody(orgId, "Benaki Museum"));
        organisation.put("permissions", Map.of("createProject", true, "manageMembers", false));
        server.createContext("/api/v1/projects/" + projectId, exchange -> respondJson(exchange, 200, project));
        server.createContext("/api/v1/organisations/" + orgId, exchange -> respondJson(exchange, 200, organisation));
        server.createContext("/api/v1/me/authorization", exchange -> respondJson(exchange, 200, Map.of(
                "subject", "user-1",
                "platformAdmin", false,
                "managedOrganisations", java.util.List.of(),
                "projectMemberships", java.util.List.of(),
                "memberOrganisations", java.util.List.of(orgId.toString()),
                "createdProjects", java.util.List.of(Map.of("projectId", projectId.toString(), "orgId", orgId.toString())),
                "etag", "etag-1",
                "ttlSeconds", 60)));
        UUID oldProjectId = UUID.randomUUID();
        server.createContext("/api/v1/projects/" + oldProjectId, exchange ->
                respondJson(exchange, 200, projectBody(oldProjectId, orgId, "No permissions")));
        server.start();
        authenticateAs("user-1");
        CatalogueClient client = client();

        assertThat(client.getProject(projectId).permissions())
                .isEqualTo(new CatalogueProjectDto.Permissions(true, false, true));
        assertThat(client.getOrganisation(orgId).permissions())
                .isEqualTo(new CatalogueOrganisationDto.Permissions(true, false));
        CatalogueMeAuthorizationDto me = client.getMeAuthorization();
        assertThat(me.memberOrganisations()).containsExactly(orgId.toString());
        assertThat(me.createdProjects())
                .containsExactly(new CatalogueMeAuthorizationDto.CreatedProjectView(projectId.toString(), orgId.toString()));

        // An older Catalogue that sends none of these.
        assertThat(client.getProject(oldProjectId).permissions()).isNull();
        CatalogueMeAuthorizationDto old = new CatalogueMeAuthorizationDto("user-2", false, java.util.List.of(),
                java.util.List.of(), null, null, "etag-2", 60);
        assertThat(old.memberOrganisations()).isEmpty();
        assertThat(old.createdProjects()).isEmpty();
    }

    @Test
    void peopleCalls_useCataloguesMethodsPathsAndBodies() throws Exception {
        UUID orgId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID invitationId = UUID.randomUUID();
        java.util.List<String> seen = new java.util.concurrent.CopyOnWriteArrayList<>();
        com.sun.net.httpserver.HttpHandler handler = exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes());
            seen.add(exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath() + " " + body);
            if ("DELETE".equals(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(204, -1);
                exchange.close();
            } else {
                respondJson(exchange, 200, Map.of("id", "x", "email", "maria@museum.gr", "role", "MEMBER"));
            }
        };
        server.createContext("/api/v1/organisations", handler);
        server.createContext("/api/v1/projects", handler);
        server.createContext("/api/v1/invitations", handler);
        server.start();
        authenticateAs("manager");
        CatalogueClient client = client();

        client.inviteToOrganisation(orgId, "maria@museum.gr", "MEMBER");
        client.inviteCurator(projectId, "eleni@museum.gr");
        client.changeOrgMemberRole(orgId, userId, "MANAGER");
        client.removeOrgMember(orgId, userId);
        client.revokeInvitation(invitationId);

        assertThat(seen.get(0)).startsWith("POST /api/v1/organisations/" + orgId + "/invitations ")
                .contains("\"email\":\"maria@museum.gr\"").contains("\"role\":\"MEMBER\"");
        assertThat(seen.get(1)).isEqualTo("POST /api/v1/projects/" + projectId + "/invitations {\"email\":\"eleni@museum.gr\"}");
        assertThat(seen.get(2)).isEqualTo("PUT /api/v1/organisations/" + orgId + "/members/" + userId + " {\"role\":\"MANAGER\"}");
        assertThat(seen.get(3)).isEqualTo("DELETE /api/v1/organisations/" + orgId + "/members/" + userId + " ");
        assertThat(seen.get(4)).isEqualTo("POST /api/v1/invitations/" + invitationId + "/revoke ");
    }

    @Test
    void getMeAuthorization_secondCallWithinTtl_isServedFromCacheWithoutANetworkRoundTrip() throws Exception {
        AtomicInteger hits = new AtomicInteger();
        server.createContext("/api/v1/me/authorization", exchange -> {
            hits.incrementAndGet();
            respondJson(exchange, 200, Map.of(
                    "subject", "user-1",
                    "platformAdmin", false,
                    "managedOrganisations", java.util.List.of(),
                    "projectMemberships", java.util.List.of(),
                    "etag", "etag-1",
                    "ttlSeconds", 60
            ));
        });
        server.start();
        authenticateAs("user-1");
        CatalogueClient client = client();

        CatalogueMeAuthorizationDto first = client.getMeAuthorization();
        CatalogueMeAuthorizationDto second = client.getMeAuthorization();

        assertThat(hits.get()).isEqualTo(1);
        assertThat(second).isEqualTo(first);
    }

    @Test
    void getMeAuthorization_afterTtlExpiry_sendsIfNoneMatchAndKeepsCachedDtoOn304() throws Exception {
        AtomicInteger hits = new AtomicInteger();
        AtomicInteger secondRequestIfNoneMatchHeaderCount = new AtomicInteger();
        server.createContext("/api/v1/me/authorization", exchange -> {
            int hitNumber = hits.incrementAndGet();
            if (hitNumber == 1) {
                respondJson(exchange, 200, Map.of(
                        "subject", "user-1",
                        "platformAdmin", false,
                        "managedOrganisations", java.util.List.of(),
                        "projectMemberships", java.util.List.of(),
                        "etag", "etag-1",
                        "ttlSeconds", 0
                ));
            } else {
                if ("etag-1".equals(exchange.getRequestHeaders().getFirst("If-None-Match"))) {
                    secondRequestIfNoneMatchHeaderCount.incrementAndGet();
                }
                exchange.sendResponseHeaders(304, -1);
                exchange.close();
            }
        });
        server.start();
        authenticateAs("user-1");
        CatalogueClient client = client();

        CatalogueMeAuthorizationDto first = client.getMeAuthorization();
        Thread.sleep(10); // ensure Instant.now() has moved past the (already-expired) ttl
        CatalogueMeAuthorizationDto second = client.getMeAuthorization();

        assertThat(hits.get()).isEqualTo(2);
        assertThat(secondRequestIfNoneMatchHeaderCount.get()).isEqualTo(1);
        assertThat(second).isEqualTo(first);
    }

    @Test
    void getMeAuthorization_withNoJwtInContext_throwsIllegalStateException() {
        assertThatThrownBy(() -> client().getMeAuthorization())
                .isInstanceOf(IllegalStateException.class);
        assertThat(CurrentPrincipal.jwt()).isEmpty();
    }
}
