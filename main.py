import hashlib
import os
import secrets
import sqlite3
import time
from contextlib import asynccontextmanager
from math import atan2, cos, radians, sin, sqrt
from typing import Optional

import httpx
from fastapi import FastAPI, Header, HTTPException, Query
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field


DB_PATH = os.getenv("DB_PATH", "cloudgaming.db")


def db():
    connection = sqlite3.connect(DB_PATH)
    connection.row_factory = sqlite3.Row
    return connection


def initialize_database():
    with db() as connection:
        connection.executescript(
            """
            CREATE TABLE IF NOT EXISTS hosts (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                address TEXT NOT NULL,
                latitude REAL,
                longitude REAL,
                gpu TEXT NOT NULL,
                cpu TEXT NOT NULL,
                ram_gb INTEGER NOT NULL,
                available INTEGER NOT NULL DEFAULT 1,
                last_seen REAL NOT NULL,
                token_hash TEXT NOT NULL,
                consent INTEGER NOT NULL DEFAULT 1
            );

            CREATE TABLE IF NOT EXISTS sessions (
                id TEXT PRIMARY KEY,
                host_id TEXT NOT NULL,
                user_id TEXT NOT NULL,
                steam_app_id TEXT,
                status TEXT NOT NULL,
                created_at REAL NOT NULL,
                ended_at REAL,
                FOREIGN KEY(host_id) REFERENCES hosts(id)
            );
            """
        )


@asynccontextmanager
async def lifespan(app: FastAPI):
    initialize_database()
    yield


app = FastAPI(
    title="Authorized Steam Cloud Host API",
    version="1.0.0",
    lifespan=lifespan,
)
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_methods=["*"],
    allow_headers=["*"],
)


class HostRegistration(BaseModel):
    name: str = Field(min_length=2, max_length=80)
    address: str = Field(min_length=3, max_length=255)
    latitude: Optional[float] = Field(default=None, ge=-90, le=90)
    longitude: Optional[float] = Field(default=None, ge=-180, le=180)
    gpu: str = Field(min_length=2, max_length=120)
    cpu: str = Field(min_length=2, max_length=120)
    ram_gb: int = Field(ge=4, le=1024)
    consent_confirmed: bool


class Heartbeat(BaseModel):
    available: bool = True


class SessionRequest(BaseModel):
    user_id: str = Field(min_length=1, max_length=100)
    steam_app_id: Optional[str] = Field(default=None, pattern=r"^\d+$")
    latitude: Optional[float] = Field(default=None, ge=-90, le=90)
    longitude: Optional[float] = Field(default=None, ge=-180, le=180)


def hash_token(token: str) -> str:
    return hashlib.sha256(token.encode()).hexdigest()


def haversine_km(lat1: float, lon1: float, lat2: float, lon2: float) -> float:
    radius = 6371.0
    dlat = radians(lat2 - lat1)
    dlon = radians(lon2 - lon1)
    value = sin(dlat / 2) ** 2 + cos(radians(lat1)) * cos(radians(lat2)) * sin(dlon / 2) ** 2
    return radius * 2 * atan2(sqrt(value), sqrt(1 - value))


def verify_host_token(host_id: str, token: Optional[str]) -> dict:
    if not token:
        raise HTTPException(status_code=401, detail="Missing X-Host-Token")
    with db() as connection:
        host = connection.execute("SELECT * FROM hosts WHERE id = ?", (host_id,)).fetchone()
    if not host or host["token_hash"] != hash_token(token):
        raise HTTPException(status_code=401, detail="Invalid host token")
    return dict(host)


@app.get("/health")
def health():
    return {"status": "ok", "mode": "authorized-host-mvp"}


@app.post("/hosts/register")
def register_host(host: HostRegistration):
    if not host.consent_confirmed:
        raise HTTPException(status_code=400, detail="Host consent is required")

    host_id = secrets.token_urlsafe(10)
    token = secrets.token_urlsafe(32)
    with db() as connection:
        connection.execute(
            """
            INSERT INTO hosts (
                id, name, address, latitude, longitude, gpu, cpu, ram_gb,
                available, last_seen, token_hash, consent
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 1, ?, ?, 1)
            """,
            (
                host_id,
                host.name,
                host.address,
                host.latitude,
                host.longitude,
                host.gpu,
                host.cpu,
                host.ram_gb,
                time.time(),
                hash_token(token),
            ),
        )

    return {
        "id": host_id,
        "token": token,
        "message": "Save the token securely. It authorizes control of this host.",
    }


