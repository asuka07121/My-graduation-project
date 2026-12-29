package com.learningqa.controller;

import com.learningqa.service.HistoryService;
import com.learningqa.service.RagService;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

@RestController
@RequestMapping("/api/documents")
public class RagController {
    private final RagService service;
    private final HistoryService history;

    public RagController(RagService service, HistoryService history) {
        this.service = service;
        this.history = history;
    }

    public record AskRequest(String question, Integer topK) {}

    @PostMapping("/{id}/ask")
    public RagService.Answer ask(@PathVariable("id") long documentId, @RequestBody AskRequest request,
                                 Principal user) {
        int topK = request.topK() == null ? 3 : request.topK();
        long userId = Long.parseLong(user.getName());
        var result = service.ask(userId, documentId, request.question(), topK);
        history.saveRag(userId, documentId, request.question().strip(), result);
        return result;
    }
}
