# cloud-shizune — Samurai Game Hub

Android companion app and a small FastAPI coordinator for **authorized** PC
hosts. The app includes a curated free-to-play catalog with official store
links, a separate paid-games section, Steam store search, host discovery, and
host reservation through the coordinator.

Fortnite is distributed through Epic Games, not Steam. Euro Truck Simulator 2
is a paid Steam game; it is labeled separately and is not included in the free
catalog. Store availability and pricing may vary by region and change over
time.

The app also includes a developer profile section for Juan Antonio Sánchez
Santamaría (JASS), with links to his portfolio, LinkedIn, and GitHub profile.

On Android, the Fortnite card opens the official Xbox Cloud Gaming page in the
browser. The game runs on Xbox's cloud service, not on the phone or inside this
app; sign-in, region availability, and a stable internet connection are
required. Sign in or link the same Epic account to access its Fortnite items.

This project is an early prototype. It does not host games, provide computers,
or process purchases. The Fortnite button hands off to Microsoft's Xbox Cloud
Gaming service. For Steam PC sessions, the selected PC must be online and run
an authorized streaming host/client setup such as Steam Link or
Sunshine/Moonlight; the coordinator only reserves a host and does not broker
the video stream.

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
`http://192.168.1.10:8000` on a trusted local network). Do not expose the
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
distance. The host owner must separately configure and authorize their game
streaming software.

The coordinator is not production-ready: it has no user authentication,
payments, abuse controls, TLS termination, persistent hosted database, or
streaming transport. Do not use it to coordinate public or third-party PCs.

## Docker and Envoy

```bash
docker compose up -d --build
envoy run deploy --host=user@server --branch=main
```

Use a trusted environment and configure TLS and access controls before
deploying beyond a private test network.
