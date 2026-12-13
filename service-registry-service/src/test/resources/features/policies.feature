Feature: The registry publishes the policies that services declare with Chenile annotations
  Any annotation marked with @ChenileAnnotation is captured on the local service or operation definition. When a
  deployable publishes its services, the registry carries these annotations as policies: attribute maps keyed by
  the annotation's simple name (ADR 0001). Edge components, auditors and other readers can then see them.

  Scenario: A deployable publishes the policies on a service and on its operations
    When I construct a REST request with header "x-chenile-tenant-id" and value "tenant0"
    And I construct a REST request with header "x-chenile-eid" and value "E1"
    And I GET a REST request to URL "/serviceregistry/policyTestService"
    Then success is true
    And the REST response key "operations[0].name" is "ship"
    And the REST response key "policies.RateLimit.perMinute" is "600"
    And the REST response key "policies.RateLimit.scope" is "TENANT"
    And the REST response key "operations[0].policies.RateLimit.perMinute" is "60"
    And the REST response key "operations[0].policies.RateLimit.burst" is "10"
    And the REST response key "operations[0].policies.RateLimit.scope" is "USER"
    And the REST response key "operations[0].policies.RateLimit.tiers[0]" is "gold"
    And the REST response key "operations[0].policies.RateLimit.tiers[1]" is "silver"

  Scenario: Policies saved directly to the registry are stored and returned
    When I construct a REST request with header "x-chenile-tenant-id" and value "tenant0"
    And I construct a REST request with header "x-chenile-eid" and value "E1"
    And I POST a REST request to URL "/serviceregistry" with payload
    """json
    {
      "serviceId": "refunds",
      "serviceVersion": "v1",
      "baseUrl": "http://refunds:8080",
      "monolithName": "payments-app",
      "policies": {"RateLimit": {"perMinute": 1000}},
      "operations": [
        {
          "name": "refundOrder",
          "url": "/refunds/{id}",
          "httpMethod": "POST",
          "params": [{"name": "id", "type": "HEADER"}],
          "policies": {"SecurityConfig": {"authorities": ["refund.approve"]}}
        }
      ]
    }
    """
    Then success is true
    When I construct a REST request with header "x-chenile-tenant-id" and value "tenant0"
    And I construct a REST request with header "x-chenile-eid" and value "E1"
    And I GET a REST request to URL "/serviceregistry/refunds/v1"
    Then success is true
    And the REST response key "policies.RateLimit.perMinute" is "1000"
    And the REST response key "operations[0].policies.SecurityConfig.authorities[0]" is "refund.approve"

  Scenario: A service without Chenile annotations publishes no policies
    When I construct a REST request with header "x-chenile-tenant-id" and value "tenant0"
    And I construct a REST request with header "x-chenile-eid" and value "E1"
    And I GET a REST request to URL "/serviceregistry/serviceregistryService"
    Then success is true
    And the REST response does not contain key "policies"
