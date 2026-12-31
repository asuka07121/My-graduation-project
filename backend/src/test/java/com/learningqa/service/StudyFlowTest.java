package com.learningqa.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.learningqa.TestTokens;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:practice;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa","spring.datasource.password=","spring.sql.init.encoding=UTF-8",
        "spring.sql.init.schema-locations=classpath:practice-schema.sql,classpath:db/accounts.sql,classpath:db/document-chunk.sql,classpath:db/qa-history.sql,classpath:db/study.sql,classpath:db/dialogue.sql"})
@AutoConfigureMockMvc
@Transactional
class StudyFlowTest {
    @Autowired JdbcTemplate db;
    @Autowired JwtEncoder encoder;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired AccountService accounts;
    @MockitoBean DeepSeekService model;
    @MockitoBean EmbeddingService embeddings;
    private String alice,bob;
    private static final String PATH="/api/study/attempts";
    private static final String REQUEST="""
            {"documentId":1,"count":5,"difficulty":"基础","types":["多选题"]}
            """;
    private static final String CANDIDATE="""
            {"items":[{"source":1,"type":"多选题","stem":"下列哪些属于基本状态？",
            "options":["终止","就绪","创建","阻塞"],"answer":["就绪","阻塞"],
            "quote":"进程的三个基本状态是就绪、运行和阻塞。","explanation":"原文列举了三种状态。"}]}
            """;

    @BeforeEach void seed(){
        db.update("INSERT INTO app_user(id,username,password_hash) VALUES (7,'alice','t'),(8,'bob','t')");
        db.update("INSERT INTO learning_document(id,user_id,original_name,course_code) VALUES(1,7,'OS.pdf','OS')");
        db.update("INSERT INTO document_chunk(id,document_id,page_number,chunk_number,content) VALUES(1,1,1,1,'进程的三个基本状态是就绪、运行和阻塞。')");
        db.update("INSERT INTO document_embedding VALUES(1,'demo')");
        when(embeddings.modelName()).thenReturn("demo");
        alice=TestTokens.bearer(encoder,600,7);
        bob=TestTokens.bearer(encoder,600,8);
    }

