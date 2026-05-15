package com.travel.provider.real;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel.model.Destination;
import com.travel.model.UserPreferences;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

@Component
public class ProviderHttpClient {

    private static final String JSON_CONTENT_TYPE = "application/json";

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public ProviderHttpClient(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newHttpClient();
    }

    public JsonNode call(RealProviderProperties.Endpoint endpoint, ProviderRequest request) {
        if (endpoint.getUrl() == null || endpoint.getUrl().isBlank()) {
            throw new IllegalStateException("Real provider url is not configured");
        }

        try {
            HttpRequest httpRequest = buildRequest(endpoint, request);
            HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("Real provider HTTP %d: %s".formatted(response.statusCode(), response.body()));
            }
            if (response.body() == null || response.body().isBlank()) {
                throw new IllegalStateException("Real provider returned empty response");
            }
            return objectMapper.readTree(response.body());
        } catch (IOException e) {
            throw new IllegalStateException("Real provider response is not valid JSON: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Real provider request interrupted", e);
        }
    }

    public JsonNode extractArray(JsonNode root, String configuredPath, String defaultField) {
        JsonNode configured = readPath(root, configuredPath);
        if (configured != null && configured.isArray()) {
            return configured;
        }
        if (root.isArray()) {
            return root;
        }
        JsonNode direct = root.get(defaultField);
        if (direct != null && direct.isArray()) {
            return direct;
        }
        JsonNode data = root.get("data");
        if (data != null) {
            if (data.isArray()) {
                return data;
            }
            JsonNode nested = data.get(defaultField);
            if (nested != null && nested.isArray()) {
                return nested;
            }
        }
        JsonNode result = root.get("result");
        if (result != null) {
            if (result.isArray()) {
                return result;
            }
            JsonNode nested = result.get(defaultField);
            if (nested != null && nested.isArray()) {
                return nested;
            }
        }
        throw new IllegalStateException("Real provider response does not contain array field: " + defaultField);
    }

    public String text(JsonNode node, String... fields) {
        for (String field : fields) {
            JsonNode value = node.get(field);
            if (value != null && !value.isNull()) {
                return value.asText();
            }
        }
        return null;
    }

    public int integer(JsonNode node, int defaultValue, String... fields) {
        for (String field : fields) {
            JsonNode value = node.get(field);
            if (value != null && !value.isNull()) {
                if (value.isNumber()) {
                    return value.asInt();
                }
                try {
                    return Integer.parseInt(value.asText());
                } catch (NumberFormatException ignored) {
                    return defaultValue;
                }
            }
        }
        return defaultValue;
    }

    public BigDecimal decimal(JsonNode node, BigDecimal defaultValue, String... fields) {
        for (String field : fields) {
            JsonNode value = node.get(field);
            if (value != null && !value.isNull()) {
                if (value.isNumber()) {
                    return value.decimalValue();
                }
                try {
                    return new BigDecimal(value.asText());
                } catch (NumberFormatException ignored) {
                    return defaultValue;
                }
            }
        }
        return defaultValue;
    }

    public List<String> stringList(JsonNode node, String... fields) {
        for (String field : fields) {
            JsonNode value = node.get(field);
            if (value == null || value.isNull()) {
                continue;
            }
            if (value.isArray()) {
                List<String> values = new ArrayList<>();
                Iterator<JsonNode> elements = value.elements();
                while (elements.hasNext()) {
                    values.add(elements.next().asText());
                }
                return values;
            }
            String raw = value.asText();
            if (raw == null || raw.isBlank()) {
                return List.of();
            }
            return List.of(raw.split("\\s*,\\s*"));
        }
        return List.of();
    }

    public ProviderRequest request(UserPreferences preferences, Destination destination, int budgetPressureLevel) {
        return new ProviderRequest(
                preferences.getDepartureCity(),
                destination.getCity(),
                destination.getCountry(),
                preferences.getStartDate() != null ? preferences.getStartDate().toString() : null,
                preferences.getEndDate() != null ? preferences.getEndDate().toString() : null,
                preferences.getTravelers(),
                preferences.getBudget(),
                preferences.getStyle() != null ? preferences.getStyle().name() : null,
                preferences.getInterests(),
                budgetPressureLevel
        );
    }

    private HttpRequest buildRequest(RealProviderProperties.Endpoint endpoint, ProviderRequest request) throws IOException {
        String method = endpoint.getMethod() == null ? "POST" : endpoint.getMethod().trim().toUpperCase();
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .timeout(Duration.ofSeconds(Math.max(1, endpoint.getTimeoutSeconds())));

        addHeaders(builder, endpoint);

        if ("GET".equals(method)) {
            builder.uri(buildGetUri(endpoint.getUrl(), request)).GET();
            return builder.build();
        }

        builder.uri(URI.create(endpoint.getUrl()))
                .header("Content-Type", JSON_CONTENT_TYPE)
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(request), StandardCharsets.UTF_8));
        return builder.build();
    }

    private void addHeaders(HttpRequest.Builder builder, RealProviderProperties.Endpoint endpoint) {
        for (Map.Entry<String, String> entry : endpoint.getHeaders().entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                builder.header(entry.getKey(), entry.getValue());
            }
        }
        if (endpoint.getApiKey() != null && !endpoint.getApiKey().isBlank()) {
            String prefix = endpoint.getApiKeyPrefix() == null ? "" : endpoint.getApiKeyPrefix();
            builder.header(endpoint.getApiKeyHeader(), prefix + endpoint.getApiKey());
        }
        builder.header("Accept", JSON_CONTENT_TYPE);
    }

    private URI buildGetUri(String url, ProviderRequest request) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(url)
                .queryParam("departureCity", encode(request.departureCity()))
                .queryParam("destinationCity", encode(request.destinationCity()))
                .queryParam("destinationCountry", encode(request.destinationCountry()))
                .queryParam("startDate", encode(request.startDate()))
                .queryParam("endDate", encode(request.endDate()))
                .queryParam("travelers", request.travelers())
                .queryParam("budget", request.budget())
                .queryParam("style", encode(request.style()))
                .queryParam("budgetPressureLevel", request.budgetPressureLevel());
        return builder.build(true).toUri();
    }

    private String encode(String value) {
        if (value == null) {
            return "";
        }
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private JsonNode readPath(JsonNode root, String path) {
        if (path == null || path.isBlank()) {
            return null;
        }
        JsonNode current = root;
        for (String segment : path.split("\\.")) {
            if (current == null || segment.isBlank()) {
                return null;
            }
            current = current.get(segment);
        }
        return current;
    }

    public record ProviderRequest(
            String departureCity,
            String destinationCity,
            String destinationCountry,
            String startDate,
            String endDate,
            int travelers,
            BigDecimal budget,
            String style,
            List<String> interests,
            int budgetPressureLevel
    ) {
    }
}
