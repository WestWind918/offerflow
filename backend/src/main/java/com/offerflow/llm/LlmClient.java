package com.offerflow.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.offerflow.common.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * OpenAI 兼容 Chat Completions 客户端（DeepSeek/通义/Kimi 均可用）。
 * 只依赖一个 HTTP 接口，不引 SDK——少一层依赖，也方便面试讲清楚协议。
 */
@Component
public class LlmClient {

    private final RestClient restClient;
    private final String baseUrl;
    private final String apiKey;
    private final String model;

    public LlmClient(@Value("${app.llm.base-url}") String baseUrl,
                     @Value("${app.llm.api-key}") String apiKey,
                     @Value("${app.llm.model}") String model) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.apiKey = apiKey;
        this.model = model;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(120));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    public boolean configured() {
        return apiKey != null && !apiKey.isBlank();
    }

    public String model() {
        return model;
    }

    /** 单轮 system+user 对话，返回 assistant 文本 */
    public String chat(String systemPrompt, String userPrompt) {
        if (!configured()) {
            throw new BusinessException(503, "LLM 未配置：请在项目根 .env 填入 LLM_API_KEY 后重启后端");
        }
        // 兼容两种 base-url 写法：带 /v1 或不带
        String path = this.baseUrl.endsWith("/v1") ? "/chat/completions" : "/v1/chat/completions";
        Map<String, Object> body = Map.of(
                "model", model,
                "temperature", 0.2,
                "messages", List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        Map.of("role", "user", "content", userPrompt)));
        JsonNode resp;
        try {
            resp = restClient.post()
                    .uri(this.baseUrl + path)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (Exception e) {
            throw new BusinessException(502, "LLM 调用失败：" + e.getMessage());
        }
        String content = resp == null ? null
                : resp.path("choices").path(0).path("message").path("content").asText(null);
        if (content == null || content.isBlank()) {
            throw new BusinessException(502, "LLM 返回格式异常");
        }
        return content;
    }
}
