package org.chenile.service.registry.model;

import org.springframework.core.annotation.AnnotationUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.lang.annotation.Annotation;
import java.lang.reflect.Array;
import java.util.Collection;
import java.util.Map;
import java.util.TreeMap;

/**
 * Turns the {@code @ChenileAnnotation} extensions of a local service or operation definition into the JSON that the
 * service registry publishes as {@code policies} (ADR 0001). Each extension is keyed by the annotation's simple name
 * and holds its attribute map. Attribute values get a fixed JSON form: strings, numbers and booleans as they are,
 * enums by name, classes by fully qualified name, nested annotations as objects of their attributes, and arrays or
 * collections as JSON arrays. Keys are sorted, so the same annotations always produce the same JSON and the registry
 * fingerprint stays stable.
 * <p>{@code ChenilePolymorph} is left out: the registry already publishes it as the operation's variants.</p>
 * <p>Policies are visible to every reader of the registry, so secrets must never be placed in the attributes of a
 * {@code @ChenileAnnotation}.</p>
 */
class PolicyAttributes {
    private static final String POLYMORPH = "ChenilePolymorph";
    private final ObjectMapper mapper = new ObjectMapper();

    /**
     * @param extensions the extensions of a ChenileServiceDefinition or OperationDefinition
     * @return the policies as a JSON object, or null when there are none to publish
     */
    JsonNode toJson(Map<String, Object> extensions) {
        if (extensions == null || extensions.isEmpty()) return null;
        ObjectNode policies = mapper.createObjectNode();
        for (Map.Entry<String, Object> entry : new TreeMap<>(extensions).entrySet()) {
            if (POLYMORPH.equals(entry.getKey())) continue;
            put(policies, entry.getKey(), entry.getValue());
        }
        return policies.isEmpty() ? null : policies;
    }

    private ObjectNode object(Map<?, ?> map) {
        ObjectNode node = mapper.createObjectNode();
        Map<String, Object> sorted = new TreeMap<>();
        map.forEach((key, value) -> sorted.put(String.valueOf(key), value));
        sorted.forEach((key, value) -> put(node, key, value));
        return node;
    }

    private void put(ObjectNode node, String key, Object value) {
        if (value == null) node.putNull(key);
        else if (value instanceof String s) node.put(key, s);
        else if (value instanceof Boolean b) node.put(key, b);
        else if (value instanceof Integer || value instanceof Short || value instanceof Byte)
            node.put(key, ((Number) value).intValue());
        else if (value instanceof Long l) node.put(key, l);
        else if (value instanceof Double || value instanceof Float) node.put(key, ((Number) value).doubleValue());
        else if (value instanceof Annotation a) node.set(key, object(AnnotationUtils.getAnnotationAttributes(a)));
        else if (value instanceof Map<?, ?> m) node.set(key, object(m));
        else if (value instanceof Collection<?> c) node.set(key, array(c.toArray()));
        else if (value.getClass().isArray()) node.set(key, array(value));
        else node.put(key, text(value));
    }

    private ArrayNode array(Object array) {
        ArrayNode node = mapper.createArrayNode();
        int length = Array.getLength(array);
        for (int i = 0; i < length; i++) {
            Object value = Array.get(array, i);
            if (value == null) node.addNull();
            else if (value instanceof String s) node.add(s);
            else if (value instanceof Boolean b) node.add(b);
            else if (value instanceof Integer || value instanceof Short || value instanceof Byte)
                node.add(((Number) value).intValue());
            else if (value instanceof Long l) node.add(l);
            else if (value instanceof Double || value instanceof Float) node.add(((Number) value).doubleValue());
            else if (value instanceof Annotation a) node.add(object(AnnotationUtils.getAnnotationAttributes(a)));
            else if (value instanceof Map<?, ?> m) node.add(object(m));
            else if (value instanceof Collection<?> c) node.add(array(c.toArray()));
            else if (value.getClass().isArray()) node.add(array(value));
            else node.add(text(value));
        }
        return node;
    }

    /** Enums by name, classes by fully qualified name, anything else by its string form. */
    private String text(Object value) {
        if (value instanceof Enum<?> e) return e.name();
        if (value instanceof Class<?> c) return c.getName();
        return String.valueOf(value);
    }
}
