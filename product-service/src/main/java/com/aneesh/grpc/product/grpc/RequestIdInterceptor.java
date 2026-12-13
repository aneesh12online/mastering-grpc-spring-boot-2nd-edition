package com.aneesh.grpc.product.grpc;

import java.util.Optional;
import java.util.UUID;

import io.grpc.Context;
import io.grpc.Contexts;
import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.Status;
import io.grpc.ForwardingServerCall.SimpleForwardingServerCall;
import org.springframework.grpc.server.GlobalServerInterceptor;
import org.springframework.stereotype.Component;

/**
 * Applies to every service. Reuses the caller's x-request-id header or creates one,
 * returns it in the response headers (or trailers for error replies), and makes it
 * available through {@link #CONTEXT_KEY}.
 */
@Component
@GlobalServerInterceptor
public class RequestIdInterceptor implements ServerInterceptor {

    public static final Metadata.Key<String> HEADER =
            Metadata.Key.of("x-request-id", Metadata.ASCII_STRING_MARSHALLER);

    public static final Context.Key<String> CONTEXT_KEY = Context.key("request-id");

    @Override
    public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
            ServerCall<ReqT, RespT> call, Metadata headers,
            ServerCallHandler<ReqT, RespT> next) {
        String requestId = Optional.ofNullable(headers.get(HEADER))
                .filter(value -> !value.isBlank())
                .orElseGet(() -> UUID.randomUUID().toString());
        ServerCall<ReqT, RespT> withRequestId = new SimpleForwardingServerCall<>(call) {
            private boolean headersSent;

            @Override
            public void sendHeaders(Metadata responseHeaders) {
                headersSent = true;
                responseHeaders.put(HEADER, requestId);
                super.sendHeaders(responseHeaders);
            }

            @Override
            public void sendMessage(RespT message) {
                // gRPC sends headers implicitly on the first message; make it explicit
                // so the request ID goes out with them.
                if (!headersSent) {
                    sendHeaders(new Metadata());
                }
                super.sendMessage(message);
            }

            @Override
            public void close(Status status, Metadata trailers) {
                trailers.put(HEADER, requestId);
                super.close(status, trailers);
            }
        };
        Context context = Context.current().withValue(CONTEXT_KEY, requestId);
        return Contexts.interceptCall(context, withRequestId, headers, next);
    }
}
