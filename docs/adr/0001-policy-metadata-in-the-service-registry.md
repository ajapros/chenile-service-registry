# ADR 0001: policy metadata travels to the service registry

Status: Accepted. Decision 1 implemented 2026-12-14 (published as `policies` on services and operations); decisions 2 and 3 still open.
Repositories: chenile-service-registry (api, service, delegate), chenile-core (chenile-core), chenile-security
(auth-framework gateway), chenile-proxies, cheniledocs.github.io

## Context

A Chenile service policy is two things: the **data** that configures it and the **interceptor** that enforces it.
The data is declared with annotations. Any annotation whose type is marked `@ChenileAnnotation` is picked up at
startup without framework changes:

- `AnnotationChenileServiceInitializer.collectChenileAnnotations` scans the controller class, and
  `OperationDefinitionProducerBase.collectChenileAnnotations` scans each operation method.
- Each annotation is stored on `ChenileServiceDefinition` / `OperationDefinition` twice: as the annotation instance
  (`putExtensionAsAnnotation`) and as a map of its attributes under the annotation's simple name (`putExtension`).
- Interceptors read it with `exchange.getExtensionByAnnotation(X.class)`: the operation's annotation, falling back
  to the service's. `@SecurityConfig` (chenile-security) is declared and consumed exactly this way.

So the **local registry**, `ChenileConfiguration`, already holds every policy's data for the services a deployable
hosts. The **global registry** does not:

- `ChenileRemoteServiceDefinition` and `ChenileRemoteOperationDefinition` carry ids, versions, URLs, parameters,
  client interceptor names, the JSON Schema contract and the polymorph variants (ADR 0001 in chenile-core), but no
  annotation extensions.
- `OperationDefinition.getExtensions()` is `@JsonIgnore`, so the extensions do not appear in `/service-info` either.

That gap matters for policies that must act **before** traffic reaches the service. **Rate limiting** is the clearest
case. An interceptor inside the service enforces a limit only after the request has been accepted, routed and
admitted to the service; by then the load has arrived, and the service must be scaled to absorb traffic it is about
to reject. A rate limit has to be enforced upstream, at the edge, and the edge can only enforce what it knows. The
configuration therefore has to be available in the service registry, which is the one place that describes every
service and operation of the system.

The same holds, to a lesser degree, for other edge-relevant policy data: coarse authorization hints, quotas, payload
size limits, maintenance windows.

## Decision

### 1. Publish `@ChenileAnnotation` data to the service registry

When a deployable publishes its services (`ServiceRegistryInitializer`, `RemoteServiceRegistryInitializer`), each
`ChenileRemoteServiceDefinition` and `ChenileRemoteOperationDefinition` also carries the **attribute maps** of the
service's and operation's `@ChenileAnnotation` annotations, keyed by the annotation's simple name (the same key
`putExtension` uses locally), for example:

```json
"policies": {
  "RateLimit": { "perMinute": 60, "burst": 10 },
  "SecurityConfig": { "value": "PROTECTED", "authorities": ["order.approve"], "authoritiesSupplier": "" }
}
```

- Stored in a JSON column on both tables (with `JsonNodeConverter`, like `shared_schemas` and
  `variant_definitions`).
- Included in `ServiceRegistryFingerprint`, so a changed limit is a changed definition and clients refresh.
- Copied by `ServiceRegistryServiceImpl.refreshCanonical` like the other contract fields.
- Restored on the client side by the delegate as attribute maps. Annotation instances are not reconstructed
  remotely; consumers read maps.

No change is needed in services: an annotation that is already a `@ChenileAnnotation` is published as it is.

### 2. Enforce edge policies from the registry, before traffic reaches the service

Rate limits (and other edge policies) are enforced upstream of the service, using the configuration held in the
service registry. The service never sees traffic over its limit, so it does not have to scale for it.

The local interceptor model is unchanged for last-mile policies (fine-grained authorization, tenancy, auditing),
which need the domain context only the service has.

### 3. Document the boundary

chenile.org's policies page (`/how-it-works/policies/`) says today that policy data is available from the local
registry. Once this ADR is implemented it also says the data is published to the global registry, and the rate
limiting example moves to the edge.

## Consequences

- Policy data becomes a published part of a service's contract, visible to every registry reader. Anything secret
  must never be placed in a `@ChenileAnnotation` attribute; this needs to be stated in the annotation's Javadoc and
  in the docs.
- Changing a limit means redeploying the service that declares it (the annotation is in code), unless an override
  mechanism is added (see open questions).
- Registry payloads grow slightly; the fingerprint makes refreshes precise.
- Edge enforcement depends on the registry being reachable or cached at the edge; the delegate's cache already
  covers reads.

## Alternatives considered

- **Enforce rate limits in a local interceptor.** Rejected: too late; the traffic has already been admitted and the
  service has to scale for it.
- **Configure limits only in the gateway.** Rejected as the only source: the limit then lives far from the operation
  it governs and drifts from it. It stays possible as an override.
- **Publish whole annotation instances.** Rejected: annotations cannot be serialized and rebuilt across JVMs in a
  portable way; attribute maps can.

## Open questions

1. **Where enforcement runs.** The intent is to intercept and enforce in the service registry. Options: the
   registry acts as the policy decision point that the gateway consults (a Spring Cloud Gateway filter in
   chenile-security's gateway resolves the route to a service and operation and applies the registry's limit), or
   traffic is routed through a registry-backed edge component. Remote Chenile proxies could apply the same limits
   on the client side.
2. **Rate-limit semantics.** Per operation or per service; per tenant, per user, per client id or global; window
   and burst; shared counters across gateway instances (for example Redis) or per instance.
3. **Which annotations are published.** *Resolved for now:* every `@ChenileAnnotation` except `ChenilePolymorph`,
   which is already published as variants. An opt-in marker can still be added if some annotation must stay local.
   Original question: All `@ChenileAnnotation` types, or only those that opt in (for example an
   attribute on `@ChenileAnnotation`, or a separate marker). `@ChenilePolymorph` is already published as variants
   and may be excluded.
4. **Attribute value types.** *Resolved:* strings, numbers and booleans as they are; enums by name; classes by
   fully qualified name; nested annotations as objects of their attributes; arrays and collections as JSON arrays;
   keys sorted so the fingerprint is stable (`PolicyAttributes`). Original question: Enums, classes, nested annotations and arrays in attribute maps need a defined JSON
   form.
5. **Overrides without redeploying.** Whether the registry (or cconfig) can override published values per
   environment or tenant.
6. **JSON-defined services.** Services declared in JSON service definitions have no annotations; whether their
   definitions gain an equivalent `policies` block.
