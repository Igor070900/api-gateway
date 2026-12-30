package com.iedev.apigateway;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "eureka.client.enabled=false",
                "spring.cloud.discovery.enabled=false"
        }
)
@Import(FlowManagerProxyIntegrationTests.MockBackendConfiguration.class)
class FlowManagerProxyIntegrationTests {

    private static final MockWebServer MOCK_BACKEND = new MockWebServer();

    @LocalServerPort
    private int gatewayPort;

    @Autowired
    private WebTestClient webTestClient;

    @BeforeAll
    static void startMockBackend() throws IOException {
        MOCK_BACKEND.start();
    }

    @AfterAll
    static void stopMockBackend() throws IOException {
        MOCK_BACKEND.shutdown();
    }

    @Test
    void shouldForwardRequestToBackendAndReturnResponse() throws InterruptedException {
        MOCK_BACKEND.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/plain")
                .setBody("Backend response"));

        webTestClient.get()
                .uri("/proxy-test/hello?source=gateway")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().contentType("text/plain")
                .expectBody(String.class)
                .isEqualTo("Backend response");

        RecordedRequest recordedRequest = MOCK_BACKEND.takeRequest(5, TimeUnit.SECONDS);

        assertNotNull(recordedRequest, "Backend should receive the request");
        assertEquals("GET", recordedRequest.getMethod());
        assertEquals("/proxy-test/hello?source=gateway", recordedRequest.getPath());
    }

    @TestConfiguration
    static class MockBackendConfiguration {

        @Bean
        RouteLocator mockBackendRoute(RouteLocatorBuilder builder) {
            return builder.routes()
                    .route("mock-backend", route -> route
                            .path("/proxy-test/**")
                            .uri(MOCK_BACKEND.url("/").toString()))
                    .build();
        }
    }
}