@app.post("/hosts/{host_id}/heartbeat")
def host_heartbeat(
    host_id: str,
    heartbeat: Heartbeat,
    x_host_token: Optional[str] = Header(default=None, alias="X-Host-Token"),
):
    verify_host_token(host_id, x_host_token)
    with db() as connection:
        connection.execute(
            "UPDATE hosts SET available = ?, last_seen = ? WHERE id = ?",
            (1 if heartbeat.available else 0, time.time(), host_id),
        )
    return {"status": "ok"}


@app.get("/hosts")
def list_hosts():
    cutoff = time.time() - 90
    with db() as connection:
        hosts = connection.execute(
            """
            SELECT id, name, address, latitude, longitude, gpu, cpu, ram_gb,
                   available, last_seen
            FROM hosts
            WHERE consent = 1 AND last_seen >= ?
            ORDER BY last_seen DESC
            """,
            (cutoff,),
        ).fetchall()
    return {"hosts": [dict(host) for host in hosts]}


@app.post("/sessions")
def create_session(request: SessionRequest):
    cutoff = time.time() - 90
    with db() as connection:
        hosts = connection.execute(
            """
            SELECT * FROM hosts
            WHERE consent = 1 AND available = 1 AND last_seen >= ?
            """,
            (cutoff,),
        ).fetchall()

        host = None
        distance = None
        if hosts:
            candidates = [dict(row) for row in hosts]
            if request.latitude is not None and request.longitude is not None:
                located = [
                    item
                    for item in candidates
                    if item["latitude"] is not None and item["longitude"] is not None
                ]
                if located:
                    host = min(
                        located,
                        key=lambda item: haversine_km(
                            request.latitude,
                            request.longitude,
                            item["latitude"],
                            item["longitude"],
                        ),
                    )
                    distance = haversine_km(
                        request.latitude,
                        request.longitude,
                        host["latitude"],
                        host["longitude"],
                    )
            if host is None:
                host = candidates[0]

        if not host:
            raise HTTPException(status_code=404, detail="No authorized host is currently available")

        session_id = secrets.token_urlsafe(16)
        connection.execute(
            """
            INSERT INTO sessions (id, host_id, user_id, steam_app_id, status, created_at)
            VALUES (?, ?, ?, ?, 'starting', ?)
            """,
            (session_id, host["id"], request.user_id, request.steam_app_id, time.time()),
        )
        connection.execute("UPDATE hosts SET available = 0 WHERE id = ?", (host["id"],))

    return {
        "session_id": session_id,
        "host": {
            "id": host["id"],
            "name": host["name"],
            "address": host["address"],
            "gpu": host["gpu"],
            "cpu": host["cpu"],
        },
        "distance_km": round(distance, 1) if distance is not None else None,
        "instructions": (
            "The authorized host must run its compatible streaming backend "
            "(for example Sunshine/Moonlight or Steam Link) and expose it at the address above."
        ),
    }


@app.post("/sessions/{session_id}/end")
def end_session(session_id: str):
    with db() as connection:
        session = connection.execute(
            "SELECT * FROM sessions WHERE id = ?", (session_id,)
        ).fetchone()
        if not session:
            raise HTTPException(status_code=404, detail="Session not found")
        connection.execute(
            "UPDATE sessions SET status = 'ended', ended_at = ? WHERE id = ?",
            (time.time(), session_id),
        )
        connection.execute(
            "UPDATE hosts SET available = 1 WHERE id = ?", (session["host_id"],)
        )
    return {"status": "ended"}


@app.get("/catalog/search")
async def search_catalog(
    q: str = Query(min_length=1, max_length=100),
    limit: int = Query(default=20, ge=1, le=100),
):
    try:
        async with httpx.AsyncClient(timeout=10) as client:
            response = await client.get(
                "https://store.steampowered.com/api/storesearch",
                params={"term": q, "l": "portuguese", "cc": "br"},
            )
    except httpx.RequestError as error:
        raise HTTPException(status_code=502, detail="Steam catalog unavailable") from error
    if response.status_code != 200:
        raise HTTPException(status_code=502, detail="Steam catalog unavailable")

    data = response.json()
    items = []
    for item in data.get("items", [])[:limit]:
        app_id = str(item["id"])
        items.append(
            {
                "appid": app_id,
                "name": item["name"],
                "store_url": f"https://store.steampowered.com/app/{app_id}/",
                "tiny_image": item.get("tiny_image"),
                "price": item.get("price"),
            }
        )
    return {"count": len(items), "items": items}
