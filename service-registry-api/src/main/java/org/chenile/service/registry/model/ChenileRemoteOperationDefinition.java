package org.chenile.service.registry.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import org.chenile.core.model.HTTPMethod;
import org.chenile.core.model.HttpBindingType;
import org.chenile.core.model.OperationDefinition;
import org.chenile.core.model.ParamDefinition;
import org.chenile.core.polymorph.ChenilePolymorphVariant;
import org.chenile.core.schema.ChenileJsonSchemaGenerator;
import org.chenile.core.util.convert.ChenileTypeUtils;
import org.chenile.jpautils.entity.BaseJpaEntity;
import org.chenile.owiz.Command;
import org.chenile.service.registry.context.RemoteChenileExchange;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "operation_definition")
public class ChenileRemoteOperationDefinition extends BaseJpaEntity {
    @Transient @JsonIgnore
    private Logger logger = LoggerFactory.getLogger(getClass());
    public String description;
    public String name;
    @OneToMany(cascade = CascadeType.ALL,fetch = FetchType.EAGER,orphanRemoval = true)
    @OrderColumn(name = "param_order")
    public List<ChenileRemoteParamDefinition> params;
    public String consumes = "JSON";
    public String url;
    public String output;
    @Enumerated(EnumType.STRING)
    public HTTPMethod httpMethod;



    @JsonIgnore @Transient
    public ParameterizedTypeReference<?> outputAsParameterizedReference;
    /**
     * The Parameterized Type reference is stored as string here for the purpose of
     * serialization. The actual reference cannot be serialized and hence ignored when
     * storing to DB or when echoed out as JSON.
     */
    private String outputAsStringReference;
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(
            name = "client_op_interceptors",
            joinColumns = @JoinColumn(name = "id", referencedColumnName = "ID")
    )
    @OrderColumn(name = "interceptor_order")
    @Column(name = "interceptor_name")
    public List<String> clientInterceptorNames;
    @JsonIgnore @Transient
    public List<Command<RemoteChenileExchange>> clientInterceptors ;
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(
            name = "operation_definition_body_type_selectors",
            joinColumns = @JoinColumn(name = "operation_definition_id", referencedColumnName = "ID")
    )
    @OrderColumn(name = "selector_order")
    @Column(name = "selector_name")
    public List<String> bodyTypeSelectorComponentNames;

    /** The operation's name in every published contract (MCP tool, OpenAPI operation id). */
    public String contractName;
    /** JSON Schema of the request body; references point at the service's shared schemas. */
    @Convert(converter = JsonNodeConverter.class)
    @Column(name = "request_schema", length = 1000000)
    public JsonNode requestSchema;
    /** JSON Schema of the response. */
    @Convert(converter = JsonNodeConverter.class)
    @Column(name = "response_schema", length = 1000000)
    public JsonNode responseSchema;
    /**
     * The variants of a polymorphic operation: name, description, fixedParameterValues, bodyDiscriminator
     * ({field, value}), authorities and requestSchema of each.
     */
    @Convert(converter = JsonNodeConverter.class)
    @Column(name = "variant_definitions", length = 1000000)
    public JsonNode variants;
    /**
     * The operation's policies: the attribute maps of the {@code @ChenileAnnotation} annotations on its method,
     * keyed by the annotation's simple name (ADR 0001). Null when the operation declares none.
     */
    @Convert(converter = JsonNodeConverter.class)
    @Column(name = "policies", length = 1000000)
    public JsonNode policies;

    public ChenileRemoteOperationDefinition(){}

