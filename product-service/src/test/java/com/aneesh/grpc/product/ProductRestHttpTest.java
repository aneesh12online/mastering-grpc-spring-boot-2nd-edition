package com.aneesh.grpc.product;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

/**
 * Real HTTP on a random port. MockMvc does not run the container's error dispatch
 * to /error, so a 404 that turns into a 403 only shows up here.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@AutoConfigureTestGrpcTransport
@Import(ProductClientsTestConfig.class)
class ProductRestHttpTest {

    @LocalServerPort
    int port;

    @Autowired
    TestTokens tokens;

    @Test
    void unknownProductIsNotFoundOverHttp() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri("/api/products/999999"))
                .header("Authorization", "Bearer " + tokens.adminToken()).GET().build();

        assertThat(send(request).statusCode()).isEqualTo(404);
    }

    @Test
    void invalidCreateIsBadRequestOverHttp() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri("/api/products"))
                .header("Authorization", "Bearer " + tokens.adminToken())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"name\":\" \",\"priceCents\":1,\"category\":\"x\"}"))
                .build();

        assertThat(send(request).statusCode()).isEqualTo(400);
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private static HttpResponse<String> send(HttpRequest request) throws Exception {
        return HttpClient.newHttpClient().send(request,
                HttpResponse.BodyHandlers.ofString());
    }
}
