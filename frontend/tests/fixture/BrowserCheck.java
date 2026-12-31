import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.learningqa.LearningQaApplication;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.web.client.RestClient;

/** 仅用于本机浏览器回归。启动真实控制器、服务和持久层，在 HTTP 客户端边界模拟两个模型。 */
@Configuration(proxyBeanMethods = false)
public class BrowserCheck {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    // 固定测试样本的相似度顺序，让答案来自检索结果 [2]，便于发现按数组下标渲染引用的问题。
    private static double[] embed(String input) {
        if (input.length() < 100) return new double[]{1, 0};
        if (input.contains("循环等待")) return new double[]{0.717, 0.697};
        if (input.contains("并不意味着系统") && input.contains("缺页")) {
            return new double[]{0.718, 0.696};
        }
        return new double[]{0.432, 0.902};
    }

    private static String answer(String input) throws java.io.IOException {
        if (!input.startsWith("{")) {
            return "**联调示例**\n\n死锁是指多个进程因争用资源而相互等待，导致无法继续推进。";
        }
        JsonNode prompt = MAPPER.readTree(input);
        String question = prompt.path("question").asText();
        if (question.contains("死锁") || question.contains("资源")) {
            for (var passage : prompt.path("passages")) {
                if (passage.path("content").asText().contains("循环等待")) {
                    String tag = "[" + passage.path("number").asInt() + "]";
                    return "**死锁的四个必要条件**是互斥、请求并保持、不可剥夺和循环等待。" + tag
                            + "\n\n预防死锁可以从破坏其中任意一个条件入手。" + tag;
                }
            }
        }
        return "当前资料不足以回答这个问题。";
    }

    @Bean
    static BeanPostProcessor fakeModelClients() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String name) {
                if (!name.equals("deepSeekClient") && !name.equals("ollamaClient")) return bean;
                return RestClient.builder().baseUrl("http://127.0.0.1:1")
                        .requestFactory((uri, method) -> new MockClientHttpRequest(method, uri))
                        .requestInterceptor((request, body, ignored) -> {
                            JsonNode json = MAPPER.readTree(body);
                            Object response;
                            if (name.equals("ollamaClient")) {
                                var vector = embed(json.path("input").asText());
                                response = Map.of("model", "ui-fixture", "embeddings", List.of(vector));
                            } else {
                                var text = answer(json.at("/messages/1/content").asText());
                                var choice = Map.of("finish_reason", "stop", "message", Map.of("content", text));
                                response = Map.of("choices", List.of(choice));
                            }
                            var result = new MockClientHttpResponse(MAPPER.writeValueAsBytes(response), HttpStatus.OK);
                            result.getHeaders().setContentType(MediaType.APPLICATION_JSON);
                            return result;
                        }).build();
            }
        };
    }

    public static void main(String[] args) {
        new SpringApplication(LearningQaApplication.class, BrowserCheck.class).run(
                "--spring.config.name=check-fixture",
                "--server.address=127.0.0.1",
                "--server.port=18081",
                "--spring.datasource.url=jdbc:h2:mem:qa_ui_test;MODE=MySQL;DB_CLOSE_DELAY=-1",
                "--spring.datasource.username=sa",
                "--spring.datasource.password=",
                "--spring.sql.init.schema-locations=classpath:check-schema.sql,classpath:db/study.sql,classpath:db/dialogue.sql",
                "--spring.sql.init.mode=always",
                "--app.storage.directory=./storage",
                "--app.ollama.model=ui-fixture",
                "--app.ollama.base-url=http://127.0.0.1:1",
                "--app.deepseek.model=ui-fixture",
                "--app.deepseek.api-key=local-test-only",
                "--spring.servlet.multipart.max-file-size=20MB",
                "--spring.servlet.multipart.max-request-size=21MB");
    }
}
