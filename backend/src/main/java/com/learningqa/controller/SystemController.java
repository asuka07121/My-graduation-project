package com.learningqa.controller;

import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class SystemController {
    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "UP");
    }

    @GetMapping("/courses")
    public List<Course> courses() {
        return List.of(
                new Course("DS", "数据结构"),
                new Course("CO", "计算机组成原理"),
                new Course("OS", "操作系统"),
                new Course("CN", "计算机网络")
        );
    }

    public record Course(String code, String name) {}
}
