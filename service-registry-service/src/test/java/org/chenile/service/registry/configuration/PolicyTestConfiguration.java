package org.chenile.service.registry.configuration;

import org.chenile.service.registry.policytest.PolicyTestService;
import org.chenile.service.registry.policytest.PolicyTestServiceImpl;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the test service whose policies the registry must publish. */
@Configuration
public class PolicyTestConfiguration {
    @Bean
    public PolicyTestService _policyTestService_() {
        return new PolicyTestServiceImpl();
    }
}
