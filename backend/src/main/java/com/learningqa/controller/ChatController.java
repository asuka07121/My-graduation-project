package com.learningqa.controller;

import com.learningqa.service.DeepSeekService;
import com.learningqa.service.HistoryService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.Map;

@RestController
@RequestMapping("/api/chat")
public class ChatController {
    private final DeepSeekService deepSeek;
    private final HistoryService history;

    public ChatController(DeepSeekService deepSeek, HistoryService history) {
        this.deepSeek = deepSeek;
        this.history = history;
    }

    @PostMapping
    public ResponseEntity<?> chat(@RequestBody ChatRequest request, Principal user) {
        String question = request.question();
        if (question == null || question.isBlank() || question.length() > 2000) {
            return ResponseEntity.badRequest().body(Map.of("error", "请输入 1 到 2000 个字符的问题"));
        }
        long userId = Long.parseLong(user.getName());
        String normalized = question.strip();
        Long previous=request.previousId();
        String answer = previous==null ? deepSeek.ask(normalized) : deepSeek.complete(
                "你是计算机考研助教。请结合 previous 历史回答 current 的问题，优先理解当前意图，历史内容仅供参考。",
                history.context(userId,previous,null,normalized).prompt(),2048);
        long id=history.save(userId,null,previous,normalized,null,answer,java.util.List.of(),null);
        return ResponseEntity.ok(new ChatResponse(answer,id));
    }

    public record ChatRequest(String question,Long previousId) {}
    public record ChatResponse(String answer,long id) {}
}
