package com.learningqa.service;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Service
public class EmbeddingService {
    private final RestClient client;
    private final String model;

    public EmbeddingService(
            @Qualifier("ollamaClient") RestClient client,
            @Value("${app.ollama.model}") String model) {

        this.client = client;
        this.model = model;
    }
    public String modelName() {
        return model;
    }

    private record EmbeddingResponse(
            String model,
            double[][] embeddings
    ) {}
    public double[] embed(String text) {

        var body = Map.of(
                "model", model,
                "input", text,
                "truncate", false
        );

        EmbeddingResponse response = client.post()
                .uri("/api/embed")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(EmbeddingResponse.class);

        if (response == null
                || response.embeddings() == null
                || response.embeddings().length != 1
                || response.embeddings()[0] == null
                || response.embeddings()[0].length == 0) {

            throw new IllegalStateException("模型未返回向量");
        }

        double[] vector = response.embeddings()[0];
        boolean nonZero = false;
        for (double value : vector) {
            if (!Double.isFinite(value)) {
                throw new IllegalStateException("向量含有无效数值");
            }
            nonZero |= value != 0;
        }
        if (!nonZero) {
            throw new IllegalStateException("模型返回零向量");
        }
        return vector;
    }
}
