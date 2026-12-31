package com.learningqa;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:api;MODE=MySQL",
        "spring.datasource.username=sa","spring.datasource.password=",
        "spring.sql.init.encoding=UTF-8","spring.sql.init.schema-locations=classpath:api-schema.sql,classpath:db/study.sql"})
@AutoConfigureMockMvc
class ApiIntegrationTest {
    @Autowired
    private MockMvc mvc;
    @Autowired private JwtEncoder encoder;

    @Test
    void expiredTokenIsRejected() throws Exception {
        mvc.perform(get("/api/documents").header("Authorization", TestTokens.bearer(encoder, -1)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void healthIsAvailableWithoutDatabaseOrModelCredentials() throws Exception {
        mvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void coursesExposeFourStableCodesAndChineseNames() throws Exception {
        mvc.perform(get("/api/courses"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        [{"code":"DS","name":"数据结构"},
                         {"code":"CO","name":"计算机组成原理"},
                         {"code":"OS","name":"操作系统"},
                         {"code":"CN","name":"计算机网络"}]
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void unknownRouteReturnsNotFound() throws Exception {
        mvc.perform(get("/api/does-not-exist").header("Authorization", TestTokens.bearer(encoder, 60)))
                .andExpect(status().isNotFound());
    }
}
