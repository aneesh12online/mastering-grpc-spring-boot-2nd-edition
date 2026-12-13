"""Python client for product-service. Needs stubs (gen_stubs.py) and a JWT (gen_token.py).

Usage:
  python gen_stubs.py
  PRODUCT_TOKEN=$(python gen_token.py) python client.py --target localhost:9090
"""
import argparse
import json
import os
import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent / "generated"))

import grpc  # noqa: E402
from grpc_status import rpc_status  # noqa: E402
from google.rpc import error_details_pb2  # noqa: E402
from product.v1 import product_pb2, product_pb2_grpc  # noqa: E402

# Retry UNAVAILABLE on the idempotent reads, with exponential backoff.
SERVICE_CONFIG = {
    "methodConfig": [{
        "name": [{"service": "product.v1.ProductService"}],
        "timeout": "5s",
        "retryPolicy": {
            "maxAttempts": 4,
            "initialBackoff": "0.1s",
            "maxBackoff": "1s",
            "backoffMultiplier": 2,
            "retryableStatusCodes": ["UNAVAILABLE"],
        },
    }]
}


def make_channel(target: str) -> grpc.Channel:
    # Plaintext to match the default server port. Use grpc.secure_channel for TLS.
    options = [("grpc.service_config", json.dumps(SERVICE_CONFIG)),
               ("grpc.keepalive_time_ms", 60_000)]
    return grpc.insecure_channel(target, options=options)


class ProductClient:

    def __init__(self, channel: grpc.Channel, token: str | None):
        self._stub = product_pb2_grpc.ProductServiceStub(channel)
        self._metadata = (("authorization", f"Bearer {token}"),) if token else ()

    def get_product(self, product_id: int) -> product_pb2.Product:
        return self._stub.GetProduct(
            product_pb2.GetProductRequest(id=product_id),
            metadata=self._metadata, timeout=2)

    def list_products(self, category: str = "", page: int = 0,
                      size: int = 10) -> product_pb2.ListProductsResponse:
        return self._stub.ListProducts(
            product_pb2.ListProductsRequest(category=category, page=page, size=size),
            metadata=self._metadata, timeout=2)

    def list_reviews(self, product_id: int, min_rating: int = 0):
        """Server streaming: yields one Review at a time."""
        return self._stub.ListProductReviews(
            product_pb2.ListProductReviewsRequest(
                product_id=product_id, min_rating=min_rating),
            metadata=self._metadata, timeout=5)


def describe_error(error: grpc.RpcError) -> str:
    """Turns a gRPC error into one line, including google.rpc.BadRequest fields."""
    line = f"{error.code().name}: {error.details()}"
    status = rpc_status.from_call(error)
    for detail in (status.details if status else []):
        if detail.Is(error_details_pb2.BadRequest.DESCRIPTOR):
            bad = error_details_pb2.BadRequest()
            detail.Unpack(bad)
            fields = ", ".join(v.field for v in bad.field_violations)
            line += f" (fields: {fields})"
    return line


def run_demo(client: ProductClient) -> None:
    keyboard = client.get_product(1)
    print(f"GetProduct 1: {keyboard.name} at {keyboard.price_cents} cents")

    page = client.list_products(category="peripherals")
    print(f"ListProducts peripherals: {page.total} total")

    reviews = list(client.list_reviews(1))
    print(f"ListProductReviews 1: {len(reviews)} reviews (streamed)")

    try:
        client.get_product(999999)
    except grpc.RpcError as error:
        print(f"GetProduct 999999 failed: {describe_error(error)}")


def main() -> int:
    parser = argparse.ArgumentParser(description="Calls product-service over gRPC.")
    parser.add_argument("--target", default=os.environ.get("PRODUCT_TARGET",
                                                           "localhost:9090"))
    parser.add_argument("--token", default=os.environ.get("PRODUCT_TOKEN"))
    args = parser.parse_args()
    if not args.token:
        print("No token: set PRODUCT_TOKEN or pass --token (see gen_token.py).",
              file=sys.stderr)
        return 2
    with make_channel(args.target) as channel:
        try:
            run_demo(ProductClient(channel, args.token))
        except grpc.RpcError as error:
            print(f"request failed: {describe_error(error)}", file=sys.stderr)
            return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
