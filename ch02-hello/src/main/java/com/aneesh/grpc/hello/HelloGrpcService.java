package com.aneesh.grpc.hello;

import com.aneesh.grpc.hello.v1.HelloReply;
import com.aneesh.grpc.hello.v1.HelloRequest;
import com.aneesh.grpc.hello.v1.HelloServiceGrpc;
import io.grpc.stub.StreamObserver;
import org.springframework.grpc.server.service.GrpcService;

/**
 * Server side: extend the generated ImplBase and mark the bean with
 * {@link GrpcService}. Spring gRPC discovers every bean that is both a
 * {@code BindableService} and annotated, and registers it on the server.
 */
@GrpcService
public class HelloGrpcService extends HelloServiceGrpc.HelloServiceImplBase {

    @Override
    public void sayHello(HelloRequest request, StreamObserver<HelloReply> observer) {
        String name = request.getName().isBlank() ? "world" : request.getName();
        observer.onNext(HelloReply.newBuilder()
                .setMessage("Hello, " + name + "!")
                .build());
        observer.onCompleted();
    }
}
