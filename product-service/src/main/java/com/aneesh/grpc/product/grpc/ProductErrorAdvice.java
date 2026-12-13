package com.aneesh.grpc.product.grpc;

import java.util.stream.StreamSupport;

import com.google.protobuf.Any;
import com.google.rpc.BadRequest;
import io.grpc.Status;
import io.grpc.StatusException;
import io.grpc.protobuf.StatusProto;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.springframework.grpc.server.advice.GrpcAdvice;
import org.springframework.grpc.server.advice.GrpcExceptionHandler;

import com.aneesh.grpc.product.service.ProductNotFoundException;

/**
 * Maps application exceptions to gRPC status codes. Validation failures also carry a
 * google.rpc.BadRequest detail that lists each invalid field.
 */
@GrpcAdvice
public class ProductErrorAdvice {

    @GrpcExceptionHandler(ProductNotFoundException.class)
    public Status handleNotFound(ProductNotFoundException ex) {
        return Status.NOT_FOUND.withDescription(ex.getMessage());
    }

    @GrpcExceptionHandler(ConstraintViolationException.class)
    public StatusException handleInvalid(ConstraintViolationException ex) {
        BadRequest.Builder badRequest = BadRequest.newBuilder();
        for (ConstraintViolation<?> violation : ex.getConstraintViolations()) {
            badRequest.addFieldViolations(BadRequest.FieldViolation.newBuilder()
                    .setField(lastNode(violation))
                    .setDescription(violation.getMessage()));
        }
        com.google.rpc.Status richStatus = com.google.rpc.Status.newBuilder()
                .setCode(Status.Code.INVALID_ARGUMENT.value())
                .setMessage("Request validation failed")
                .addDetails(Any.pack(badRequest.build()))
                .build();
        return StatusProto.toStatusException(richStatus);
    }

    private static String lastNode(ConstraintViolation<?> violation) {
        return StreamSupport.stream(violation.getPropertyPath().spliterator(), false)
                .reduce((first, second) -> second)
                .map(node -> node.getName())
                .orElse("");
    }
}
