package com.iedev.apigateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.gateway.handler.predicate.PredicateDefinition;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.route.RouteDefinition;
import org.springframework.cloud.gateway.route.RouteDefinitionLocator;
import org.springframework.cloud.gateway.route.RouteLocator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=false"
})
class FlowManagerRouteTests {

    @Autowired
    private RouteLocator routeLocator;

    @Autowired
    private RouteDefinitionLocator routeDefinitionLocator;

    @Test
    void shouldConfigureFlowManagerRoute() {
        Route route = routeLocator.getRoutes()
                .filter(candidate -> candidate.getId().equals("flow-manager-files"))
                .blockFirst();

        assertNotNull(route, "FlowManager route should be configured");
        assertEquals("lb://flow-manager", route.getUri().toString());
    }

    @Test
    void shouldConfigureFlowManagerPathPredicate() {
        RouteDefinition route = routeDefinitionLocator.getRouteDefinitions()
                .filter(definition -> definition.getId().equals("flow-manager-files"))
                .blockFirst();

        assertNotNull(route, "FlowManager route definition should exist");

        PredicateDefinition pathPredicate = route.getPredicates().stream()
                .filter(predicate -> predicate.getName().equals("Path"))
                .findFirst()
                .orElseThrow();

        assertEquals(
                "/api/v1/files/**",
                pathPredicate.getArgs().get("_genkey_0")
        );
    }
}