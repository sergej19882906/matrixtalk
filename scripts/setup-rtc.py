#!/usr/bin/env python3
"""Prepare the MatrixRTC deployment of the group calls.

Creates the registration of the focus service (lk-jwt-service) and writes the
settings the compose stack needs into the .env file. The secrets are generated
here and never printed: they live in the .env file and in the registration.

Run: python -I scripts/setup-rtc.py [--livekit-url wss://matrix-rtc.example.org]
"""
import argparse
import os
from pathlib import Path
import secrets
import sys

ROOT = Path(__file__).resolve().parents[1]
ENV_FILE = ROOT / ".env"
REGISTRATION = ROOT / "server-data" / "lk-jwt-service" / "registration.yaml"

REGISTRATION_TEMPLATE = """id: lk-jwt-service
as_token: "{as_token}"
hs_token: "{hs_token}"
sender_localpart: _lk_jwt_service
namespaces:
  users:
    - exclusive: false
      regex: ".*"
url: null
io.element.msc4502.scopes: ["urn:matrix:client:io.element.msc4502:rooms:is_joined"]
io.element.msc4512.proxy_prefix: "rtc/livekit"
io.element.msc4512.proxy_url: "http://lk-jwt-service:8080"
"""


def read_env(path):
    values = {}
    if path.is_file():
        for line in path.read_text(encoding="utf-8").splitlines():
            stripped = line.strip()
            if not stripped or stripped.startswith("#") or "=" not in stripped:
                continue
            key, _, value = stripped.partition("=")
            values[key.strip()] = value.strip()
    return values


def write_env(path, values, order):
    """Rewrites the .env with the known keys first, the rest as they were."""
    lines = []
    written = set()
    for key in order:
        if key in values:
            lines.append(f"{key}={values[key]}")
            written.add(key)
    for key, value in values.items():
        if key not in written:
            lines.append(f"{key}={value}")
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--livekit-url",
        help="The public WebSocket address of the SFU, e.g. wss://matrix-rtc.example.org",
    )
    parser.add_argument("--env", default=str(ENV_FILE), help="The .env file of the stack")
    parser.add_argument(
        "--registration",
        default=str(REGISTRATION),
        help="Where the registration of the focus service is written",
    )
    arguments = parser.parse_args(argv)

    env_path = Path(arguments.env)
    values = read_env(env_path)
    livekit_url = arguments.livekit_url or values.get("MATRIX_RTC_LIVEKIT_URL", "")
    if not livekit_url:
        print(
            "The public address of the SFU is needed: pass --livekit-url wss://... "
            "(a TLS reverse proxy in front of the livekit container)",
            file=sys.stderr,
        )
        return 2
    if not livekit_url.startswith("wss://") and not livekit_url.startswith("ws://"):
        print("The address of the SFU must start with wss:// (or ws:// for a test)", file=sys.stderr)
        return 2

    values["MATRIX_RTC_LIVEKIT_URL"] = livekit_url
    values.setdefault("LIVEKIT_API_KEY", "lk-jwt-service")
    if not values.get("LIVEKIT_API_SECRET"):
        values["LIVEKIT_API_SECRET"] = secrets.token_hex(32)

    registration_path = Path(arguments.registration)
    if registration_path.is_file():
        print(f"The registration already exists ({registration_path}); it is left as it is.")
        for key in ("LIVEKIT_AS_TOKEN", "LIVEKIT_HS_TOKEN"):
            if not values.get(key):
                print(f"  {key} is not in the .env file", file=sys.stderr)
    else:
        as_token = values.get("LIVEKIT_AS_TOKEN") or secrets.token_hex(32)
        hs_token = values.get("LIVEKIT_HS_TOKEN") or secrets.token_hex(32)
        values["LIVEKIT_AS_TOKEN"] = as_token
        values["LIVEKIT_HS_TOKEN"] = hs_token
        registration_path.parent.mkdir(parents=True, exist_ok=True)
        registration_path.write_text(
            REGISTRATION_TEMPLATE.format(as_token=as_token, hs_token=hs_token),
            encoding="utf-8",
        )
        print(f"The registration of the focus service is written to {registration_path}.")

    write_env(env_path, values, ["MATRIX_SERVER_NAME", "MATRIX_RTC_LIVEKIT_URL", "LIVEKIT_API_KEY", "LIVEKIT_API_SECRET", "LIVEKIT_AS_TOKEN", "LIVEKIT_HS_TOKEN"])
    print(f"The settings are written to {env_path}.")

    print("")
    print("Next steps:")
    print("  1. Put a TLS reverse proxy in front of the livekit container:")
    print(f"     {livekit_url} -> http://127.0.0.1:7880")
    print("  2. Open the media ports in the firewall: 7882/udp and 50100-50200/udp.")
    print("  3. Start the stack with the profile:")
    print("     docker compose -f docker-compose.bridges.yml --profile rtc up -d")
    print("  4. Restart Synapse so that it reads the new configuration:")
    print("     docker compose -f docker-compose.bridges.yml restart synapse")
    return 0


if __name__ == "__main__":
    sys.exit(main())
