package com.learningqa;

import com.learningqa.controller.ChatController;
import com.learningqa.controller.ChatErrorHandler;
import com.learningqa.service.DeepSeekService;
import com.learningqa.service.HistoryService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.RestClient;

import static org.mockito.Mockito.mock;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ChatTest {
    private final RestClient.Builder builder = RestClient.builder().baseUrl("https://api.deepseek.com");
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

    private ResultActions ask(String key, String question) throws Exception {
        var service = new DeepSeekService(builder.build(), key, "deepseek-flash");
        var mvc = MockMvcBuilders.standaloneSetup(new ChatController(service, mock(HistoryService.class)))
                .setControllerAdvice(new ChatErrorHandler()).build();
        return mvc.perform(post("/api/chat").principal(() -> "7").contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\":\"" + question + "\"}"));
    }

    @Test
    void returnsOnlyAnswer() throws Exception {
        server.expect(requestTo("https://api.deepseek.com/chat/completions"))
                .andExpect(header("Authorization", "Bearer test"))
                .andExpect(jsonPath("$.messages[1].content").value("死锁？"))
                .andRespond(withSuccess("""
                        {"choices":[{"finish_reason":"stop","message":{"content":"循环等待"}}]}
                        """, MediaType.APPLICATION_JSON));
        ask("test", " 死锁？ ").andExpect(status().isOk())
                .andExpect(content().json("{\"answer\":\"循环等待\"}"));
        server.verify();
    }

    @Test
    void rejectsBlankQuestionAndMissingKeyLocally() throws Exception {
        ask("test", "  ").andExpect(status().isBadRequest());
        ask("", "死锁？").andExpect(status().isServiceUnavailable());
    }

    @Test
    void hidesProviderErrorBody() throws Exception {
        server.expect(anything()).andRespond(withStatus(HttpStatus.UNAUTHORIZED).body("private details"));
        ask("test", "死锁？").andExpect(status().isBadGateway())
                .andExpect(content().json("{\"error\":\"DeepSeek 鉴权失败，请检查后端 API Key\"}"));
    }

    @Test
    void rejectsIncompleteResponse() throws Exception {
        server.expect(anything()).andRespond(withSuccess("{\"choices\":[]}", MediaType.APPLICATION_JSON));
        ask("test", "死锁？").andExpect(status().isBadGateway());
    }
}
