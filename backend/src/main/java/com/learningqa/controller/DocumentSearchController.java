package com.learningqa.controller;

import com.learningqa.service.DocumentSearchService;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/documents")
public class DocumentSearchController {
    private final DocumentSearchService service;

    public DocumentSearchController(DocumentSearchService service) {
        this.service = service;
    }

    public record SearchRequest(String question, Integer topK) {}

    @PostMapping("/{id}/search")
    public List<DocumentSearchService.Hit> search(@PathVariable("id") long documentId,
                                                   @RequestBody SearchRequest request, Principal user) {
        int topK = request.topK() == null ? 3 : request.topK();
        return service.search(Long.parseLong(user.getName()), documentId, request.question(), topK);
    }
}
