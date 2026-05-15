package com.travel.provider.real;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

@Data
@Component
@ConfigurationProperties(prefix = "travel.provider.real")
public class RealProviderProperties {

    private Endpoint flight = new Endpoint();
    private Endpoint hotel = new Endpoint();
    private Endpoint activity = new Endpoint();

    @Data
    public static class Endpoint {
        private String url;
        private String method = "POST";
        private Map<String, String> headers = new LinkedHashMap<>();
        private String apiKey;
        private String apiKeyHeader = "Authorization";
        private String apiKeyPrefix = "Bearer ";
        private String resultsPath;
        private int timeoutSeconds = 20;
    }
}
