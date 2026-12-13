package org.chenile.service.registry.configuration.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.chenile.base.response.GenericResponse;
import org.chenile.http.annotation.ChenileController;
import org.chenile.http.handler.ControllerSupport;
import org.chenile.service.registry.policytest.RateLimit;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * A test service that declares a service-wide policy on the class and a stricter one on an operation, so the tests
 * can check that both are published to the registry.
 */
@RestController
@ChenileController(value = "policyTestService", serviceName = "_policyTestService_")
@RateLimit(perMinute = 600)
public class PolicyTestController extends ControllerSupport {

    @PostMapping("/policytest/ship")
    @RateLimit(perMinute = 60, burst = 10, scope = RateLimit.Scope.USER, tiers = {"gold", "silver"})
    public ResponseEntity<GenericResponse<String>> ship(HttpServletRequest httpServletRequest,
                                                        @RequestBody String orderId) {
        return process(httpServletRequest, orderId);
    }
}
