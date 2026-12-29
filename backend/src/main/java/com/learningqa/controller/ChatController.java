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
        String answer = deepSeek.ask(normalized);
        history.saveChat(userId, normalized, answer);
        return ResponseEntity.ok(new ChatResponse(answer));
    }

    public record ChatRequest(String question) {}
    public record ChatResponse(String answer) {}
}
