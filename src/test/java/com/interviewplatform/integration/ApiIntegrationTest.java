package com.interviewplatform.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * End-to-end API tests against a real MySQL 8 (Testcontainers) with the real Flyway migrations and the real
 * security filter chain. Skipped automatically when Docker is not available.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class ApiIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0");

    private static final String PASSWORD = "Str0ng!Passw0rd";
    private static final byte[] PDF = "%PDF-1.7\n1 0 obj\n<<>>\nendobj\n%%EOF".getBytes(StandardCharsets.US_ASCII);

    @Autowired
    private MockMvc mvc;
    private final ObjectMapper json = new ObjectMapper();

    private record Session(String email, String accessToken, String refreshCookie) {
    }

    // ------------------------------------------------------------------ helpers

    private static String uniqueEmail() {
        return "user-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
    }

    private void register(String email) throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Test User\",\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isCreated());
    }

    private MvcResult loginRaw(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}")).andReturn();
    }

    private static String refreshCookieOf(MvcResult result) {
        for (String header : result.getResponse().getHeaders("Set-Cookie")) {
            if (header.startsWith("refresh_token=")) {
                return header.substring("refresh_token=".length(), header.indexOf(';'));
            }
        }
        return null;
    }

    private Session newUser() throws Exception {
        String email = uniqueEmail();
        register(email);
        MvcResult login = loginRaw(email, PASSWORD);
        assertThat(login.getResponse().getStatus()).isEqualTo(200);
        String token = json.readTree(login.getResponse().getContentAsString()).get("accessToken").asText();
        return new Session(email, token, refreshCookieOf(login));
    }

    private static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder builder, Session s) {
        return builder.header("Authorization", "Bearer " + s.accessToken());
    }

    private JsonNode read(MvcResult r) throws Exception {
        return json.readTree(r.getResponse().getContentAsString());
    }

    private long createInterview(Session s, int daysAhead) throws Exception {
        String when = LocalDateTime.now().plusDays(daysAhead).withNano(0).toString();
        MvcResult r = mvc.perform(as(post("/api/interviews"), s).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"Acme\",\"jobRole\":\"Java Developer\",\"interviewAt\":\"" + when
                                + "\",\"type\":\"TECHNICAL\",\"notes\":\"<b>bold</b>\"}"))
                .andExpect(status().isCreated()).andReturn();
        return read(r).get("id").asLong();
    }

    // ------------------------------------------------------------------ authentication

    @Test
    void registerLoginAndReadOwnProfileWithoutLeakingSecrets() throws Exception {
        Session s = newUser();
        mvc.perform(as(get("/api/users/me"), s))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(s.email()))
                .andExpect(jsonPath("$.roles[0]").value("USER"))
                .andExpect(content().string(not(containsString("password"))))
                .andExpect(content().string(not(containsString("$2a$"))));
    }

    @Test
    void invalidCredentialsAndDuplicatesAndWeakPasswordsAreRejected() throws Exception {
        Session s = newUser();
        assertThat(loginRaw(s.email(), "Wr0ng!Password").getResponse().getStatus()).isEqualTo(401);
        assertThat(loginRaw("nobody-" + UUID.randomUUID() + "@example.com", PASSWORD).getResponse().getStatus()).isEqualTo(401);
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Dup\",\"email\":\"" + s.email() + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Weak\",\"email\":\"" + uniqueEmail() + "\",\"password\":\"password\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("password"));
    }

    @Test
    void protectedEndpointsRequireAValidToken() throws Exception {
        mvc.perform(get("/api/interviews")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(get("/api/interviews").header("Authorization", "Bearer garbage.token.value"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void fiveFailedLoginsLockTheAccount() throws Exception {
        Session s = newUser();
        for (int i = 0; i < 5; i++) {
            assertThat(loginRaw(s.email(), "Wr0ng!Password").getResponse().getStatus()).isEqualTo(401);
        }
        assertThat(loginRaw(s.email(), PASSWORD).getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void refreshTokensRotateAndReuseRevokesTheFamily() throws Exception {
        Session s = newUser();
        // The cookie endpoints require the custom header (CSRF defence).
        mvc.perform(post("/api/auth/refresh").cookie(new Cookie("refresh_token", s.refreshCookie())))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/refresh").header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isUnauthorized());

        MvcResult first = mvc.perform(post("/api/auth/refresh").header("X-Requested-With", "XMLHttpRequest")
                        .cookie(new Cookie("refresh_token", s.refreshCookie())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(header().string("Set-Cookie", containsString("HttpOnly")))
                .andExpect(header().string("Set-Cookie", containsString("SameSite=Strict"))).andReturn();
        String rotated = refreshCookieOf(first);
        assertThat(rotated).isNotBlank().isNotEqualTo(s.refreshCookie());

        Thread.sleep(10_500);   // the race-tolerance window for parallel requests is 10 seconds

        // Presenting the old token again is treated as theft: 401 and the whole family is revoked.
        mvc.perform(post("/api/auth/refresh").header("X-Requested-With", "XMLHttpRequest")
                        .cookie(new Cookie("refresh_token", s.refreshCookie())))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/refresh").header("X-Requested-With", "XMLHttpRequest")
                        .cookie(new Cookie("refresh_token", rotated)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutAndPasswordChangeRevokeRefreshTokens() throws Exception {
        Session s = newUser();
        mvc.perform(post("/api/auth/logout").header("X-Requested-With", "XMLHttpRequest")
                        .cookie(new Cookie("refresh_token", s.refreshCookie())))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/auth/refresh").header("X-Requested-With", "XMLHttpRequest")
                        .cookie(new Cookie("refresh_token", s.refreshCookie())))
                .andExpect(status().isUnauthorized());

        MvcResult login = loginRaw(s.email(), PASSWORD);
        Session again = new Session(s.email(), read(login).get("accessToken").asText(), refreshCookieOf(login));
        mvc.perform(as(put("/api/users/me/password"), again).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"N3w!Password99\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/auth/refresh").header("X-Requested-With", "XMLHttpRequest")
                        .cookie(new Cookie("refresh_token", again.refreshCookie())))
                .andExpect(status().isUnauthorized());
        assertThat(loginRaw(s.email(), "N3w!Password99").getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void forgotPasswordNeverRevealsWhetherAnAccountExists() throws Exception {
        Session s = newUser();
        String known = mvc.perform(post("/api/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + s.email() + "\"}")).andExpect(status().isAccepted()).andReturn()
                .getResponse().getContentAsString();
        String unknown = mvc.perform(post("/api/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"ghost-" + UUID.randomUUID() + "@example.com\"}")).andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        assertThat(known).isEqualTo(unknown);
        mvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"not-a-real-token\",\"newPassword\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------------ authorization and ownership (IDOR)

    @Test
    void usersCannotReadOrChangeEachOthersInterviews() throws Exception {
        Session a = newUser();
        Session b = newUser();
        long id = createInterview(a, 10);

        mvc.perform(as(get("/api/interviews/" + id), a)).andExpect(status().isOk());
        mvc.perform(as(get("/api/interviews/" + id), b)).andExpect(status().isNotFound());
        mvc.perform(as(put("/api/interviews/" + id), b).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"Hacked\",\"jobRole\":\"x\",\"interviewAt\":\"2030-01-01T10:00:00\",\"type\":\"HR\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(as(delete("/api/interviews/" + id), b)).andExpect(status().isNotFound());
        mvc.perform(as(get("/api/interviews"), b)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(as(get("/api/interviews/" + id), a)).andExpect(status().isOk())
                .andExpect(jsonPath("$.companyName").value("Acme"));
    }

    @Test
    void interviewCrudSearchAndValidation() throws Exception {
        Session a = newUser();
        long id = createInterview(a, 5);
        mvc.perform(as(get("/api/interviews?q=acme&status=SCHEDULED&sort=companyName&dir=desc"), a))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(as(put("/api/interviews/" + id), a).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"Globex\",\"jobRole\":\"QA\",\"interviewAt\":\"2030-01-01T10:00:00\",\"type\":\"HR\",\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.companyName").value("Globex"))
                .andExpect(jsonPath("$.status").value("COMPLETED"));
        mvc.perform(as(post("/api/interviews"), a).contentType(MediaType.APPLICATION_JSON).content("{\"companyName\":\"\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mvc.perform(as(delete("/api/interviews/" + id), a)).andExpect(status().isNoContent());
        mvc.perform(as(get("/api/interviews/" + id), a)).andExpect(status().isNotFound());
    }

    @Test
    void normalUsersCannotUseAdminEndpoints() throws Exception {
        Session a = newUser();
        mvc.perform(as(get("/api/admin/stats"), a)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(get("/api/admin/stats")).andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------ study plans and dashboard

    @Test
    void studyPlanGenerationOwnershipAndProgress() throws Exception {
        Session a = newUser();
        Session b = newUser();
        long interviewId = createInterview(a, 12);
        MvcResult categories = mvc.perform(as(get("/api/library/categories"), a)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(10)).andReturn();
        long c1 = read(categories).get(0).get("id").asLong();
        long c2 = read(categories).get(1).get("id").asLong();

        MvcResult generated = mvc.perform(as(post("/api/study-plans"), a).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"interviewId\":" + interviewId + ",\"dailyMinutes\":120,\"skillLevel\":\"BEGINNER\","
                                + "\"subjectIds\":[" + c1 + "," + c2 + "],\"methods\":[\"READING\",\"QUESTIONS\",\"REVISION\",\"MOCK_INTERVIEW\"]}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.tasks").isNotEmpty())
                .andExpect(jsonPath("$.summary.percentComplete").value(0)).andReturn();
        long planId = read(generated).get("summary").get("id").asLong();
        long taskId = read(generated).get("tasks").get(0).get("id").asLong();

        mvc.perform(as(get("/api/study-plans/" + planId), b)).andExpect(status().isNotFound());
        mvc.perform(as(patch("/api/tasks/" + taskId + "/status"), b).contentType(MediaType.APPLICATION_JSON)
                .content("{\"completed\":true}")).andExpect(status().isNotFound());
        mvc.perform(as(post("/api/study-plans/" + planId + "/reschedule"), b)).andExpect(status().isNotFound());
        mvc.perform(as(delete("/api/study-plans/" + planId), b)).andExpect(status().isNotFound());

        mvc.perform(as(patch("/api/tasks/" + taskId + "/status"), a).contentType(MediaType.APPLICATION_JSON)
                .content("{\"completed\":true}")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"));
        mvc.perform(as(get("/api/dashboard"), a)).andExpect(status().isOk())
                .andExpect(jsonPath("$.completedTasks").value(1))
                .andExpect(jsonPath("$.totalInterviews").value(1))
                .andExpect(jsonPath("$.weekly.length()").value(7));
        mvc.perform(as(get("/api/dashboard"), b)).andExpect(status().isOk())
                .andExpect(jsonPath("$.completedTasks").value(0)).andExpect(jsonPath("$.totalInterviews").value(0));
    }

    @Test
    void impossiblePlansAreRejected() throws Exception {
        Session a = newUser();
        mvc.perform(as(post("/api/study-plans"), a).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetDate\":\"2020-01-01\",\"dailyMinutes\":60,\"skillLevel\":\"BEGINNER\",\"subjectIds\":[1],\"methods\":[\"READING\"]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(as(post("/api/study-plans"), a).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetDate\":\"2030-01-01\",\"dailyMinutes\":5,\"skillLevel\":\"BEGINNER\",\"subjectIds\":[1],\"methods\":[\"READING\"]}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    // ------------------------------------------------------------------ resume upload

    @Test
    void resumeUploadIsValidatedAndPrivate() throws Exception {
        Session a = newUser();
        Session b = newUser();
        mvc.perform(as(multipart(HttpMethod.PUT, "/api/resumes/me").file(new MockMultipartFile("file", "cv.txt", "text/plain", "hello".getBytes())), a))
                .andExpect(status().isBadRequest());
        mvc.perform(as(multipart(HttpMethod.PUT, "/api/resumes/me").file(
                        new MockMultipartFile("file", "cv.pdf", "application/pdf", "<html>not a pdf</html>".getBytes())), a))
                .andExpect(status().isBadRequest());
        mvc.perform(as(multipart(HttpMethod.PUT, "/api/resumes/me").file(new MockMultipartFile("file", "../../cv.pdf", "application/pdf", PDF)), a))
                .andExpect(status().isOk()).andExpect(jsonPath("$.originalFilename").value("cv.pdf"));

        mvc.perform(as(get("/api/resumes/me/file"), a)).andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(PDF));
        mvc.perform(as(get("/api/resumes/me"), b)).andExpect(status().isNotFound());
        mvc.perform(as(get("/api/resumes/me/file"), b)).andExpect(status().isNotFound());
        mvc.perform(get("/api/resumes/me/file")).andExpect(status().isUnauthorized());

        mvc.perform(as(delete("/api/resumes/me"), a)).andExpect(status().isNoContent());
        mvc.perform(as(get("/api/resumes/me"), a)).andExpect(status().isNotFound());
    }

    // ------------------------------------------------------------------ library, injection, headers, CORS

    @Test
    void libraryIsSeededAndBookmarksAndProgressArePerUser() throws Exception {
        Session a = newUser();
        Session b = newUser();
        MvcResult search = mvc.perform(as(get("/api/library/questions?q=HashMap"), a)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").isNotEmpty()).andReturn();
        long questionId = read(search).get("content").get(0).get("id").asLong();
        assertThat(read(search).get("content").get(0).has("answer")).isFalse();

        mvc.perform(as(put("/api/library/questions/" + questionId + "/bookmark"), a)).andExpect(status().isOk())
                .andExpect(jsonPath("$.bookmarked").value(true)).andExpect(jsonPath("$.answer").isNotEmpty());
        mvc.perform(as(put("/api/library/questions/" + questionId + "/progress"), a).contentType(MediaType.APPLICATION_JSON)
                .content("{\"completed\":true,\"weak\":true}")).andExpect(status().isOk());
        mvc.perform(as(get("/api/library/bookmarks"), a)).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(as(get("/api/library/weak"), a)).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(as(get("/api/library/bookmarks"), b)).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(as(get("/api/library/questions/" + questionId), b)).andExpect(jsonPath("$.bookmarked").value(false))
                .andExpect(jsonPath("$.completed").value(false));
        mvc.perform(as(delete("/api/library/questions/" + questionId + "/bookmark"), a)).andExpect(jsonPath("$.bookmarked").value(false));
    }

    @Test
    void injectionStringsAreHandledAsPlainText() throws Exception {
        Session a = newUser();
        createInterview(a, 3);
        for (String payload : new String[] {"' OR '1'='1", "%27%20OR%201%3D1%20--", "%25", "_", "<script>alert(1)</script>"}) {
            mvc.perform(as(get("/api/interviews").param("q", payload), a)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(0));
            mvc.perform(as(get("/api/library/questions").param("q", payload), a)).andExpect(status().isOk());
        }
        mvc.perform(as(get("/api/interviews").param("sort", "id; DROP TABLE users"), a)).andExpect(status().isOk());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@example.com' OR '1'='1\",\"password\":\"x\"}"))
                .andExpect(status().isBadRequest());
        // The stored note keeps its markup as data; escaping happens in the React UI.
        mvc.perform(as(get("/api/interviews"), a)).andExpect(jsonPath("$.content[0].notes").value("<b>bold</b>"));
    }

    @Test
    void securityHeadersArePresentAndErrorsLeakNothing() throws Exception {
        mvc.perform(get("/api/health")).andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().exists("Content-Security-Policy"));
        mvc.perform(get("/api/does-not-exist")).andExpect(status().isUnauthorized());
        Session a = newUser();
        mvc.perform(as(get("/api/does-not-exist"), a)).andExpect(status().isNotFound())
                .andExpect(content().string(not(containsString("Exception"))))
                .andExpect(content().string(not(containsString("at com."))));
    }

    @Test
    void corsOnlyAllowsTheConfiguredFrontendOrigin() throws Exception {
        mvc.perform(options("/api/auth/login").header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "content-type,x-requested-with"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
        mvc.perform(options("/api/auth/login").header("Origin", "http://evil.example")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
    }
}
