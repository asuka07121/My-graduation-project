package com.learningqa.controller;

import com.learningqa.service.DocumentEmbeddingService;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

@RestController
@RequestMapping("/api/documents")
public class DocumentEmbeddingController {
    private final DocumentEmbeddingService service;

    public DocumentEmbeddingController(DocumentEmbeddingService service) {
        this.service = service;
    }

    @PostMapping("/{id}/embeddings")
    public DocumentEmbeddingService.BuildResult build(@PathVariable("id") long documentId, Principal user) {
        return service.build(Long.parseLong(user.getName()), documentId);
    }
}
