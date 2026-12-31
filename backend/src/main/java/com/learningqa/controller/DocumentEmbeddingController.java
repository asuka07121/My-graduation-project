package com.learningqa.controller;

import com.learningqa.service.DocumentEmbeddingService;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

@RestController
@RequestMapping({"/api/documents","/api/admin/documents"})
public class DocumentEmbeddingController {
    private final DocumentEmbeddingService service;

    private final com.learningqa.service.LearningDocumentService docs;
    public DocumentEmbeddingController(DocumentEmbeddingService service, com.learningqa.service.LearningDocumentService docs) {
        this.docs=docs;
        this.service = service;
    }

    @PostMapping("/{id}/embeddings")
    public DocumentEmbeddingService.BuildResult build(@PathVariable("id") long documentId, Principal user) {
        return service.build(LearningDocumentController.owner(docs,user,documentId,true), documentId);
    }
}
