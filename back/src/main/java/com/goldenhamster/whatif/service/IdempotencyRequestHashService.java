package com.goldenhamster.whatif.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.goldenhamster.whatif.entity.IdempotencyOperation;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class IdempotencyRequestHashService {

    private final ObjectMapper objectMapper;

    public String generate(IdempotencyOperation operation, Map<String, ?> payload) {
        Map<String, Object> source = new TreeMap<>();
        source.put("operation", operation.name());
        source.put("payload", normalize(payload));
        return sha256(writeJson(source));
    }

    private Object normalize(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof BigDecimal decimal) {
            return decimal.stripTrailingZeros().toPlainString();
        }
        if (value instanceof Enum<?> enumValue) {
            return enumValue.name();
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> normalized = new TreeMap<>();
            map.forEach((key, mapValue) -> normalized.put(String.valueOf(key), normalize(mapValue)));
            return normalized;
        }
        if (value instanceof List<?> list) {
            return list.stream()
                    .map(this::normalize)
                    .toList();
        }
        if (isSimpleValue(value)) {
            return value;
        }
        return normalizeJsonNode(objectMapper.valueToTree(value));
    }

    private boolean isSimpleValue(Object value) {
        return value instanceof String
                || value instanceof Boolean
                || value instanceof Number
                || value instanceof Character;
    }

    private Object normalizeJsonNode(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isObject()) {
            Map<String, Object> normalized = new TreeMap<>();
            node.properties().forEach(entry -> normalized.put(entry.getKey(), normalizeJsonNode(entry.getValue())));
            return normalized;
        }
        if (node.isArray()) {
            List<Object> normalized = new ArrayList<>();
            node.forEach(element -> normalized.add(normalizeJsonNode(element)));
            return normalized;
        }
        if (node.isNumber()) {
            return node.decimalValue().stripTrailingZeros().toPlainString();
        }
        if (node.isBoolean()) {
            return node.booleanValue();
        }
        if (node.isTextual()) {
            return node.textValue();
        }
        return node.asText();
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Failed to create idempotency request hash.", exception);
        }
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder(hashed.length * 2);
            for (byte oneByte : hashed) {
                builder.append("%02x".formatted(oneByte));
            }
            return builder.toString();
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 hash algorithm is not available.", exception);
        }
    }
}
