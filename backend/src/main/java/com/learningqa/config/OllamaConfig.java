package com.learningqa.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class OllamaConfig {
    @Bean
    public RestClient ollamaClient(RestClient.Builder builder,
                                   @Value("${app.ollama.base-url}") String baseUrl){
        SimpleClientHttpRequestFactory factory =
            new SimpleClientHttpRequestFactory();

        factory.setConnectTimeout(10000);
        factory.setReadTimeout(120000);

        return builder
                .requestFactory(factory)
                .baseUrl(baseUrl)
                .build();

    }
}
