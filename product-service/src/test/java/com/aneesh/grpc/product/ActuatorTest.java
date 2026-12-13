package com.aneesh.grpc.product;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import com.aneesh.grpc.product.v1.GetProductRequest;
import com.aneesh.grpc.product.v1.ProductServiceGrpc;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestGrpcTransport
@Import(ProductClientsTestConfig.class)
class ActuatorTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    ProductServiceGrpc.ProductServiceBlockingStub stub;

    @Autowired
    TestTokens tokens;

    @Test
    void healthIsUp() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"status\":\"UP\"")));
    }

    @Test
    void prometheusExposesGrpcServerMetrics() throws Exception {
        stub.withInterceptors(tokens.admin())
                .getProduct(GetProductRequest.newBuilder().setId(1).build());

        mvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("grpc_server")));
    }
}
