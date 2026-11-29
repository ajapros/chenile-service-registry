package org.chenile.service.registry.service.impl;

import org.chenile.core.model.HttpBindingType;
import org.chenile.service.registry.model.ChenileRemoteOperationDefinition;
import org.chenile.service.registry.model.ChenileRemoteParamDefinition;
import org.chenile.service.registry.model.ChenileRemoteServiceDefinition;
import org.chenile.service.registry.service.ServiceRegistryService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Builds an OpenAPI 3.1 document from the contracts that deployables publish to the registry, so one document can
 * describe a whole Chenile system across mini monoliths, even for deployables that are down.
 * <p>Each operation is described with its contract name, description, parameters, request and response schemas,
 * and its deployable's base URL as the server. Polymorphic operations are described as chenile-http's
 * <code>ChenileOpenApiCustomizer</code> does: one path per variant selected by path variables, a <code>oneOf</code>
 * body for the others, and <code>x-chenile-authorities</code>. In the aggregated document, a service's shared
 * schemas are named <code>&lt;serviceId&gt;_&lt;name&gt;</code> so that services cannot clash.</p>
 */
public class ServiceRegistryOpenApi {
    private static final String COMPONENTS_REF = "#/components/schemas/";
    private static final Pattern PATH_VARIABLE = Pattern.compile("\\{([^}/]+)}");

    private final ServiceRegistryService serviceRegistryService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public ServiceRegistryOpenApi(ServiceRegistryService serviceRegistryService) {
        this.serviceRegistryService = serviceRegistryService;
    }

    /** The OpenAPI document of every service in the registry (latest version of each). */
    public ObjectNode document() {
        Map<String, ChenileRemoteServiceDefinition> latest = new LinkedHashMap<>();
        for (ChenileRemoteServiceDefinition service : serviceRegistryService.list()) {
            latest.put(service.serviceId, serviceRegistryService.retrieveById(service.serviceId));
        }
        ObjectNode document = emptyDocument("Chenile services");
        latest.values().forEach(service -> addService(document, service, true));
        return document;
    }

    /** The OpenAPI document of one service (its latest version). */
    public ObjectNode document(String serviceId) {
        ChenileRemoteServiceDefinition service = serviceRegistryService.retrieveById(serviceId);
        ObjectNode document = emptyDocument(serviceId);
        addService(document, service, false);
        return document;
    }

    private ObjectNode emptyDocument(String title) {
        ObjectNode document = objectMapper.createObjectNode();
        document.put("openapi", "3.1.0");
        document.putObject("info").put("title", title).put("version", "1");
        document.putObject("paths");
        document.putObject("components").putObject("schemas");
        return document;
    }

    private void addService(ObjectNode document, ChenileRemoteServiceDefinition service, boolean qualify) {
        String prefix = qualify ? service.serviceId + "_" : "";
        ObjectNode schemas = (ObjectNode) document.path("components").path("schemas");
        if (service.schemas instanceof ObjectNode serviceSchemas) {
            serviceSchemas.properties().forEach(entry ->
                    schemas.set(prefix + entry.getKey(), qualified(entry.getValue(), prefix)));
        }
        if (service.operations == null) return;
        ObjectNode paths = (ObjectNode) document.path("paths");
        for (ChenileRemoteOperationDefinition operation : service.operations) {
            if (operation.url == null || operation.httpMethod == null) continue;
            addOperation(paths, service, operation, prefix);
        }
    }

    private void addOperation(ObjectNode paths, ChenileRemoteServiceDefinition service,
                              ChenileRemoteOperationDefinition operation, String prefix) {
        String method = operation.httpMethod.name().toLowerCase();
        Set<String> pathVariables = pathVariables(operation.url);
        ObjectNode generic = pathItem(paths, operation.url).putObject(method);
        generic.put("operationId", operation.contractName != null ? operation.contractName
                : service.serviceId + "_" + operation.name);
        if (operation.description != null) generic.put("summary", operation.description);
        generic.putArray("tags").add(service.serviceId);
        if (service.baseUrl != null && !service.baseUrl.isBlank()) {
            generic.putArray("servers").addObject().put("url", service.baseUrl);
        }
        ArrayNode parameters = generic.putArray("parameters");
        if (operation.params != null) {
            for (ChenileRemoteParamDefinition param : operation.params) {
                if (param.type != HttpBindingType.HEADER) continue;
                boolean inPath = pathVariables.contains(param.name);
                ObjectNode parameter = parameters.addObject();
                parameter.put("name", param.name).put("in", inPath ? "path" : "header").put("required", inPath);
                if (param.description != null) parameter.put("description", param.description);
                parameter.putObject("schema").put("type", "string");
            }
        }
        if (operation.requestSchema != null) setBody(generic, qualified(operation.requestSchema, prefix));
        ObjectNode ok = generic.putObject("responses").putObject("200").put("description", "OK");
        if (operation.responseSchema != null) {
            ok.putObject("content").putObject("application/json").set("schema",
                    qualified(operation.responseSchema, prefix));
        }
        if (operation.variants instanceof ArrayNode variants && !variants.isEmpty()) {
            describeVariants(paths, operation, method, generic, variants, pathVariables, prefix);
        }
    }

