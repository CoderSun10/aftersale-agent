package com.example.aftersale.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@Component
public class OpenAiClient {
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final String baseUrl;
    private final String apiKey;
    private final String chatModel;
    private final String embeddingModel;
    private final int timeoutSeconds;

    public OpenAiClient(ObjectMapper objectMapper,
                        @Value("${app.openai.base-url}") String baseUrl,
                        @Value("${app.openai.api-key}") String apiKey,
                        @Value("${app.openai.chat-model}") String chatModel,
                        @Value("${app.openai.embedding-model}") String embeddingModel,
                        @Value("${app.openai.timeout-seconds}") int timeoutSeconds) {
        this.objectMapper = objectMapper;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.apiKey = apiKey;
        this.chatModel = chatModel;
        this.embeddingModel = embeddingModel;
        this.timeoutSeconds = timeoutSeconds;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(timeoutSeconds))
                .build();
    }

    public List<Double> embed(String input) {
        return embedBatch(List.of(input)).get(0);
    }

    public List<List<Double>> embedBatch(List<String> inputs) {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("model", embeddingModel);
        if (inputs.size() == 1) {
            body.put("input", inputs.get(0));
        } else {
            body.set("input", objectMapper.valueToTree(inputs));
        }
        JsonNode response = post("/embeddings", body);
        JsonNode data = response.path("data");
        if (!data.isArray() || data.size() != inputs.size()) {
            throw new OpenAiException("向量接口返回数量不正确", false);
        }
        List<List<Double>> result = new ArrayList<>();
        for (int i = 0; i < inputs.size(); i++) {
            result.add(null);
        }
        for (int i = 0; i < data.size(); i++) {
            JsonNode item = data.path(i);
            int index = item.path("index").asInt(i);
            JsonNode embedding = item.path("embedding");
            if (index < 0 || index >= inputs.size() || !embedding.isArray() || embedding.isEmpty()) {
                throw new OpenAiException("向量接口返回为空", false);
            }
            List<Double> values = new ArrayList<>();
            embedding.forEach(node -> values.add(node.asDouble()));
            result.set(index, values);
        }
        if (result.stream().anyMatch(java.util.Objects::isNull)) {
            throw new OpenAiException("向量接口返回数量不正确", false);
        }
        return result;
    }

    public JsonNode chatCompletion(ObjectNode body) {
        body.put("model", chatModel);
        return post("/chat/completions", body);
    }

    public ObjectMapper objectMapper() {
        return objectMapper;
    }

    private JsonNode post(String path, ObjectNode body) {
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + path))
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)));
            if (apiKey != null && !apiKey.isBlank()) {
                builder.header("Authorization", "Bearer " + apiKey);
            }
            HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new OpenAiException("模型服务返回状态 " + response.statusCode(), false);
            }
            return objectMapper.readTree(response.body());
        } catch (HttpTimeoutException ex) {
            throw new OpenAiException("模型服务超时", ex, true);
        } catch (IOException ex) {
            throw new OpenAiException("模型服务连接失败", ex, false);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new OpenAiException("模型服务调用被中断", ex, false);
        }
    }
}
