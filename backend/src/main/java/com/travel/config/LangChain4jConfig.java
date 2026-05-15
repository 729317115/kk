package com.travel.config;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.net.Authenticator;
import java.net.PasswordAuthentication;

/**
 * LangChain4j Bean 配置。
 */
@Configuration
@EnableConfigurationProperties(LangChain4jProperties.class)
public class LangChain4jConfig {

    @Bean
    @ConditionalOnExpression(
            "'${travel.ai.enabled:false}' == 'true' and '${travel.ai.api-key:}' != ''"
    )
    public ChatModel chatModel(LangChain4jProperties properties) {
        applyProxy(properties.getProxy());

        OpenAiChatModel.OpenAiChatModelBuilder builder = OpenAiChatModel.builder()
                .apiKey(properties.getApiKey())
                .modelName(properties.getModelName())
                .temperature(properties.getTemperature());

        if (properties.getBaseUrl() != null && !properties.getBaseUrl().isBlank()) {
            builder.baseUrl(properties.getBaseUrl());
        }

        return builder.build();
    }

    private void applyProxy(LangChain4jProperties.ProxyProperties proxy) {
        if (proxy == null || !proxy.isEnabled() || isBlank(proxy.getHost()) || proxy.getPort() == null) {
            return;
        }

        String port = String.valueOf(proxy.getPort());
        System.setProperty("http.proxyHost", proxy.getHost());
        System.setProperty("http.proxyPort", port);
        System.setProperty("https.proxyHost", proxy.getHost());
        System.setProperty("https.proxyPort", port);

        if (!isBlank(proxy.getNonProxyHosts())) {
            System.setProperty("http.nonProxyHosts", proxy.getNonProxyHosts());
            System.setProperty("https.nonProxyHosts", proxy.getNonProxyHosts());
        }

        if (!isBlank(proxy.getUsername()) && proxy.getPassword() != null) {
            Authenticator.setDefault(new Authenticator() {
                @Override
                protected PasswordAuthentication getPasswordAuthentication() {
                    return new PasswordAuthentication(proxy.getUsername(), proxy.getPassword().toCharArray());
                }
            });
            System.setProperty("jdk.http.auth.tunneling.disabledSchemes", "");
            System.setProperty("jdk.http.auth.proxying.disabledSchemes", "");
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
