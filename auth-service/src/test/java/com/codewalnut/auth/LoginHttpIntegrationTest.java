package com.codewalnut.auth;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import javax.crypto.spec.SecretKeySpec;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class LoginHttpIntegrationTest {
    private static final String JWT_SECRET = "integration-test-secret-key-at-least-32-bytes";

    @Container
    private static final MongoDBContainer MONGO =
        new MongoDBContainer(DockerImageName.parse("mongo:7.0"));

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder passwords;
    @Autowired ObjectMapper objectMapper;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("MONGO_URI", MONGO::getReplicaSetUrl);
        registry.add("JWT_SECRET", () -> JWT_SECRET);
    }

    @BeforeEach
    void seedViewer() {
        users.deleteAll();
        users.save(new UserAccount("viewer", passwords.encode("ViewerDemo123!"), "VIEWER"));
    }

    @Test
    void rejectsBlankCredentialsWithBadRequest() throws Exception {
        mvc.perform(post("/api/auth/login")
                .contentType("application/json")
                .content("""
                    {"username":" ","password":"ViewerDemo123!"}
                    """))
            .andExpect(status().isBadRequest());
    }

    @Test
    void unknownUserAndWrongPasswordHaveSameUnauthorizedResponse() throws Exception {
        mvc.perform(post("/api/auth/login")
                .contentType("application/json")
                .content("""
                    {"username":"missing","password":"wrong"}
                    """))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.detail").value("Invalid username or password"));

        mvc.perform(post("/api/auth/login")
                .contentType("application/json")
                .content("""
                    {"username":"viewer","password":"wrong"}
                    """))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.detail").value("Invalid username or password"));
    }

    @Test
    void returnsSignedJwtWithExpectedClaimsAndNoCredentialFields() throws Exception {
        String response = mvc.perform(post("/api/auth/login")
                .contentType("application/json")
                .content("""
                    {"username":"viewer","password":"ViewerDemo123!"}
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.role").value("VIEWER"))
            .andExpect(jsonPath("$.password").doesNotExist())
            .andExpect(jsonPath("$.passwordHash").doesNotExist())
            .andReturn()
            .getResponse()
            .getContentAsString();
        String token = objectMapper.readTree(response).get("accessToken").asText();

        var key = new SecretKeySpec(JWT_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        JwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key)
            .macAlgorithm(MacAlgorithm.HS256)
            .build();
        ((NimbusJwtDecoder) decoder).setJwtValidator(
            JwtValidators.createDefaultWithIssuer("codewalnut-catalog"));
        Jwt jwt = decoder.decode(token);

        assertEquals("viewer", jwt.getSubject());
        assertEquals("codewalnut-catalog", jwt.getIssuer().toString());
        assertEquals(List.of("VIEWER"), jwt.getClaimAsStringList("roles"));
        assertEquals(1800, jwt.getExpiresAt().getEpochSecond() - jwt.getIssuedAt().getEpochSecond());
        assertTrue(jwt.getExpiresAt().isAfter(Instant.now()));
    }
}
