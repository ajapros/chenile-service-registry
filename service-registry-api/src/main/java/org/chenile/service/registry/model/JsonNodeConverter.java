package org.chenile.service.registry.model;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Stores a JSON value (a JSON Schema, the variants of an operation) as text in the registry database, while it
 * travels as plain JSON in the registry's REST payloads.
 */
@Converter
public class JsonNodeConverter implements AttributeConverter<JsonNode, String> {
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public String convertToDatabaseColumn(JsonNode value) {
        return value == null || value.isNull() ? null : value.toString();
    }

    @Override
    public JsonNode convertToEntityAttribute(String text) {
        return text == null || text.isBlank() ? null : objectMapper.readTree(text);
    }
}
