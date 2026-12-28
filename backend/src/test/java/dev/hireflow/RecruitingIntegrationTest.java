package dev.hireflow;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.DriverManager;
import java.util.Base64;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class RecruitingIntegrationTest {
    private static final String PASSWORD = "test-only-credential-123";
    private static final String AUTHORIZATION = "Basic " + Base64.getEncoder()
            .encodeToString(("recruiter:" + PASSWORD).getBytes(StandardCharsets.UTF_8));
    private static EmbeddedPostgres postgres;
    @Autowired MockMvc http;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) throws IOException {
        postgres = EmbeddedPostgres.start();
        registry.add("spring.datasource.url", () -> postgres.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "");
        registry.add("hireflow.password", () -> PASSWORD);
    }

    @org.junit.jupiter.api.AfterAll
    static void closeDatabase() throws IOException {
        if (postgres != null) postgres.close();
    }

    @Test
    void protectsCandidateDataAndRejectsUnapprovedOrigins() throws Exception {
        http.perform(get("/api/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ok"));
        http.perform(get("/api/candidates")).andExpect(status().isUnauthorized());
        http.perform(options("/api/candidates").header("Origin", "https://untrusted.example")
                .header("Access-Control-Request-Method", "GET")).andExpect(status().isForbidden());
    }

    @Test
    void createsAndMovesApplicationWithAuditTrailAndRejectsDuplicates() throws Exception {
        http.perform(post("/api/jobs").header("Authorization", AUTHORIZATION)
                .contentType("application/json").content("{\"title\":\" \",\"description\":\"Test\"}"))
                .andExpect(status().isBadRequest());
        http.perform(post("/api/jobs").header("Authorization", AUTHORIZATION)
                .contentType("application/json").content("{\"title\":\"Backend Engineer\",\"description\":\"Synthetic job\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(1));
        http.perform(post("/api/candidates").header("Authorization", AUTHORIZATION)
                .contentType("application/json").content("{\"name\":\"Demo Candidate\",\"email\":\"demo@example.com\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(1));
        for (int expected : new int[]{201, 409}) {
            http.perform(post("/api/applications").header("Authorization", AUTHORIZATION)
                    .contentType("application/json").content("{\"jobId\":1,\"candidateId\":1}"))
                    .andExpect(status().is(expected));
        }
        http.perform(patch("/api/applications/1/stage").header("Authorization", AUTHORIZATION)
                .contentType("application/json").content("{\"stage\":\"HIRED\",\"version\":0}"))
                .andExpect(status().isConflict());
        http.perform(patch("/api/applications/1/stage").header("Authorization", AUTHORIZATION)
                .contentType("application/json").content("{\"stage\":\"SCREENING\",\"version\":0}"))
                .andExpect(status().isNoContent());
        http.perform(patch("/api/applications/1/stage").header("Authorization", AUTHORIZATION)
                .contentType("application/json").content("{\"stage\":\"INTERVIEW\",\"version\":0}"))
                .andExpect(status().isConflict());
        http.perform(get("/api/applications/1/history").header("Authorization", AUTHORIZATION))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].next_stage").value("SCREENING"));
        http.perform(get("/api/metrics").header("Authorization", AUTHORIZATION))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].total").value(1));
        http.perform(post("/api/candidates").header("Authorization", AUTHORIZATION)
                .contentType("application/json").content("{\"name\":\"Second Candidate\",\"email\":\"second@example.com\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(2));
        http.perform(patch("/api/jobs/1/state").header("Authorization", AUTHORIZATION)
                .contentType("application/json").content("{\"expectedState\":\"OPEN\",\"state\":\"CLOSED\"}"))
                .andExpect(status().isNoContent());
        http.perform(patch("/api/jobs/1/state").header("Authorization", AUTHORIZATION)
                .contentType("application/json").content("{\"expectedState\":\"OPEN\",\"state\":\"CLOSED\"}"))
                .andExpect(status().isConflict());
        http.perform(post("/api/applications").header("Authorization", AUTHORIZATION)
                .contentType("application/json").content("{\"jobId\":1,\"candidateId\":2}"))
                .andExpect(status().isUnprocessableEntity());
        http.perform(get("/api/jobs").header("Authorization", AUTHORIZATION))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].state").value("CLOSED"));
        http.perform(patch("/api/jobs/1/state").header("Authorization", AUTHORIZATION)
                .contentType("application/json").content("{\"expectedState\":\"CLOSED\",\"state\":\"OPEN\"}"))
                .andExpect(status().isNoContent());
        http.perform(post("/api/applications").header("Authorization", AUTHORIZATION)
                .contentType("application/json").content("{\"jobId\":1,\"candidateId\":2}"))
                .andExpect(status().isCreated());
        try (var freshConnection = DriverManager.getConnection(postgres.getJdbcUrl("postgres", "postgres"), "postgres", "");
             var statement = freshConnection.prepareStatement("SELECT stage, version FROM applications WHERE id=1");
             var data = statement.executeQuery()) {
            data.next();
            assertEquals("SCREENING", data.getString("stage"));
            assertEquals(1L, data.getLong("version"));
        }
    }
}