    @Test void numberingGradingRetryAndIsolation() throws Exception {
        when(model.complete(anyString(),anyString(),eq(6000))).thenAnswer(inv->{
            assertEquals(1,mapper.readTree((String)inv.getArgument(1)).at("/passages/0/number").asInt());
            return CANDIDATE;
        });
        when(model.complete(anyString(),anyString(),eq(4096))).thenAnswer(inv->{
            var row=mapper.readTree((String)inv.getArgument(1)).at("/0");
            assertEquals(1,row.path("number").asInt());
            assertFalse(row.has("answer"));
            return "{\"approved\":[{\"number\":1,\"answer\":[\"阻塞\",\"就绪\"]}]}";
        });
        var body=mvc.perform(post(PATH).header("Authorization",alice).contentType("application/json").content(REQUEST))
                .andExpect(status().isOk()).andExpect(jsonPath("$.info.total").value(1))
                .andExpect(jsonPath("$.items[0].answer").doesNotExist()).andExpect(jsonPath("$.items[0].quote").doesNotExist())
                .andReturn().getResponse().getContentAsByteArray();
        var paper=mapper.readTree(body);
        String id=paper.at("/info/id").asText(), q=paper.at("/items/0/id").asText();
        mvc.perform(get(PATH+"/"+id).header("Authorization",bob)).andExpect(status().isNotFound());
        mvc.perform(delete(PATH+"/"+id).header("Authorization",bob)).andExpect(status().isNotFound());
        grade(id,q,List.of(2),0);
        grade(id,q,List.of(4,2),0);
        db.update("DELETE FROM learning_document WHERE id=1");
        String retry=mapper.readTree(mvc.perform(post("/api/study/mistakes/"+q+"/retry").header("Authorization",alice))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray()).at("/info/id").asText();
        grade(retry,q,List.of(4,2),1);
        mvc.perform(get("/api/study/stats").header("Authorization",alice)).andExpect(status().isOk())
                .andExpect(jsonPath("$.scores.length()").value(2)).andExpect(jsonPath("$.mistakes[0].count").value(1));
        assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM study_attempt WHERE submitted_at IS NOT NULL",Integer.class));
    }
    private void grade(String id,String q,List<Integer> options,int correct) throws Exception {
        mvc.perform(post(PATH+"/"+id+"/submit").header("Authorization",alice).contentType("application/json")
                .content(mapper.writeValueAsBytes(Map.of("answers",Map.of(q,options)))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.info.correct").value(correct))
                .andExpect(jsonPath("$.items[0].answer[0]").value(2)).andExpect(jsonPath("$.items[0].answer[1]").value(4));
    }

    @Test void noUnsupportedOrMismatchedQuestions() throws Exception {
        when(model.complete(anyString(),anyString(),eq(6000))).thenReturn(
                CANDIDATE.replace("基本状态是","基本状态不是"),CANDIDATE.replace("[\"就绪\",\"阻塞\"]","[1,3]"),CANDIDATE);
        when(model.complete(anyString(),anyString(),eq(4096))).thenReturn("{\"approved\":[{\"number\":1,\"answer\":[\"终止\"]}]}");
        for(int i=0;i<3;i++) mvc.perform(post(PATH).header("Authorization",alice).contentType("application/json").content(REQUEST))
                .andExpect(status().isUnprocessableEntity());
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM study_attempt",Integer.class));
    }

    @Test void foldersArePrivateEvenWithGuessedIds() throws Exception {
        db.update("INSERT INTO study_folder(id,user_id,name) VALUES(1,7,'复习')");
        String path="/api/study/entries";
        String entry="{\"kind\":\"STAR\",\"title\":\"进程\",\"body\":\"就绪\",\"snapshot\":\"一页\",\"folderId\":1}";
        mvc.perform(post(path).header("Authorization",bob).contentType("application/json").content(entry)).andExpect(status().isNotFound());
        mvc.perform(post(path).header("Authorization",alice).contentType("application/json").content(entry)).andExpect(status().isNoContent());
        mvc.perform(delete("/api/study/folders/1").header("Authorization",alice)).andExpect(status().isNoContent());
        mvc.perform(get(path+"?kind=STAR&folderId=0").header("Authorization",alice)).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get(path+"?kind=STAR").header("Authorization",bob)).andExpect(jsonPath("$.length()").value(0));
    }

    @Test void adminSeesOnlySummaryAndRetryDoesNotChangeFirstScore() throws Exception {
        var a=accounts.register("manager","manager-demo",false);
        db.update("UPDATE app_user SET role_code='ADMIN' WHERE id=?",a.id());
        String admin="Bearer "+accounts.login("manager","manager-demo").token();
        db.update("""
                INSERT INTO study_attempt(id,user_id,course_code,title,retry,requested,questions,total,correct_count,submitted_at)
                VALUES ('one',7,'OS','private',FALSE,10,'[]',4,1,CURRENT_TIMESTAMP),
                       ('two',7,'OS','private',TRUE,1,'[]',1,1,CURRENT_TIMESTAMP),
                       ('pending',7,'OS','private',FALSE,3,'[]',3,NULL,NULL),
                       ('other',8,'OS','hidden',FALSE,2,'[]',2,2,CURRENT_TIMESTAMP)
                """);
        var response=mvc.perform(get("/api/admin/stats?userId=7").header("Authorization",admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.documents").value(1))
                .andExpect(jsonPath("$.scores.length()").value(2))
                .andExpect(jsonPath("$.trend").doesNotExist())
                .andExpect(jsonPath("$.mistakes").doesNotExist()).andReturn().getResponse().getContentAsString();
        assertFalse(response.contains("private") || response.contains("hidden") || response.contains("OS.pdf"));
        for(var s:mapper.readTree(response).get("scores")) {
            assertEquals(s.get("retry").asBoolean()?1:4,s.get("total").intValue());
            assertEquals(1,s.get("correct").intValue());
            assertEquals(1,s.get("sessions").intValue());
        }
        mvc.perform(get("/api/admin/stats").header("Authorization",admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.users").value(3))
                .andExpect(jsonPath("$.trend.length()").value(14))
                .andExpect(jsonPath("$.trend[13].items").value(7));
    }

    @Test void disablingThenEnablingDoesNotRestoreOldSession() throws Exception {
        var a=accounts.register("manager","manager-demo",false);
        db.update("UPDATE app_user SET role_code='ADMIN' WHERE id=?",a.id());
        String admin="Bearer "+accounts.login("manager","manager-demo").token();
        for(boolean enabled:List.of(false,true)) {
            mvc.perform(patch("/api/admin/users/7").header("Authorization",admin).contentType("application/json")
                    .content(mapper.writeValueAsBytes(Map.of("enabled",enabled)))).andExpect(status().isNoContent());
            mvc.perform(get("/api/auth/me").header("Authorization",alice)).andExpect(status().isUnauthorized());
        }
        mvc.perform(get("/api/auth/me").header("Authorization",bob)).andExpect(status().isOk());
    }

    @Test void roleChangesInvalidateTokensAndProtectAdmin() throws Exception {
        var a=accounts.register("manager","manager-demo",false);
        db.update("UPDATE app_user SET role_code='ADMIN' WHERE id=?",a.id());
        String admin="Bearer "+accounts.login("manager","manager-demo").token();
        String path="/api/admin/users/";
        mvc.perform(get("/api/admin/stats").header("Authorization",bob)).andExpect(status().isForbidden());
        mvc.perform(get("/api/documents").header("Authorization",admin)).andExpect(status().isForbidden());
        mvc.perform(patch(path+a.id()).header("Authorization",admin).contentType("application/json")
                .content("{\"enabled\":false}")).andExpect(status().isBadRequest());
        mvc.perform(patch(path+7).header("Authorization",admin).contentType("application/json")
                .content("{\"role\":\"ADMIN\"}")).andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/me").header("Authorization",alice)).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/admin/courses/OS").header("Authorization",admin)).andExpect(status().isConflict());
        mvc.perform(put("/api/admin/courses/OS").header("Authorization",admin).contentType("application/json")
                .content("{\"name\":\"操作系统\",\"enabled\":false}")).andExpect(status().isNoContent());
        mvc.perform(get("/api/courses")).andExpect(jsonPath("$.length()").value(3));
        mvc.perform(multipart("/api/documents/upload").file("file","%PDF-test".getBytes())
                .param("courseCode","OS").header("Authorization",bob)).andExpect(status().isBadRequest());
    }
    @Test void publicPaperBelongsToStudentNotUploader() throws Exception {
        db.update("UPDATE learning_document SET shared=TRUE,user_id=8 WHERE id=1");
        when(model.complete(anyString(),anyString(),eq(6000))).thenReturn(CANDIDATE);
        when(model.complete(anyString(),anyString(),eq(4096))).thenReturn(
            """
            {"approved":[{"number":1,"answer":["阻塞","就绪"]}]}
            """);
        mvc.perform(post(PATH).header("Authorization",alice).contentType("application/json").content(REQUEST))
            .andExpect(status().isOk()).andExpect(jsonPath("$.info.total").value(1));
        assertEquals(7,db.queryForObject("SELECT user_id FROM study_attempt",Integer.class));
        mvc.perform(get(PATH).header("Authorization",bob)).andExpect(jsonPath("$.length()").value(0));
    }
}
