package com.travel.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * LangChain4j / LLM 基础配置。
 */
@Data
@ConfigurationProperties(prefix = "travel.ai")
public class LangChain4jProperties {

    /**
     * 是否启用 AI 推荐。关闭时全部回退到规则逻辑。
     */
    private boolean enabled = false;

    /**
     * OpenAI 或兼容网关的 API Key。
     */
    private String apiKey;

    /**
     * 可选基础 URL，用于代理或兼容 API。
     */
    private String baseUrl;

    /**
     * 默认模型名。
     */
    private String modelName = "gpt-4o-mini";

    /**
     * 低温度以保证结构化输出更稳定。
     */
    private Double temperature = 0.2;

    private ProxyProperties proxy = new ProxyProperties();

    @Data
    public static class ProxyProperties {

        private boolean enabled = false;

        private String host;

        private Integer port;

        private String nonProxyHosts;

        private String username;

        private String password;
    }
}
