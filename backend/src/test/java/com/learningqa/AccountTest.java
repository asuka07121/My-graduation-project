package com.learningqa;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.learningqa.document.DocumentChunker.DocumentChunk;
import com.learningqa.service.DeepSeekService;
import com.learningqa.service.DocumentChunkPersistence;
import com.learningqa.service.EmbeddingService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:accounts;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa", "spring.datasource.password="
})
@AutoConfigureMockMvc
class AccountTest {
    @TempDir static Path folder;
    @DynamicPropertySource
    static void storage(DynamicPropertyRegistry properties) {
        properties.add("app.storage.directory", () -> folder.toString());
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired DocumentChunkPersistence persistence;
    @Autowired ObjectMapper mapper;
    @MockitoBean EmbeddingService embeddings;
    @MockitoBean DeepSeekService deepSeek;

    @BeforeAll
    static void migrate(@Autowired JdbcTemplate jdbc) {
        jdbc.execute("""
                CREATE TABLE learning_document (id BIGINT AUTO_INCREMENT PRIMARY KEY, shared BOOLEAN DEFAULT FALSE,
                    original_name VARCHAR(255), storage_key VARCHAR(255), course_code VARCHAR(10),
                    file_size BIGINT, status VARCHAR(20), created_at TIMESTAMP)
                """);
        jdbc.update("INSERT INTO learning_document (original_name) VALUES ('legacy.pdf')");
        new ResourceDatabasePopulator(new ClassPathResource("db/document-chunk.sql"),
                new ClassPathResource("db/accounts.sql"), new ClassPathResource("db/study.sql")).execute(jdbc.getDataSource());
        jdbc.execute("""
                CREATE TABLE document_embedding (
                    chunk_id BIGINT REFERENCES document_chunk(id) ON DELETE CASCADE,
                    model_name VARCHAR(128), dimension INT, embedding TEXT,
                    UNIQUE (chunk_id, model_name))
                """);
    }

    private ResultActions auth(String route, String username, String password) throws Exception {
        return mvc.perform(post("/api/auth/" + route).contentType("application/json")
                .content(mapper.writeValueAsBytes(Map.of("username", username, "password", password))));
    }

    private String registerAndLogin(String name) throws Exception {
        auth("register", name, "study-408-pass").andExpect(status().isCreated())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        var login = auth("login", name, "study-408-pass").andExpect(status().isOk())
                .andExpect(jsonPath("$.user.username").value(name))
                .andExpect(jsonPath("$.token").isNotEmpty()).andReturn().getResponse();
        return "Bearer " + mapper.readTree(login.getContentAsByteArray()).get("token").asText();
    }

    @Test
    void authenticatesAndRejectsInvalidCredentials() throws Exception {
        auth("register", "!", "short").andExpect(status().isBadRequest());
        String token = registerAndLogin("student");
        assertNotEquals("study-408-pass", jdbc.queryForObject(
                "SELECT password_hash FROM app_user WHERE username='student'", String.class));
        auth("register", "student", "study-408-pass").andExpect(status().isConflict());
        auth("login", "student", "wrong-password").andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.username").value("student"));
        mvc.perform(get("/api/documents").header("Authorization", token + "invalid"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/documents")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/chat")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/chat").header("Authorization", token)
                        .contentType("application/json").content("{\"question\":\" \"}"))
                .andExpect(status().isBadRequest());
    }

    private ResultActions credentialRequest(String path, String token, Map<String,String> fields) throws Exception {
        var request = post("/api/auth/" + path).contentType("application/json")
                .content(mapper.writeValueAsBytes(fields));
        if (token != null) request.header("Authorization", token);
        return mvc.perform(request);
    }

    private String code(ResultActions response) throws Exception {
        return mapper.readTree(response.andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.recoveryCode").isString())
                .andExpect(jsonPath("$.token").doesNotExist())
                .andReturn().getResponse().getContentAsString()).get("recoveryCode").asText();
    }

    @Autowired org.springframework.security.crypto.password.PasswordEncoder recoveryEncoder;

    @Test
    void legacyRecoveryCodeRotatesAndAttemptsAreLimited() throws Exception {
        String name = "legacy_recovery";
        registerAndLogin(name);
        String legacy = "ABCDEF01-23456789-ABCDEF01-23456789";
        jdbc.update("UPDATE app_user SET recovery_hash=? WHERE username=?", recoveryEncoder.encode(legacy), name);
        var body = Map.of("username", name, "recoveryCode", legacy.toLowerCase(), "newPassword", "legacy-test-change");
        String next = code(credentialRequest("reset-password",null,body).andExpect(status().isOk()));
        assertEquals(19, next.length());
        for(int i=0; i<5; i++)
            credentialRequest("reset-password",null,body).andExpect(status().isBadRequest());
        credentialRequest("reset-password",null,body).andExpect(status().isTooManyRequests());
        loginToken(name, "legacy-test-change");
    }

    @Test
    void recoveryIsBoundToUserRotatesAndClosesAllOldSessions() throws Exception {
        String name = "recover_me";
        String password = "example-password@";
        String first = code(credentialRequest("register?withRecoveryCode=true", null,
                Map.of("username", name, "password", password)).andExpect(status().isCreated()));
        assertTrue(first.matches("[A-HJ-NP-Z2-9]{4}(-[A-HJ-NP-Z2-9]{4}){3}"));
        assertNotEquals(first, jdbc.queryForObject("SELECT recovery_hash FROM app_user WHERE username=?", String.class, name));
        String other = registerAndLogin("other_account");
        String a = loginToken(name, password);
        String b = loginToken(name, password);
        String replacement = "different-test-phrase";
        for (String wrong : List.of("other_account", "unknown_user")) {
            credentialRequest("reset-password", null, Map.of("username", wrong, "recoveryCode", first,
                    "newPassword", replacement)).andExpect(status().isBadRequest());
        }
        credentialRequest("reset-password", null, Map.of("username",name,"newPassword",replacement))
                .andExpect(status().isBadRequest());
        credentialRequest("reset-password", null, Map.of("username",name,"recoveryCode",first,"newPassword","short"))
                .andExpect(status().isBadRequest());
        var reset = Map.of("username", name, "recoveryCode",first.toLowerCase().replace("-",""),
                "newPassword",replacement);
        String second = code(credentialRequest("reset-password",null,reset).andExpect(status().isOk()));
        assertNotEquals(first, second);
        credentialRequest("reset-password",null,reset).andExpect(status().isBadRequest());
        for (String bearer : List.of(a,b)) {
            mvc.perform(get("/api/auth/me").header("Authorization",bearer)).andExpect(status().isUnauthorized());
        }
        mvc.perform(get("/api/auth/me").header("Authorization",other)).andExpect(status().isOk());
        auth("login", name, password).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization",loginToken(name, replacement))).andExpect(status().isOk());
        credentialRequest("reset-password", null, Map.of("username",name,"recoveryCode",second,
                "newPassword","another-test-password")).andExpect(status().isOk());
    }

    private String loginToken(String name, String password) throws Exception {
        var response = auth("login",name,password).andExpect(status().isOk()).andReturn().getResponse();
        return "Bearer " + mapper.readTree(response.getContentAsString()).get("token").asText();
    }

    @Test
    void existingAccountCanSetUpRecoveryAndChangePassword() throws Exception {
        String name = "existing_account";
        String token = registerAndLogin(name);
        var current = Map.of("currentPassword","study-408-pass");
        for (String path : List.of("change-password","recovery-code")) {
            credentialRequest(path,null,current).andExpect(status().isUnauthorized());
            credentialRequest(path,token,Map.of("currentPassword","wrong","newPassword","new-test-phrase"))
                    .andExpect(status().isBadRequest());
        }
        String first = code(credentialRequest("recovery-code",token,current).andExpect(status().isOk()));
        String second = code(credentialRequest("recovery-code",token,current).andExpect(status().isOk()));
        assertNotEquals(first,second);
        credentialRequest("reset-password",null,Map.of("username",name,"recoveryCode",first,"newPassword","outdated-code"))
                .andExpect(status().isBadRequest());
        String third = code(credentialRequest("change-password",token, Map.of("currentPassword","study-408-pass",
                "newPassword","new-test-phrase")).andExpect(status().isOk()));
        assertNotEquals(second,third);
        mvc.perform(get("/api/auth/me").header("Authorization",token)).andExpect(status().isUnauthorized());
        credentialRequest("reset-password",null,Map.of("username",name,"recoveryCode",second,"newPassword","outdated-code"))
                .andExpect(status().isBadRequest());
        auth("login", name, "study-408-pass").andExpect(status().isUnauthorized());
        auth("login", name, "new-test-phrase").andExpect(status().isOk());
    }

    @Test
    void logoutOnlyRevokesTheCurrentToken() throws Exception {
        String first = registerAndLogin("logout_test");
        var login = auth("login", "logout_test", "study-408-pass").andExpect(status().isOk())
                .andReturn().getResponse();
        String second = "Bearer " + mapper.readTree(login.getContentAsByteArray()).get("token").asText();
        mvc.perform(post("/api/auth/logout").header("Authorization", first))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/me").header("Authorization", first))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", second))
                .andExpect(status().isOk());
    }

    @Test
    void listUsesPersistedCoverageEvenForLegacyDocumentsAndModelChanges() throws Exception {
        String token = registerAndLogin("coverage");
        long uid = jdbc.queryForObject("SELECT id FROM app_user WHERE username='coverage'", Long.class);
        jdbc.update("INSERT INTO learning_document (user_id, original_name, status) VALUES (?, 'old.pdf', 'UPLOADED')", uid);
        long doc = jdbc.queryForObject("SELECT id FROM learning_document WHERE user_id=?", Long.class, uid);
        jdbc.update("INSERT INTO document_chunk (document_id,page_number,chunk_number,content) VALUES (?,1,1,'A'),(?,1,2,'B')",
                doc,doc);
        var ids = jdbc.queryForList("SELECT id FROM document_chunk WHERE document_id=? ORDER BY id", Long.class,doc);
        String insert = "INSERT INTO document_embedding VALUES (?,?,2,'[1,0]')";
        jdbc.update(insert, ids.get(0), "another-model");
        jdbc.update(insert, ids.get(1), "bge-m3");
        assertStatus(token,"PROCESSING",2,1);
        jdbc.update(insert, ids.get(0), "bge-m3");
        assertStatus(token,"READY",2,2);
        // 列表只读，旧数据不因一次 GET 发生写操作。
        assertEquals("UPLOADED", storedStatus(doc));
        jdbc.update("UPDATE learning_document SET status='READY' WHERE id=?", doc);
        jdbc.update("DELETE FROM document_embedding WHERE chunk_id=?",ids.get(1));
        assertStatus(token,"PROCESSING",2,1);
        verifyNoInteractions(embeddings, deepSeek);
    }

    private void assertStatus(String token, String state, int chunks, int vectors) throws Exception {
        mvc.perform(get("/api/documents").header("Authorization",token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value(state))
                .andExpect(jsonPath("$[0].chunkCount").value(chunks))
                .andExpect(jsonPath("$[0].embeddingCount").value(vectors))
                .andExpect(jsonPath("$[0].storageKey").doesNotExist());
    }

    private String storedStatus(long id) {
        return jdbc.queryForObject("SELECT status FROM learning_document WHERE id=?", String.class, id);
    }

    @Test
    void failedEmbeddingCanResumeAndRebuildInvalidatesReady() throws Exception {
        String auth = registerAndLogin("retry");
        long uid = jdbc.queryForObject("SELECT id FROM app_user WHERE username='retry'", Long.class);
        jdbc.update("INSERT INTO learning_document (user_id, status) VALUES (?, 'PROCESSING')", uid);
        long doc = jdbc.queryForObject("SELECT id FROM learning_document WHERE user_id=?", Long.class, uid);
        jdbc.update("INSERT INTO document_chunk (document_id,page_number,chunk_number,content) VALUES (?,1,1,'内容')",doc);
        String url = "/api/documents/" + doc + "/embeddings";
        when(embeddings.modelName()).thenReturn("bge-m3");
        when(embeddings.embed(anyString())).thenThrow(new IllegalStateException("offline"))
                .thenReturn(new double[]{1, 0}).thenThrow(new IllegalStateException("offline"));
        mvc.perform(post(url).header("Authorization",auth)).andExpect(status().isBadGateway());
        assertEquals("FAILED",storedStatus(doc));
        assertStatus(auth,"FAILED",1,0);
        mvc.perform(post(url).header("Authorization",auth)).andExpect(status().isOk());
        assertEquals("READY",storedStatus(doc));
        assertStatus(auth,"READY",1,1);
        // 推理失败不能破坏原有可用向量。
        mvc.perform(post(url).header("Authorization",auth)).andExpect(status().isBadGateway());
        assertEquals("READY",storedStatus(doc));
        assertStatus(auth,"READY",1,1);
        persistence.replace(uid, doc, List.of(new DocumentChunk(1, 1, "新内容")));
        assertEquals("PROCESSING",storedStatus(doc));
        assertStatus(auth,"PROCESSING",1,0);
    }

    @Test
    void invalidPdfOnlyMarksFailedOnExplicitBuild() throws Exception {
        String auth = registerAndLogin("broken");
        var file = new MockMultipartFile("file", "broken.pdf", "application/pdf", "%PDF-invalid".getBytes());
        var response = mvc.perform(multipart("/api/documents/upload").file(file)
                .param("courseCode","OS").header("Authorization",auth))
                .andExpect(status().isOk()).andReturn().getResponse();
        long doc = mapper.readTree(response.getContentAsByteArray()).get("id").asLong();
        String url = "/api/documents/" + doc + "/chunks";
        mvc.perform(get(url).header("Authorization",auth)).andExpect(status().isUnprocessableEntity());
        assertStatus(auth,"UPLOADED",0,0);
        mvc.perform(post(url).header("Authorization",auth)).andExpect(status().isUnprocessableEntity());
        assertEquals("FAILED", storedStatus(doc));
        assertStatus(auth,"FAILED",0,0);
    }

    @Test
    void isolatesFilesChunksEmbeddingsAndModelRequests() throws Exception {
        String owner = registerAndLogin("alice");
        String other = registerAndLogin("bob");
        var file = new MockMultipartFile("file", "notes.pdf", "application/pdf",
                Files.readAllBytes(Path.of("../output/pdf/os-study-notes.pdf")));
        var response = mvc.perform(multipart("/api/documents/upload").file(file)
                .param("courseCode", "OS").param("userId", "999")
                .header("Authorization", owner)).andExpect(status().isOk())
                .andExpect(jsonPath("$.storageKey").doesNotExist()).andReturn().getResponse();
        long id = mapper.readTree(response.getContentAsByteArray()).get("id").asLong();
        String path = "/api/documents/" + id;
        mvc.perform(get("/api/documents").header("Authorization", owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value((int) id))
                .andExpect(jsonPath("$[0].status").value("UPLOADED"))
                .andExpect(jsonPath("$[0].chunkCount").value(0))
                .andExpect(jsonPath("$[0].embeddingCount").value(0));
        mvc.perform(get("/api/documents").header("Authorization", other))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        mvc.perform(get("/api/documents/1/pages").header("Authorization", owner))
                .andExpect(status().isNotFound());
        mvc.perform(post(path + "/chunks").header("Authorization", owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.chunkCount").value(3));
        mvc.perform(get("/api/documents").header("Authorization", owner))
                .andExpect(jsonPath("$[0].status").value("PROCESSING"))
                .andExpect(jsonPath("$[0].chunkCount").value(3));
        var originalIds = jdbc.queryForList("SELECT id FROM document_chunk WHERE document_id=? ORDER BY id",
                Long.class, id);

        for (String endpoint : List.of("/pages", "/chunks")) {
            mvc.perform(get(path + endpoint).header("Authorization", other)).andExpect(status().isNotFound());
        }
        for (String endpoint : List.of("/chunks", "/embeddings", "/search", "/ask")) {
            mvc.perform(post(path + endpoint).header("Authorization", other)
                    .contentType("application/json").content("{\"question\":\"死锁？\"}"))
                    .andExpect(status().isNotFound());
        }
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM document_chunk WHERE document_id=?", Integer.class, id));
        assertEquals(originalIds, jdbc.queryForList("SELECT id FROM document_chunk WHERE document_id=? ORDER BY id",
                Long.class, id));
        verifyNoInteractions(embeddings, deepSeek);
    }
    @Test @org.springframework.transaction.annotation.Transactional
    void loginRoleMustMatchAndStudentMayOnlyReadSharedDocuments() throws Exception {
        String student=registerAndLogin("scope_student");
        registerAndLogin("scope_admin");
        jdbc.update("UPDATE app_user SET role_code='ADMIN' WHERE username='scope_admin'");
        String admin="Bearer "+mapper.readTree(auth("login","scope_admin","study-408-pass")
            .andReturn().getResponse().getContentAsByteArray()).get("token").asText();
        mvc.perform(post("/api/auth/login").contentType("application/json")
            .content(mapper.writeValueAsBytes(Map.of("username","scope_student","password","study-408-pass","role","ADMIN"))))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.token").doesNotExist());
        // 即使上传者后来被撤销管理员权限，也不能通过学生端写公共资料。
        long user=jdbc.queryForObject("SELECT id FROM app_user WHERE username='scope_student'",Long.class);
        jdbc.update("INSERT INTO learning_document(user_id,original_name,shared,status) VALUES(?, 'shared.pdf',TRUE,'READY'),(?, 'personal.pdf',FALSE,'READY')",user,user);
        long shared=jdbc.queryForObject("SELECT id FROM learning_document WHERE user_id=? AND shared=TRUE",Long.class,user);
        long privateId=jdbc.queryForObject("SELECT id FROM learning_document WHERE user_id=? AND shared=FALSE",Long.class,user);
        mvc.perform(get("/api/admin/documents").header("Authorization",admin)).andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].shared").value(true));
        mvc.perform(get("/api/documents").header("Authorization",student)).andExpect(jsonPath("$.length()").value(2));
        mvc.perform(delete("/api/admin/documents/"+privateId).header("Authorization",admin)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/documents/"+shared).header("Authorization",student)).andExpect(status().isNotFound());
        mvc.perform(post("/api/documents/"+shared+"/chunks").header("Authorization",student)).andExpect(status().isNotFound());
        mvc.perform(post("/api/documents/"+shared+"/embeddings").header("Authorization",student)).andExpect(status().isNotFound());
        mvc.perform(get("/api/admin/documents").header("Authorization",student)).andExpect(status().isForbidden());
    }
}
