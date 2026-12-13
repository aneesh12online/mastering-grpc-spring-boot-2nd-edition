"""Prints an HS256 JWT for product-service, signed with the shared dev secret.

Usage: python gen_token.py [--scope "products:admin products:read"] [--ttl 600]
The secret comes from PRODUCT_JWT_SECRET and defaults to the dev value in
product-service/src/main/resources/application.properties.
"""
import argparse
import base64
import hashlib
import hmac
import json
import os
import time

DEV_SECRET = "dev-only-secret-please-change-0123456789"


def _b64(data: bytes) -> str:
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode()


def make_token(secret: str, subject: str, scope: str, ttl: int = 600) -> str:
    now = int(time.time())
    header = {"alg": "HS256", "typ": "JWT"}
    payload = {"sub": subject, "iat": now, "exp": now + ttl, "scope": scope}
    signing_input = ".".join(
        _b64(json.dumps(part, separators=(",", ":")).encode())
        for part in (header, payload))
    signature = hmac.new(secret.encode(), signing_input.encode(), hashlib.sha256)
    return f"{signing_input}.{_b64(signature.digest())}"


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__,
                                     formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--subject", default="python-client")
    parser.add_argument("--scope", default="products:admin products:read")
    parser.add_argument("--ttl", type=int, default=600, help="seconds")
    args = parser.parse_args()
    secret = os.environ.get("PRODUCT_JWT_SECRET", DEV_SECRET)
    print(make_token(secret, args.subject, args.scope, args.ttl))


if __name__ == "__main__":
    main()
