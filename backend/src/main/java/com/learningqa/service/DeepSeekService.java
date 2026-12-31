package com.learningqa.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.*;

import java.util.List;
import java.util.Map;

@Service
public class DeepSeekService {
    private final RestClient client;
    private final String apiKey;
    private final String model;

    public DeepSeekService(@Qualifier("deepSeekClient") RestClient deepSeekClient,
                           @Value("${app.deepseek.api-key}") String apiKey,
                           @Value("${app.deepseek.model}") String model) {
        this.client = deepSeekClient;
        this.apiKey = apiKey.strip();
        this.model = model;
    }

    public String ask(String question) {
        return complete("你是计算机考研 408 助教。用中文先给出结论，再简要解释。不确定时明确说明。", question);
    }

    String complete(String systemPrompt, String userMessage) {
        return complete(systemPrompt,userMessage,1024);
    }

    public String complete(String systemPrompt,String userMessage,int maxTokens) {
        if (apiKey.isEmpty()) {
            throw new ChatException(HttpStatus.SERVICE_UNAVAILABLE, "请在后端配置 DEEPSEEK_API_KEY 并重启");
        }
        var body = Map.of(
                "model", model,
                "messages", List.of(
                        new Message("system", systemPrompt),
                        new Message("user", userMessage)),
                "stream", false,
                "thinking", Map.of("type", "disabled"),
                "max_tokens", maxTokens);

        JsonNode response;
        try {
            response = client.post().uri("/chat/completions")
                    .headers(headers -> headers.setBearerAuth(apiKey))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientResponseException e) {
            String message = switch (e.getStatusCode().value()) {
                case 401 -> "DeepSeek 鉴权失败，请检查后端 API Key";
                case 402 -> "DeepSeek 账户余额不足";
                case 429 -> "DeepSeek 请求过于频繁，请稍后重试";
                default -> "DeepSeek 调用失败，状态码 " + e.getStatusCode().value();
            };
            throw new ChatException(HttpStatus.BAD_GATEWAY, message);
        } catch (ResourceAccessException e) {
            throw new ChatException(HttpStatus.SERVICE_UNAVAILABLE, "连接 DeepSeek 失败或超时");
        } catch (RestClientException e) {
            throw new ChatException(HttpStatus.BAD_GATEWAY, "无法解析 DeepSeek 响应");
        }

        JsonNode choice = response == null ? null : response.at("/choices/0");
        if (choice == null || !"stop".equals(choice.path("finish_reason").asText())) {
            throw new ChatException(HttpStatus.BAD_GATEWAY, "模型未返回完整回答，请缩小问题范围后重试");
        }
        String answer = choice.at("/message/content").textValue();
        if (answer == null || answer.isBlank()) {
            throw new ChatException(HttpStatus.BAD_GATEWAY, "模型返回了空回答");
        }
        return answer.strip();
    }

    private record Message(String role, String content) {
    }

    public static class ChatException extends RuntimeException {
        private final HttpStatus status;

        ChatException(HttpStatus status, String message) {
            super(message);
            this.status = status;
        }

        public HttpStatus status() {
            return status;
        }
    }
}
