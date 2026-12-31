package com.learningqa;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.learningqa.controller.ChatErrorHandler;
import com.learningqa.controller.RagController;
import com.learningqa.service.DeepSeekService;
import com.learningqa.service.HistoryService;
import com.learningqa.service.DocumentSearchService;
import com.learningqa.service.DocumentSearchService.Hit;
import com.learningqa.service.RagService;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class RagTest {
    private ResultActions ask(String answer) throws Exception {
        var builder = RestClient.builder().baseUrl("https://api.deepseek.com");
        var server = MockRestServiceServer.bindTo(builder).build();
        var search = mock(DocumentSearchService.class);
        when(search.search(7L, 1L, "死锁的条件？", 2)).thenReturn(List.of(
                new Hit(1, 12, 1, 3, "测试问题：死锁的条件？", 0.72),
                new Hit(1, 11, 1, 2, "互斥、请求并保持、不可剥夺和循环等待", 0.71)));
        var model = new DeepSeekService(builder.build(), "test", "deepseek-flash");
        var service = new RagService(search, model, new ObjectMapper());
        var mvc = MockMvcBuilders.standaloneSetup(new RagController(service, mock(HistoryService.class)))
                .setControllerAdvice(new ChatErrorHandler()).build();
        server.expect(requestTo("https://api.deepseek.com/chat/completions"))
                .andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers
                        .jsonPath("$.messages[1].content").value(containsString("循环等待")))
                .andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers
                        .jsonPath("$.messages[1].content").value(not(containsString("chunkId"))))
                .andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers
                        .jsonPath("$.messages[1].content").value(not(containsString("测试问题"))))
                .andRespond(withSuccess("""
                        {"choices":[{"finish_reason":"stop","message":{"content":"%s"}}]}
                        """.formatted(answer), MediaType.APPLICATION_JSON));
        var result = mvc.perform(post("/api/documents/1/ask").principal(() -> "7").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"question":"死锁的条件？","topK":2}
                        """));
        server.verify();
        return result;
    }

    @Test
    void secondReferenceReturnsOriginalEvidenceOnce() throws Exception {
        ask("互斥[2]，循环等待[2]。").andExpect(status().isOk())
                .andExpect(jsonPath("$.citations.length()").value(1))
                .andExpect(jsonPath("$.citations[0].number").value(2))
                .andExpect(jsonPath("$.citations[0].chunkId").value(11))
                .andExpect(jsonPath("$.citations[0].pageNumber").value(1))
                .andExpect(jsonPath("$.citations[0].content").value(containsString("循环等待")));
    }

    @Test
    void rejectsMissingAndUnknownReferences() throws Exception {
        ask("回答[1]").andExpect(status().isBadGateway());
        ask("回答[3]").andExpect(status().isBadGateway());
        ask("回答").andExpect(status().isBadGateway());
    }

    @Test
    void allowsInsufficientEvidence() throws Exception {
        ask("当前资料不足以回答这个问题。").andExpect(status().isOk())
                .andExpect(jsonPath("$.citations").isEmpty());
    }
}
