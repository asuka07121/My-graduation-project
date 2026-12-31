package com.learningqa.controller;

import com.learningqa.service.HistoryService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/history")
public class HistoryController {
    private final HistoryService history;

    public HistoryController(HistoryService history) {
        this.history = history;
    }

    @GetMapping
    public List<HistoryService.Summary> list(Principal user,
                                             @RequestParam(required = false) Long beforeId,
                                             @RequestParam(defaultValue = "20") int limit,
                                             @RequestParam(required = false) String mode, @RequestParam(defaultValue="false") boolean grouped) {
        return history.list(Long.parseLong(user.getName()), beforeId, limit, mode,grouped);
    }

    @GetMapping("/{id}")
    public HistoryService.Detail detail(Principal user, @PathVariable long id) {
        return history.detail(Long.parseLong(user.getName()), id);
    }

    @GetMapping("/{id}/turns")
    public List<HistoryService.Detail> turns(Principal user,@PathVariable long id) {
        return history.turns(Long.parseLong(user.getName()),id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(Principal user, @PathVariable long id,@RequestParam(defaultValue="false") boolean all) {
        history.delete(Long.parseLong(user.getName()), id,all);
    }
}
