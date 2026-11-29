Feature: The registry publishes the contracts of all services as OpenAPI
  Deployables publish each service's request, response and variant schemas to the registry. The registry serves
  them as one OpenAPI 3.1 document for the whole system, and one per service.

  Scenario: Publish a polymorphic contract
    When I construct a REST request with header "x-chenile-tenant-id" and value "tenant0"
    And I construct a REST request with header "x-chenile-eid" and value "E1"
    And I POST a REST request to URL "/serviceregistry" with payload
    """json
    {
      "serviceId": "orders",
      "serviceVersion": "v1",
      "baseUrl": "http://orders:8080",
      "monolithName": "orders-app",
      "schemas": {
        "OpenPayload": {"type": "object", "properties": {"priority": {"type": "string"}}},
        "ClosePayload": {"type": "object", "properties": {"resolution": {"type": "string"}}}
      },
      "operations": [
        {
          "name": "process",
          "contractName": "orders_process",
          "description": "Process an order event",
          "url": "/orders/{id}/{event}",
          "httpMethod": "PATCH",
          "params": [
            {"name": "id", "type": "HEADER"},
            {"name": "event", "type": "HEADER"},
            {"name": "payload", "type": "BODY"}
          ],
          "requestSchema": {"type": "object"},
          "variants": [
            {"name": "orders_process_open", "description": "Open an order",
             "fixedParameterValues": {"event": "open"}, "authorities": ["orders.open"],
             "requestSchema": {"$ref": "#/components/schemas/OpenPayload"}},
            {"name": "orders_process_close", "description": "Close an order",
             "fixedParameterValues": {"event": "close"}, "authorities": [],
             "requestSchema": {"$ref": "#/components/schemas/ClosePayload"}}
          ]
        }
      ]
    }
    """
    Then success is true

  Scenario: The service's own document expands each event into a path
    When I read the registry OpenAPI document of service "orders"
    Then the registry OpenAPI operation "PATCH" "/orders/{id}/{event}" has id "orders_process"
    And the registry OpenAPI operation "PATCH" "/orders/{id}/open" has id "orders_process_open"
    And the registry OpenAPI operation "PATCH" "/orders/{id}/open" needs authorities "orders.open"
    And the registry OpenAPI operation "PATCH" "/orders/{id}/open" has body "#/components/schemas/OpenPayload"
    And the registry OpenAPI operation "PATCH" "/orders/{id}/close" has id "orders_process_close"
    And the registry OpenAPI operation "PATCH" "/orders/{id}/open" is served from "http://orders:8080"
    And the registry OpenAPI document has schema "OpenPayload"

  Scenario: The system document qualifies each service's schemas
    When I read the registry OpenAPI document
    Then the registry OpenAPI document has schema "orders_OpenPayload"
    And the registry OpenAPI operation "PATCH" "/orders/{id}/open" has body "#/components/schemas/orders_OpenPayload"
