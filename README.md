# Cloud PC Shizune

Android prototype and FastAPI coordinator for discovering and reserving
**authorized remote PC hosts**. The app is branded as a Cloud PC dashboard,
but this repository does **not** provision virtual machines, supply Windows
desktops, or transmit a remote screen.

The current API can list recently registered hosts and reserve one for a
session. The Android app labels reservations as reservations, not streaming
connections. An actual cloud PC service still needs operator-provided compute
instances with appropriate GPU capacity, licensed operating systems and
software, user authentication, VM lifecycle management, network/video
streaming, security controls, and operating costs.

The app shows a requested profile of 500 GB storage as a future requirement;
no disk space or virtual PC is currently provisioned by this project.

## Android app

Open this directory in Android Studio, or build a debug APK with Gradle 8.11.1
and Android SDK platform 35:

```bash
gradle assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
GitHub Actions builds the APK on manual dispatch and on `v*` tags; tagged
builds publish the APK as a GitHub Release asset.

In the app, enter the reachable API base URL (for example
`http://192.168.1.10:8000` on a trusted local network). Do not expose this
prototype API directly to the public internet.

## FastAPI coordinator

```bash
python3 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
uvicorn main:app --host 0.0.0.0 --port 8000
```

API docs: `http://localhost:8000/docs`.

Host registration requires explicit consent. Hosts send a heartbeat every 30
seconds; sessions select a recent available host, optionally by geographic
distance. Hosts must be owned or explicitly authorized by their operators.

The coordinator is not production-ready: it has no user authentication,
payments, abuse controls, TLS termination, persistent hosted database, VM
provisioning, or streaming transport. Do not use it to coordinate public or
third-party PCs.

## Docker and Envoy

```bash
docker compose up -d --build
envoy run deploy --host=user@server --branch=main
```

Use a trusted environment and configure TLS and access controls before
deploying beyond a private test network.
