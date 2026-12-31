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

    public record AskRequest(String question, Integer topK, Long previousId) {}
    public record Reply(String answer,java.util.List<RagService.Citation> citations,long id,String resolvedQuestion,
                        boolean insufficient,boolean reported,HistoryService.Solution solution) {}

    @PostMapping("/{id}/ask")
    public Reply ask(@PathVariable("id") long documentId, @RequestBody AskRequest request,
                                 Principal user) {
        int topK = request.topK() == null ? 3 : request.topK();
        long userId = Long.parseLong(user.getName());
        if(request.question()==null || request.question().isBlank() || request.question().length()>2000)
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,"请输入 1 至 2000 字的问题");
        String question=request.question().strip();
        Long previous=request.previousId();
        String query=previous==null?question:history.rewrite(history.context(userId,previous,documentId,question));
        var result=service.ask(userId,documentId,query,topK);
        var topic=history.publicTopic(userId,documentId,query);
        long id=history.save(userId,documentId,previous,question,query,result.answer(),result.citations(),topic);
        return new Reply(result.answer(),result.citations(),id,query,result.citations().isEmpty(),topic!=null,topic!=null && result.citations().isEmpty()?history.solution(userId,id):null);
    }
}
