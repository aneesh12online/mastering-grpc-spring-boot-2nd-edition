"""Generate Python gRPC stubs from the shared .proto files into ./generated."""
import pathlib
import sys

import grpc_tools
from grpc_tools import protoc

HERE = pathlib.Path(__file__).resolve().parent
PROTO_DIR = HERE.parent / "proto" / "src" / "main" / "proto"
OUT = HERE / "generated"
# google/protobuf/*.proto ship inside grpcio-tools.
WELL_KNOWN = pathlib.Path(grpc_tools.__file__).resolve().parent / "_proto"


def main() -> int:
    OUT.mkdir(exist_ok=True)
    protos = sorted(str(p.relative_to(PROTO_DIR)) for p in PROTO_DIR.rglob("*.proto"))
    code = protoc.main(["protoc", f"-I{PROTO_DIR}", f"-I{WELL_KNOWN}",
                        f"--python_out={OUT}",
                        f"--pyi_out={OUT}", f"--grpc_python_out={OUT}", *protos])
    if code == 0:
        # Make each generated directory a package so imports like product.v1 resolve.
        for folder in {p.parent for p in OUT.rglob("*_pb2.py")}:
            while folder != OUT:
                (folder / "__init__.py").touch()
                folder = folder.parent
        print(f"generated {len(protos)} proto file(s) into {OUT}")
    return code


if __name__ == "__main__":
    sys.exit(main())
