package com.aneesh.grpc.product.security;

import java.nio.charset.StandardCharsets;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.grpc.server.GlobalServerInterceptor;
import org.springframework.grpc.server.security.AuthenticationProcessInterceptor;
import org.springframework.grpc.server.security.GrpcSecurity;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * gRPC calls: a bearer JWT is required for everything except health and reflection.
 * DeleteProduct also needs the {@code products:admin} scope.
 * HTTP (actuator): health and Prometheus are public; everything else is denied.
 */
@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

    static final String ADMIN_AUTHORITY = "SCOPE_products:admin";

    private static final String[] PUBLIC_CALLS = {
        "grpc.health.v1.Health/Check",
        "grpc.health.v1.Health/Watch",
        "grpc.reflection.v1.ServerReflection/ServerReflectionInfo"
    };

    @Bean
    JwtDecoder jwtDecoder(@Value("${product.security.jwt-secret}") String secret) {
        return NimbusJwtDecoder.withSecretKey(hmacKey(secret))
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
    }

    @Bean
    @GlobalServerInterceptor
    AuthenticationProcessInterceptor grpcAuthentication(GrpcSecurity grpc)
            throws Exception {
        return grpc
                .authorizeRequests(requests -> requests
                        .methods(PUBLIC_CALLS)
                        .permitAll()
                        .methods("product.v1.ProductService/DeleteProduct")
                        .hasAuthority(ADMIN_AUTHORITY)
                        .allRequests().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()))
                .build();
    }

    /** REST API: same JWT as gRPC. Any valid token may read; creating needs admin. */
    @Bean
    SecurityFilterChain httpSecurity(HttpSecurity http) throws Exception {
        return http
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers("/actuator/health", "/actuator/health/**",
                                "/actuator/prometheus").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/products")
                                .hasAuthority(ADMIN_AUTHORITY)
                        .requestMatchers("/api/products", "/api/products/**")
                                .authenticated()
                        // Error dispatch (404, 400) re-enters the chain at /error.
                        .requestMatchers("/error").permitAll()
                        .anyRequest().denyAll())
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()))
                .build();
    }

    /** Shared by the decoder here and the token helper in the tests. */
    public static SecretKey hmacKey(String secret) {
        return new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }
}
