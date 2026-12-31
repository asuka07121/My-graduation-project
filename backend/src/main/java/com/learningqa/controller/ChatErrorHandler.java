package com.learningqa.controller;

import com.learningqa.service.DeepSeekService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice(assignableTypes = {OperationsController.class, ChatController.class, RagController.class, PracticeController.class})
public class ChatErrorHandler {
    @ExceptionHandler(DeepSeekService.ChatException.class)
    public ResponseEntity<?> handleChatError(DeepSeekService.ChatException e) {
        return ResponseEntity.status(e.status()).body(Map.of("error", e.getMessage()));
    }
}
