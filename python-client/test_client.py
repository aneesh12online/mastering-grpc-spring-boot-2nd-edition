"""Tests the client against an in-process fake server (no product-service needed).

Run: python -m unittest -v test_client
"""
import pathlib
import sys
import threading
import time
import unittest
from concurrent import futures

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent / "generated"))

import grpc  # noqa: E402
from product.v1 import product_pb2, product_pb2_grpc, review_pb2  # noqa: E402

import client  # noqa: E402


class FakeProductService(product_pb2_grpc.ProductServiceServicer):

    def __init__(self):
        self.unavailable_left = 0
        self.sleep_seconds = 0.0
        self.attempts = 0
        self.lock = threading.Lock()

    def _check_token(self, context):
        if ("authorization", "Bearer good-token") not in context.invocation_metadata():
            context.abort(grpc.StatusCode.UNAUTHENTICATED, "missing token")

    def GetProduct(self, request, context):
        with self.lock:
            self.attempts += 1
            failing = self.unavailable_left > 0
            if failing:
                self.unavailable_left -= 1
        self._check_token(context)
        if failing:
            context.abort(grpc.StatusCode.UNAVAILABLE, "injected failure")
        time.sleep(self.sleep_seconds)
        if request.id != 1:
            context.abort(grpc.StatusCode.NOT_FOUND, f"Product {request.id} not found")
        return product_pb2.Product(id=1, name="Fake keyboard", price_cents=12900)

    def ListProducts(self, request, context):
        self._check_token(context)
        return product_pb2.ListProductsResponse(total=2)

    def ListProductReviews(self, request, context):
        self._check_token(context)
        for rating in (5, 3):
            yield review_pb2.Review(product_id=request.product_id, rating=rating)


class ProductClientTest(unittest.TestCase):

    @classmethod
    def setUpClass(cls):
        cls.fake = FakeProductService()
        cls.server = grpc.server(futures.ThreadPoolExecutor(max_workers=4))
        product_pb2_grpc.add_ProductServiceServicer_to_server(cls.fake, cls.server)
        port = cls.server.add_insecure_port("localhost:0")
        cls.server.start()
        cls.channel = client.make_channel(f"localhost:{port}")
        cls.good = client.ProductClient(cls.channel, "good-token")

    @classmethod
    def tearDownClass(cls):
        cls.channel.close()
        cls.server.stop(grace=None)

    def setUp(self):
        self.fake.unavailable_left = 0
        self.fake.sleep_seconds = 0.0
        self.fake.attempts = 0

    def test_get_product_returns_message(self):
        product = self.good.get_product(1)
        self.assertEqual(product.name, "Fake keyboard")
        self.assertEqual(product.price_cents, 12900)

    def test_list_products_reads_total(self):
        self.assertEqual(self.good.list_products(category="peripherals").total, 2)

    def test_review_stream_yields_every_message(self):
        ratings = [r.rating for r in self.good.list_reviews(1)]
        self.assertEqual(ratings, [5, 3])

    def test_missing_token_is_unauthenticated(self):
        anonymous = client.ProductClient(self.channel, None)
        with self.assertRaises(grpc.RpcError) as ctx:
            anonymous.get_product(1)
        self.assertEqual(ctx.exception.code(), grpc.StatusCode.UNAUTHENTICATED)

    def test_unknown_product_is_not_found(self):
        with self.assertRaises(grpc.RpcError) as ctx:
            self.good.get_product(999)
        self.assertEqual(ctx.exception.code(), grpc.StatusCode.NOT_FOUND)
        self.assertIn("NOT_FOUND", client.describe_error(ctx.exception))

    def test_unavailable_is_retried_until_success(self):
        self.fake.unavailable_left = 2
        self.assertEqual(self.good.get_product(1).id, 1)
        self.assertEqual(self.fake.attempts, 3)

    def test_deadline_is_enforced_by_the_client(self):
        self.fake.sleep_seconds = 3.0  # longer than the 2s per-call timeout
        with self.assertRaises(grpc.RpcError) as ctx:
            client.ProductClient(self.channel, "good-token").get_product(1)
        self.assertEqual(ctx.exception.code(), grpc.StatusCode.DEADLINE_EXCEEDED)


if __name__ == "__main__":
    unittest.main()
