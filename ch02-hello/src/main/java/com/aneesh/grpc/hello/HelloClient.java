package com.aneesh.grpc.hello;

import org.springframework.stereotype.Service;

import com.aneesh.grpc.hello.v1.HelloReply;
import com.aneesh.grpc.hello.v1.HelloRequest;
import com.aneesh.grpc.hello.v1.HelloServiceGrpc.HelloServiceBlockingStub;

@Service
public class HelloClient {

    private final HelloServiceBlockingStub stub;

    public HelloClient(HelloServiceBlockingStub stub) {
        this.stub = stub;
    }

    public String greet(String name) {
        HelloReply reply = stub.sayHello(HelloRequest.newBuilder().setName(name).build());
        return reply.getMessage();
    }
}
