package org.chenile.service.registry.configuration.controller;

import org.chenile.service.registry.service.impl.ServiceRegistryOpenApi;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.node.ObjectNode;

/**
 * Serves the OpenAPI 3.1 documents built from the registry's contracts. Like springdoc's <code>/v3/api-docs</code>,
 * these are plain documentation endpoints that return the document itself (not a <code>GenericResponse</code>), so
 * Swagger UI and other OpenAPI tools can read them.
 */
@RestController
public class ServiceRegistryOpenApiController {
    private final ServiceRegistryOpenApi serviceRegistryOpenApi;

    public ServiceRegistryOpenApiController(ServiceRegistryOpenApi serviceRegistryOpenApi) {
        this.serviceRegistryOpenApi = serviceRegistryOpenApi;
    }

    @GetMapping(value = "/serviceregistry/openapi", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ObjectNode> openApi() {
        return ResponseEntity.ok(serviceRegistryOpenApi.document());
    }

    @GetMapping(value = "/serviceregistry/{serviceId}/openapi", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ObjectNode> openApi(@PathVariable("serviceId") String serviceId) {
        return ResponseEntity.ok(serviceRegistryOpenApi.document(serviceId));
    }
}
