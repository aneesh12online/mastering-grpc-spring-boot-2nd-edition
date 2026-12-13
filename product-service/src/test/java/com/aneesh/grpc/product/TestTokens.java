package com.aneesh.grpc.product;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientCall;
import io.grpc.ClientInterceptor;
import io.grpc.ForwardingClientCall.SimpleForwardingClientCall;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import com.aneesh.grpc.product.security.SecurityConfig;

/** Signs HS256 tokens with the same key the server verifies with. */
public final class TestTokens {

    private static final Metadata.Key<String> AUTHORIZATION =
            Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);

    private final NimbusJwtEncoder encoder;

    public TestTokens(String secret) {
        this.encoder = new NimbusJwtEncoder(
                new ImmutableSecret<>(SecurityConfig.hmacKey(secret)));
    }

    public ClientInterceptor admin() {
        return bearer(token("admin", List.of("products:admin"), Duration.ofMinutes(5)));
    }

    public ClientInterceptor reader() {
        return bearer(token("reader", List.of("products:read"), Duration.ofMinutes(5)));
    }

    public ClientInterceptor expired() {
        return bearer(token("admin", List.of("products:admin"), Duration.ofMinutes(-5)));
    }

    /** Raw tokens for REST calls, which do not go through the gRPC interceptor. */
    public String adminToken() {
        return token("admin", List.of("products:admin"), Duration.ofMinutes(5));
    }

    public String readerToken() {
        return token("reader", List.of("products:read"), Duration.ofMinutes(5));
    }

    private String token(String subject, List<String> scopes, Duration validFor) {
        Instant expiresAt = Instant.now().plus(validFor);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(subject)
                .issuedAt(expiresAt.minusSeconds(60))
                .expiresAt(expiresAt)
                .claim("scope", String.join(" ", scopes))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private static ClientInterceptor bearer(String token) {
        return new ClientInterceptor() {
            @Override
            public <ReqT, RespT> ClientCall<ReqT, RespT> interceptCall(
                    MethodDescriptor<ReqT, RespT> method, CallOptions options,
                    Channel next) {
                return new SimpleForwardingClientCall<>(next.newCall(method, options)) {
                    @Override
                    public void start(Listener<RespT> listener, Metadata headers) {
                        headers.put(AUTHORIZATION, "Bearer " + token);
                        super.start(listener, headers);
                    }
                };
            }
        };
    }
}
