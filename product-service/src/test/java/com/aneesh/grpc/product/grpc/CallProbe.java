package com.aneesh.grpc.product.grpc;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import io.grpc.Context;
import io.grpc.Deadline;
import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.Status;
import org.slf4j.MDC;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.grpc.server.GlobalServerInterceptor;

/**
 * Test-only server interceptor. Counts attempts, fails the first N with UNAVAILABLE,
 * delays handlers, and records what the handler could see (thread, deadline, trace id).
 */
class CallProbe implements ServerInterceptor {

    final AtomicInteger attempts = new AtomicInteger();
    final AtomicInteger failuresLeft = new AtomicInteger();
    final AtomicLong delayMillis = new AtomicLong();
    final AtomicReference<Deadline> deadline = new AtomicReference<>();
    final AtomicReference<Boolean> virtualThread = new AtomicReference<>();
    final AtomicReference<String> traceId = new AtomicReference<>();

    void reset() {
        attempts.set(0);
        failuresLeft.set(0);
        delayMillis.set(0);
        deadline.set(null);
        virtualThread.set(null);
        traceId.set(null);
    }

    @Override
    public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
            ServerCall<ReqT, RespT> call, Metadata headers,
            ServerCallHandler<ReqT, RespT> next) {
        attempts.incrementAndGet();
        virtualThread.set(Thread.currentThread().isVirtual());
        deadline.set(Context.current().getDeadline());
        traceId.set(MDC.get("traceId"));
        if (failuresLeft.getAndUpdate(n -> Math.max(0, n - 1)) > 0) {
            call.close(Status.UNAVAILABLE.withDescription("injected failure"),
                    new Metadata());
            return new ServerCall.Listener<>() {
            };
        }
        sleep(delayMillis.get());
        return next.startCall(call, headers);
    }

    private static void sleep(long millis) {
        if (millis > 0) {
            try {
                TimeUnit.MILLISECONDS.sleep(millis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Config {

        @Bean
        @GlobalServerInterceptor
        CallProbe callProbe() {
            return new CallProbe();
        }
    }
}
