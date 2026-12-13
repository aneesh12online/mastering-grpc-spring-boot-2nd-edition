package com.aneesh.grpc.product.grpc;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicReference;

import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientCall;
import io.grpc.ClientInterceptor;
import io.grpc.ForwardingClientCall.SimpleForwardingClientCall;
import io.grpc.ForwardingClientCallListener.SimpleForwardingClientCallListener;
import io.grpc.ManagedChannel;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import io.grpc.health.v1.HealthCheckRequest;
import io.grpc.health.v1.HealthCheckResponse;
import io.grpc.health.v1.HealthGrpc;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.grpc.client.GrpcChannelFactory;

import com.aneesh.grpc.product.ProductClientsTestConfig;
import com.aneesh.grpc.product.TestTokens;
import com.aneesh.grpc.product.v1.GetProductRequest;
import com.aneesh.grpc.product.v1.ProductServiceGrpc;

@SpringBootTest
@AutoConfigureTestGrpcTransport
@Import(ProductClientsTestConfig.class)
class ProductInfrastructureTest {

    @Autowired
    ProductServiceGrpc.ProductServiceBlockingStub stub;

    @Autowired
    GrpcChannelFactory channels;

    @Autowired
    TestTokens tokens;

    @Test
    void requestIdSentByClientIsEchoedBack() {
        HeaderCapture capture = new HeaderCapture("req-42");

        stub.withInterceptors(tokens.admin(), capture)
                .getProduct(GetProductRequest.newBuilder().setId(1).build());

        assertThat(capture.responseRequestId.get()).isEqualTo("req-42");
    }

    @Test
    void requestIdIsGeneratedWhenClientSendsNone() {
        HeaderCapture capture = new HeaderCapture(null);

        stub.withInterceptors(tokens.admin(), capture)
                .getProduct(GetProductRequest.newBuilder().setId(1).build());

        assertThat(capture.responseRequestId.get()).isNotBlank();
    }

    @Test
    void healthServiceReportsServing() {
        ManagedChannel channel = channels.createChannel("product");
        try {
            HealthCheckResponse response = HealthGrpc.newBlockingStub(channel)
                    .check(HealthCheckRequest.getDefaultInstance());
            assertThat(response.getStatus())
                    .isEqualTo(HealthCheckResponse.ServingStatus.SERVING);
        } finally {
            channel.shutdownNow();
        }
    }

    /** Sends an optional x-request-id and records the one the server returns. */
    static final class HeaderCapture implements ClientInterceptor {

        private final String requestId;
        final AtomicReference<String> responseRequestId = new AtomicReference<>();

        HeaderCapture(String requestId) {
            this.requestId = requestId;
        }

        @Override
        public <ReqT, RespT> ClientCall<ReqT, RespT> interceptCall(
                MethodDescriptor<ReqT, RespT> method, CallOptions options, Channel next) {
            return new SimpleForwardingClientCall<>(next.newCall(method, options)) {
                @Override
                public void start(Listener<RespT> listener, Metadata headers) {
                    if (requestId != null) {
                        headers.put(RequestIdInterceptor.HEADER, requestId);
                    }
                    super.start(new SimpleForwardingClientCallListener<>(listener) {
                        @Override
                        public void onHeaders(Metadata responseHeaders) {
                            responseRequestId.set(
                                    responseHeaders.get(RequestIdInterceptor.HEADER));
                            super.onHeaders(responseHeaders);
                        }
                    }, headers);
                }
            };
        }
    }
}
