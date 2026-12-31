"""Package the signed Maps edition. Never distribute the local unlock file."""
import os
import secrets
import sys
from pathlib import Path

from cryptography.hazmat.primitives.ciphers.aead import AESGCM


def bundle(source, destination):
    unlock = Path(__file__).resolve().parent / "build/private/maps-unlock.txt"
    if not unlock.exists():
        with unlock.open("x", encoding="ascii") as out:
            out.write(secrets.token_hex(16))
    key = bytes.fromhex(unlock.read_text(encoding="ascii").strip())
    if len(key) != 16:
        raise ValueError("Invalid maps-unlock.txt")
    nonce = os.urandom(12)
    destination.write_bytes(nonce + AESGCM(key).encrypt(nonce, source.read_bytes(), None))


if __name__ == "__main__":
    bundle(Path(sys.argv[1]), Path(sys.argv[2]))
