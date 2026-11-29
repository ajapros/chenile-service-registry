package org.chenile.service.registry.bdd;

import io.cucumber.junit.Cucumber;
import io.cucumber.junit.CucumberOptions;
import org.junit.runner.RunWith;
import org.springframework.test.context.ActiveProfiles;


@RunWith(Cucumber.class)
@CucumberOptions(
        features = "src/test/resources/features",
        glue = {
                "org.chenile.service.registry.bdd",
                "org.chenile.cucumber.rest"
        },
        plugin = {"pretty"}
)
@ActiveProfiles("unittest")
public class CukesRestTest {

}
