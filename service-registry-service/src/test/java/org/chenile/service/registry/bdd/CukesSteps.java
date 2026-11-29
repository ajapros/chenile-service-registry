package org.chenile.service.registry.bdd;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.cucumber.spring.CucumberContextConfiguration;
import org.chenile.service.registry.SpringTestConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * Hooks the Spring configuration up to the features, and reads the registry's OpenAPI documents (which are plain
 * OpenAPI JSON, not a GenericResponse, so the shared REST steps cannot read them).
 */
@CucumberContextConfiguration
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,classes = SpringTestConfig.class)
@AutoConfigureMockMvc
@ActiveProfiles("unittest")
public class CukesSteps {
	@Autowired MockMvc mvc;
	private JsonNode openApi;

	@Given("dummy") public void dummy(){}

	@When("I read the registry OpenAPI document")
	public void readAggregatedDocument() throws Exception {
		openApi = read("/serviceregistry/openapi");
	}

	@When("I read the registry OpenAPI document of service {string}")
	public void readServiceDocument(String serviceId) throws Exception {
		openApi = read("/serviceregistry/" + serviceId + "/openapi");
	}

	@Then("the registry OpenAPI operation {string} {string} has id {string}")
	public void operationId(String method, String path, String operationId) {
		assertEquals(operationId, operation(method, path).path("operationId").asString());
	}

	@Then("the registry OpenAPI operation {string} {string} needs authorities {string}")
	public void authorities(String method, String path, String authorities) {
		List<String> actual = new ArrayList<>();
		operation(method, path).path("x-chenile-authorities").forEach(node -> actual.add(node.asString()));
		assertEquals(Arrays.asList(authorities.split(",")), actual);
	}

	@Then("the registry OpenAPI operation {string} {string} has body {string}")
	public void body(String method, String path, String ref) {
		assertEquals(ref, operation(method, path).path("requestBody").path("content").path("application/json")
				.path("schema").path("$ref").asString());
	}

	@Then("the registry OpenAPI operation {string} {string} is served from {string}")
	public void server(String method, String path, String url) {
		assertEquals(url, operation(method, path).path("servers").path(0).path("url").asString());
	}

	@Then("the registry OpenAPI document has schema {string}")
	public void schema(String name) {
		assertNotNull(openApi, "Read a registry OpenAPI document first");
		assertTrue(openApi.path("components").path("schemas").has(name),
				"No schema " + name + " in " + openApi.path("components"));
	}

	private JsonNode read(String url) throws Exception {
		return new ObjectMapper().readTree(mvc.perform(get(url)).andReturn().getResponse().getContentAsString());
	}

	private JsonNode operation(String method, String path) {
		assertNotNull(openApi, "Read a registry OpenAPI document first");
		JsonNode operation = openApi.path("paths").path(path).path(method.toLowerCase());
		assertTrue(operation.isObject(), "No operation " + method + " " + path + " in " + openApi.path("paths"));
		return operation;
	}
}