    private void describeVariants(ObjectNode paths, ChenileRemoteOperationDefinition operation, String method,
                                  ObjectNode generic, ArrayNode variants, Set<String> pathVariables, String prefix) {
        ArrayNode oneOf = objectMapper.createArrayNode();
        ObjectNode mapping = objectMapper.createObjectNode();
        Set<String> discriminatorFields = new LinkedHashSet<>();
        ObjectNode authorities = objectMapper.createObjectNode();
        for (JsonNode variant : variants) {
            JsonNode fixed = variant.path("fixedParameterValues");
            Set<String> fixedNames = new LinkedHashSet<>();
            fixed.properties().forEach(entry -> fixedNames.add(entry.getKey()));
            JsonNode body = variant.has("requestSchema") ? qualified(variant.get("requestSchema"), prefix) : null;
            if (!fixedNames.isEmpty() && pathVariables.containsAll(fixedNames)) {
                addVariantPath(paths, operation, method, generic, variant, fixed, body);
                continue;
            }
            if (body != null) oneOf.add(body);
            JsonNode discriminator = variant.path("bodyDiscriminator");
            if (discriminator.isObject() && body != null && body.has("$ref")) {
                discriminatorFields.add(discriminator.path("field").asString());
                mapping.put(discriminator.path("value").asString(), body.path("$ref").asString());
            }
            if (!variant.path("authorities").isEmpty()) {
                authorities.set(variant.path("name").asString(), variant.path("authorities"));
            }
        }
        if (!oneOf.isEmpty()) {
            ObjectNode schema = objectMapper.createObjectNode();
            schema.set("oneOf", oneOf);
            if (discriminatorFields.size() == 1) {
                schema.putObject("discriminator").put("propertyName", discriminatorFields.iterator().next())
                        .set("mapping", mapping);
            }
            setBody(generic, schema);
        }
        if (!authorities.isEmpty()) generic.set("x-chenile-authorities", authorities);
    }

    private void addVariantPath(ObjectNode paths, ChenileRemoteOperationDefinition operation, String method,
                                ObjectNode generic, JsonNode variant, JsonNode fixed, JsonNode body) {
        String path = operation.url;
        for (Map.Entry<String, JsonNode> value : fixed.properties()) {
            path = path.replace("{" + value.getKey() + "}", value.getValue().asString());
        }
        ObjectNode expanded = generic.deepCopy();
        expanded.put("operationId", variant.path("name").asString());
        if (variant.hasNonNull("description")) expanded.put("summary", variant.path("description").asString());
        ArrayNode parameters = expanded.putArray("parameters");
        for (JsonNode parameter : generic.path("parameters")) {
            if (!fixed.has(parameter.path("name").asString())) parameters.add(parameter);
        }
        expanded.remove("requestBody");
        if (body != null) setBody(expanded, body);
        if (!variant.path("authorities").isEmpty()) expanded.set("x-chenile-authorities", variant.path("authorities"));
        pathItem(paths, path).set(method, expanded);
    }

    private ObjectNode pathItem(ObjectNode paths, String path) {
        return paths.get(path) instanceof ObjectNode existing ? existing : paths.putObject(path);
    }

    private void setBody(ObjectNode operation, JsonNode schema) {
        operation.putObject("requestBody").put("required", true)
                .putObject("content").putObject("application/json").set("schema", schema);
    }

    /** A copy of a schema whose component references carry the prefix. */
    private JsonNode qualified(JsonNode schema, String prefix) {
        JsonNode copy = schema.deepCopy();
        if (!prefix.isEmpty()) qualifyReferences(copy, prefix);
        return copy;
    }

    private void qualifyReferences(JsonNode node, String prefix) {
        if (node instanceof ObjectNode objectNode) {
            JsonNode ref = objectNode.get("$ref");
            if (ref != null && ref.isValueNode() && ref.asString().startsWith(COMPONENTS_REF)) {
                objectNode.put("$ref", COMPONENTS_REF + prefix + ref.asString().substring(COMPONENTS_REF.length()));
            }
            objectNode.properties().forEach(entry -> qualifyReferences(entry.getValue(), prefix));
            return;
        }
        if (node.isArray()) node.forEach(child -> qualifyReferences(child, prefix));
    }

    private Set<String> pathVariables(String url) {
        Set<String> names = new LinkedHashSet<>();
        Matcher matcher = PATH_VARIABLE.matcher(url);
        while (matcher.find()) names.add(matcher.group(1));
        return names;
    }
}