    /**
     * The registry entry of an operation with its contract. Shared schemas are added to the service's components.
     */
    public ChenileRemoteOperationDefinition(OperationDefinition od, ChenileJsonSchemaGenerator schemaGenerator,
                                            ObjectNode components) {
        this(od);
        this.contractName = od.getContractName();
        ParamDefinition body = od.getParams() == null ? null : od.getParams().stream()
                .filter(param -> param.getType() == HttpBindingType.BODY).findFirst().orElse(null);
        if (body != null) {
            this.requestSchema = schemaGenerator.generateReference(defaultBodyType(od, body), components);
        }
        Type responseType = od.getOutputAsParameterizedReference() != null
                ? od.getOutputAsParameterizedReference().getType() : od.getOutput();
        if (responseType != null && responseType != void.class && responseType != Void.class) {
            this.responseSchema = schemaGenerator.generateReference(responseType, components);
        }
        if (od.getVariants().isEmpty()) return;
        ObjectMapper objectMapper = new ObjectMapper();
        ArrayNode variantNodes = objectMapper.createArrayNode();
        for (ChenilePolymorphVariant variant : od.getVariants()) {
            ObjectNode node = variantNodes.addObject();
            node.put("name", variant.name());
            node.put("description", variant.description());
            node.set("fixedParameterValues", objectMapper.valueToTree(variant.fixedParameterValues()));
            if (variant.bodyDiscriminator() != null) {
                node.putObject("bodyDiscriminator")
                        .put("field", variant.bodyDiscriminator().field())
                        .put("value", variant.bodyDiscriminator().value());
            }
            node.set("authorities", objectMapper.valueToTree(variant.authorities()));
            if (body != null) node.set("requestSchema", variantBodySchema(od, body, variant, schemaGenerator,
                    components, objectMapper));
        }
        this.variants = variantNodes;
    }

    private Type defaultBodyType(OperationDefinition od, ParamDefinition body) {
        if (od.getInput() != null && od.getInput() != String.class) return od.getInput();
        return body.getParamType() == null ? Object.class : body.getParamType();
    }

    private JsonNode variantBodySchema(OperationDefinition od, ParamDefinition body, ChenilePolymorphVariant variant,
                                       ChenileJsonSchemaGenerator schemaGenerator, ObjectNode components,
                                       ObjectMapper objectMapper) {
        String explicitSchema = variant.parameterSchemas().get(body.getName());
        if (explicitSchema != null && !explicitSchema.isBlank()) {
            return schemaGenerator.withComponents((ObjectNode) objectMapper.readTree(explicitSchema), components);
        }
        Type type = variant.parameterTypes().get(body.getName());
        return schemaGenerator.generateReference(type == null ? defaultBodyType(od, body) : type, components);
    }
    public ChenileRemoteOperationDefinition(OperationDefinition od) {
        this.clientInterceptorNames = od.getClientInterceptorComponentNames();
        this.bodyTypeSelectorComponentNames = od.getBodyTypeSelectorComponentNames() == null
                ? null
                : List.of(od.getBodyTypeSelectorComponentNames());
        this.name = od.getName();
        this.url = od.getUrl();
        this.httpMethod = od.getHttpMethod();
        if (od.getConsumes() != null)
         this.consumes = od.getConsumes().name();
        this.description = od.getDescription();
        this.policies = new PolicyAttributes().toJson(od.getExtensions());
        List<ChenileRemoteParamDefinition> params = new ArrayList<>();
        for (ParamDefinition pd : od.getParams()){
            ChenileRemoteParamDefinition crpd = new ChenileRemoteParamDefinition(pd);
            params.add(crpd);
        }
        if (od.getOutputAsParameterizedReference() != null) {
            this.outputAsStringReference = od.getOutputAsParameterizedReference().getType().getTypeName();
            this.outputAsParameterizedReference = od.getOutputAsParameterizedReference();
        }
        this.output = od.getOutput()!=null?od.getOutput().getName():null;
        this.params = params;
    }

    public String getOutputAsStringReference() {
        return this.outputAsStringReference;
    }

    public void setOutputAsStringReference(String outputAsStringReference) {
        this.outputAsStringReference = outputAsStringReference;
        if (outputAsStringReference == null || outputAsStringReference.isBlank()) {
            this.outputAsParameterizedReference = null;
            return;
        }
        try {
            this.outputAsParameterizedReference = ChenileTypeUtils.makeParameterizedTypeReference(outputAsStringReference);
        }catch(Exception ignore){
            logger.warn("Unable to deserialize the string received for parameterized type:|{}|", outputAsStringReference);
        }
    }
}
