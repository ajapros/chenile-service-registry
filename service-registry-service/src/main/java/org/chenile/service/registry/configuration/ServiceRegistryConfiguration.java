package org.chenile.service.registry.configuration;

import org.chenile.service.registry.service.ServiceRegistryService;
import org.chenile.service.registry.service.healthcheck.ServiceregistryHealthChecker;
import org.chenile.service.registry.service.impl.ServiceRegistryServiceImpl;
import org.chenile.service.registry.service.impl.ServiceRegistryOpenApi;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 This is where you will instantiate all the required classes in Spring

*/
@Configuration
public class ServiceRegistryConfiguration {
	@Bean public ServiceRegistryService _serviceregistryService_() {
		return new ServiceRegistryServiceImpl();
	}

	/** Builds the aggregated and per-service OpenAPI documents from the registry's contracts. */
	@Bean public ServiceRegistryOpenApi serviceRegistryOpenApi(
			@Qualifier("_serviceregistryService_") ServiceRegistryService serviceRegistryService) {
		return new ServiceRegistryOpenApi(serviceRegistryService);
	}

	@Bean ServiceregistryHealthChecker serviceregistryHealthChecker(){
    	return new ServiceregistryHealthChecker();
    }

}
