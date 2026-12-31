package com.learningqa.controller;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.Map;

@RestControllerAdvice(assignableTypes = {OperationsController.class, ChatController.class, RagController.class, AdminController.class, NotebookController.class, PracticeController.class, StatisticsController.class})
public class StudyErrors {
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<?> explain(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode()).body(Map.of("error", e.getReason()==null?"请求失败":e.getReason()));
    }
    @ExceptionHandler(DuplicateKeyException.class)
    ResponseEntity<?> duplicate() {
        return ResponseEntity.status(409).body(Map.of("error","名称或代码已存在，请更换后重试"));
    }
}
