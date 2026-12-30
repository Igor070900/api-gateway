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
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
                .header("Accept", "text/plain")
                .header("Authorization", "Bearer test-token")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().contentType("text/plain")
                .expectBody(String.class)
                .isEqualTo("Backend response");

        RecordedRequest recordedRequest = MOCK_BACKEND.takeRequest(5, TimeUnit.SECONDS);

        assertNotNull(recordedRequest, "Backend should receive the request");
        assertEquals("text/plain", recordedRequest.getHeader("Accept"));
        assertEquals("Bearer test-token", recordedRequest.getHeader("Authorization"));
        assertEquals("GET", recordedRequest.getMethod());
        assertEquals("/proxy-test/hello?source=gateway", recordedRequest.getPath());
    }

    @Test
    void shouldForwardMultipartFileUpload() throws InterruptedException {
        MOCK_BACKEND.enqueue(new MockResponse()
                .setResponseCode(202)
                .setHeader("Content-Type", "application/json")
                .setBody("{\"status\":\"PROCESSING\"}"));

        webTestClient.post()
                .uri("/proxy-test/upload")
                .contentType(org.springframework.http.MediaType.MULTIPART_FORM_DATA)
                .bodyValue("""
                    --boundary
                    Content-Disposition: form-data; name="file"; filename="test.pdf"
                    Content-Type: application/pdf

                    test pdf content
                    --boundary--
                    """.replace("\n", "\r\n"))
                .exchange()
                .expectStatus().isAccepted()
                .expectBody()
                .jsonPath("$.status").isEqualTo("PROCESSING");

        RecordedRequest recordedRequest = MOCK_BACKEND.takeRequest(5, TimeUnit.SECONDS);

        assertNotNull(recordedRequest, "Backend should receive multipart request");
        assertEquals("POST", recordedRequest.getMethod());
        assertEquals("/proxy-test/upload", recordedRequest.getPath());
        assertTrue(
                recordedRequest.getHeader("Content-Type").startsWith("multipart/form-data"),
                "Content-Type should be multipart/form-data"
        );
        assertTrue(
                recordedRequest.getBody().readUtf8().contains("test pdf content"),
                "Uploaded file content should be forwarded to backend"
        );
    }

    @Test
    void shouldForwardBinaryDownloadResponse() throws InterruptedException {
        byte[] pdfContent = new byte[]{
                0x25, 0x50, 0x44, 0x46, 0x2D, 0x31, 0x2E, 0x37
        };

        MOCK_BACKEND.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/pdf")
                .setHeader("Content-Disposition", "attachment; filename=\"result.pdf\"")
                .setBody(new okio.Buffer().write(pdfContent)));

        webTestClient.get()
                .uri("/proxy-test/download")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().contentType("application/pdf")
                .expectHeader().valueEquals(
                        "Content-Disposition",
                        "attachment; filename=\"result.pdf\""
                )
                .expectBody(byte[].class)
                .value(responseBody -> assertArrayEquals(pdfContent, responseBody));

        RecordedRequest recordedRequest = MOCK_BACKEND.takeRequest(5, TimeUnit.SECONDS);

        assertNotNull(recordedRequest, "Backend should receive download request");
        assertEquals("GET", recordedRequest.getMethod());
        assertEquals("/proxy-test/download", recordedRequest.getPath());
    }

    @Test
    void shouldForwardClientErrorResponseFromBackend() throws InterruptedException {
        MOCK_BACKEND.enqueue(new MockResponse()
                .setResponseCode(409)
                .setHeader("Content-Type", "text/plain")
                .setBody("Conversion failed"));

        webTestClient.get()
                .uri("/proxy-test/files/download")
                .exchange()
                .expectStatus().isEqualTo(409)
                .expectHeader().contentType("text/plain")
                .expectBody(String.class)
                .isEqualTo("Conversion failed");

        RecordedRequest recordedRequest = MOCK_BACKEND.takeRequest(5, TimeUnit.SECONDS);

        assertNotNull(recordedRequest, "Backend should receive the request");
        assertEquals("GET", recordedRequest.getMethod());
        assertEquals("/proxy-test/files/download", recordedRequest.getPath());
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