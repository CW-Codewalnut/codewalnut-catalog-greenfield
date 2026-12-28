package com.codewalnut.catalog;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import com.nimbusds.jose.jwk.source.ImmutableSecret;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class CatalogHttpIntegrationTest {
    private static final String JWT_SECRET = "integration-test-secret-key-at-least-32-bytes";

    @Container
    private static final MongoDBContainer MONGO =
        new MongoDBContainer(DockerImageName.parse("mongo:7.0"));

    @Autowired MockMvc mvc;
    @Autowired MongoTemplate mongo;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("MONGO_URI", MONGO::getReplicaSetUrl);
        registry.add("JWT_SECRET", () -> JWT_SECRET);
    }

    @BeforeEach
    void seedProducts() {
        mongo.remove(new Query(), Product.class);
        mongo.insertAll(List.of(
            product("FIX-001", "Alpha Drill", "alpha drill", "TOOLS", 10000, true),
            product("FIX-002", "Alpha Drill", "alpha drill", "TOOLS", 12000, true),
            product("FIX-003", "Alpha Driver", "alpha driver", "TOOLS", 9000, true),
            product("FIX-004", "Alpha Hidden", "alpha hidden", "TOOLS", 5000, false),
            product("FIX-005", "A+B Adapter", "a+b adapter", "ELECTRONICS", 7000, true),
            product("FIX-006", "AB Adapter", "ab adapter", "ELECTRONICS", 6000, true),
            product("FIX-007", "Alpha Notebook", "alpha notebook", "OFFICE", 1300, true)
        ));
    }

    @Test
    void enforcesMissingMalformedInvalidExpiredAndInsufficientRoleTokens() throws Exception {
        mvc.perform(get("/api/products/search"))
            .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/products/search").header("Authorization", "Bearer not-a-jwt"))
            .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/products/search").header("Authorization", "Bearer " + token(
                List.of("VIEWER"), "codewalnut-catalog", Instant.now().plusSeconds(600),
                "different-integration-secret-key-123456")))
            .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/products/search").header("Authorization", "Bearer " + token(
                List.of("VIEWER"), "codewalnut-catalog", Instant.now().minusSeconds(1), JWT_SECRET)))
            .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/products/search").header("Authorization", "Bearer " + token(
                List.of("VIEWER"), "unexpected-issuer", Instant.now().plusSeconds(600), JWT_SECRET)))
            .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/products/search").header("Authorization", "Bearer " + token(
                List.of(), "codewalnut-catalog", Instant.now().plusSeconds(600), JWT_SECRET)))
            .andExpect(status().isForbidden());

        mvc.perform(patch("/api/products/FIX-001/visibility")
                .header("Authorization", "Bearer " + token(List.of("VIEWER"))))
            .andExpect(status().isForbidden());
        mvc.perform(patch("/api/products/FIX-001/visibility")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"active\":false}"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void searchesLiteralPrefixesAndReturnsDeterministicServerPages() throws Exception {
        mvc.perform(get("/api/products/search")
                .header("Authorization", "Bearer " + token(List.of("VIEWER")))
                .param("q", " ALPHA ")
                .param("category", "TOOLS")
                .param("page", "0")
                .param("size", "2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items.length()").value(2))
            .andExpect(jsonPath("$.items[0].id").value("FIX-001"))
            .andExpect(jsonPath("$.items[1].id").value("FIX-002"))
            .andExpect(jsonPath("$.items[0].nameKey").doesNotExist())
            .andExpect(jsonPath("$.items[0].active").doesNotExist())
            .andExpect(jsonPath("$.total").value(3))
            .andExpect(jsonPath("$.totalPages").value(2));

        mvc.perform(get("/api/products/search")
                .header("Authorization", "Bearer " + token(List.of("VIEWER")))
                .param("q", "alpha")
                .param("category", "TOOLS")
                .param("page", "1")
                .param("size", "2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items[0].id").value("FIX-003"))
            .andExpect(jsonPath("$.total").value(3));

        mvc.perform(get("/api/products/search")
                .header("Authorization", "Bearer " + token(List.of("VIEWER")))
                .param("q", "alpha")
                .param("category", "TOOLS")
                .param("page", "2")
                .param("size", "2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items.length()").value(0))
            .andExpect(jsonPath("$.total").value(3));

        mvc.perform(get("/api/products/search")
                .header("Authorization", "Bearer " + token(List.of("VIEWER")))
                .param("q", "A+B"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items.length()").value(1))
            .andExpect(jsonPath("$.items[0].id").value("FIX-005"));

        mvc.perform(get("/api/products/search")
                .header("Authorization", "Bearer " + token(List.of("VIEWER")))
                .param("q", ".*"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    void appliesDefaultsCategoryValidationAndPaginationValidation() throws Exception {
        mvc.perform(get("/api/products/search")
                .header("Authorization", "Bearer " + token(List.of("ADMIN"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.page").value(0))
            .andExpect(jsonPath("$.size").value(20));

        mvc.perform(get("/api/products/search")
                .header("Authorization", "Bearer " + token(List.of("VIEWER")))
                .param("q", "alpha")
                .param("category", "OFFICE"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items.length()").value(1))
            .andExpect(jsonPath("$.items[0].id").value("FIX-007"));

        assertBadSearch("category", "TO");
        assertBadSearch("page", "-1");
        assertBadSearch("page", "1001");
        assertBadSearch("size", "0");
        assertBadSearch("size", "101");
        assertBadSearch("size", "not-a-number");
        assertBadSearch("q", "x".repeat(81));

        mvc.perform(get("/api/products/search")
                .header("Authorization", "Bearer " + token(List.of("VIEWER")))
                .param("q", "does not exist"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total").value(0))
            .andExpect(jsonPath("$.totalPages").value(0));
    }

    @Test
    void adminCanHideAndRestoreProductAndUnknownIdIsNotFound() throws Exception {
        String admin = token(List.of("ADMIN"));

        mvc.perform(patch("/api/products/FIX-001/visibility")
                .header("Authorization", "Bearer " + admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"active\":false}"))
            .andExpect(status().isNoContent());
        Product hidden = mongo.findById("FIX-001", Product.class);
        assertEquals("Alpha Drill", hidden.name());
        assertEquals("TOOLS", hidden.category());
        assertEquals(10000L, hidden.priceCents());
        assertEquals(false, hidden.active());

        mvc.perform(get("/api/products/search")
                .header("Authorization", "Bearer " + token(List.of("VIEWER")))
                .param("q", "alpha")
                .param("category", "TOOLS"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total").value(2))
            .andExpect(jsonPath("$.items[0].id").value("FIX-002"));

        mvc.perform(patch("/api/products/FIX-001/visibility")
                .header("Authorization", "Bearer " + admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"active\":true}"))
            .andExpect(status().isNoContent());

        mvc.perform(get("/api/products/search")
                .header("Authorization", "Bearer " + token(List.of("VIEWER")))
                .param("q", "alpha")
                .param("category", "TOOLS"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total").value(3));

        mvc.perform(patch("/api/products/UNKNOWN/visibility")
                .header("Authorization", "Bearer " + admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"active\":false}"))
            .andExpect(status().isNotFound());
    }

    @Test
    void rejectsMissingNullAndWrongTypeVisibilityValues() throws Exception {
        String admin = token(List.of("ADMIN"));

        mvc.perform(patch("/api/products/FIX-001/visibility")
                .header("Authorization", "Bearer " + admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/products/FIX-001/visibility")
                .header("Authorization", "Bearer " + admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"active\":null}"))
            .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/products/FIX-001/visibility")
                .header("Authorization", "Bearer " + admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"active\":{\"invalid\":true}}"))
            .andExpect(status().isBadRequest());
    }

    private void assertBadSearch(String parameter, String value) throws Exception {
        mvc.perform(get("/api/products/search")
                .header("Authorization", "Bearer " + token(List.of("VIEWER")))
                .param(parameter, value))
            .andExpect(status().isBadRequest());
    }

    private static Product product(
        String id, String name, String nameKey, String category, long priceCents, boolean active
    ) {
        return new Product(id, name, nameKey, category, priceCents, active);
    }

    private static String token(List<String> roles) {
        return token(roles, "codewalnut-catalog", Instant.now().plusSeconds(1800), JWT_SECRET);
    }

    private static String token(List<String> roles, String issuer, Instant expiresAt, String secret) {
        Instant now = Instant.now();
        var key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        JwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        var claims = JwtClaimsSet.builder()
            .issuer(issuer)
            .subject("integration-test-user")
            .issuedAt(expiresAt.isBefore(now) ? expiresAt.minusSeconds(60) : now)
            .expiresAt(expiresAt)
            .claim("roles", roles)
            .build();
        return encoder.encode(JwtEncoderParameters.from(
            JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }
}
