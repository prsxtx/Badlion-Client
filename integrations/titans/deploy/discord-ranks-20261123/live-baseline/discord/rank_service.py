"""The rank bot's bounded HTTP calls; credentials never reach Minecraft clients."""

import asyncio
import json
import re
from dataclasses import dataclass
from pathlib import Path
from urllib.parse import urlsplit
from uuid import UUID

import aiohttp

NAME = re.compile(r"[A-Za-z0-9_]{1,16}")


class RankCommandError(Exception):
    """Only these deliberately written messages may be returned to Discord."""


@dataclass(frozen=True)
class BotConfig:
    application_id: int
    guild_id: int
    backend_url: str
    monitor_channel_id: int = 0
    public_url: str = 'https://169.58.79.130'

    @classmethod
    def load(cls, path: str | Path):
        raw = json.loads(Path(path).read_text(encoding="utf-8"))
        ids = [raw.get("applicationId"), raw.get("guildId")]
        if not all(isinstance(value, str) and re.fullmatch(r"[0-9]{17,22}", value) for value in ids):
            raise ValueError("Configure applicationId and guildId in bot.json")
        root = raw.get("backendUrl", "http://cosmetics:8080")
        if not isinstance(root, str):
            raise ValueError("Invalid internal rank-service URL")
        url = urlsplit(root)
        if (not url.hostname or url.username is not None or url.password is not None
                or url.query or url.fragment or url.path not in ("", "/")
                or not (url.scheme == "https" or url.scheme == "http"
                        and url.hostname in ("cosmetics", "localhost", "127.0.0.1", "::1"))):
            raise ValueError("Invalid internal rank-service URL")
        _ = url.port  # Reject invalid ports before any request is attempted.
        channel = raw.get('monitorChannelId', '')
        if channel and (not isinstance(channel, str) or not re.fullmatch(r'[0-9]{17,22}', channel)):
            raise ValueError('Invalid monitoring channel ID')
        public = raw.get('publicUrl', 'https://169.58.79.130')
        public_parts = urlsplit(public)
        if public_parts.scheme != 'https' or not public_parts.hostname or public_parts.username or public_parts.password or public_parts.query or public_parts.fragment or public_parts.path not in ('', '/'):
            raise ValueError('Invalid public health URL')
        return cls(int(ids[0]), int(ids[1]), root.rstrip("/"), int(channel) if channel else 0, public.rstrip('/'))


def read_secret(path: str | Path, minimum: int) -> str:
    value = Path(path).read_text(encoding="utf-8").strip()
    if len(value) < minimum or "\n" in value or "\r" in value:
        raise ValueError("Required bot secret is missing or invalid")
    return value


async def bounded_json(response: aiohttp.ClientResponse) -> dict:
    raw = bytearray()
    async for chunk in response.content.iter_chunked(4096):
        raw.extend(chunk)
        if len(raw) > 8192:
            raise ValueError("Oversized service response")
    result = json.loads(raw)
    if not isinstance(result, dict):
        raise ValueError("Invalid service response")
    return result


class RankService:
    def __init__(self, session: aiohttp.ClientSession, backend_url: str, admin_key: str):
        self.session = session
        self.backend_url = backend_url
        self._admin_key = admin_key

    async def minecraft_profile(self, name: str) -> dict:
        if not isinstance(name, str) or not NAME.fullmatch(name):
            raise RankCommandError("Ungültiger Minecraft-Spielername.")
        try:
            async with self.session.get(
                f"https://api.minecraftservices.com/minecraft/profile/lookup/name/{name}",
                timeout=aiohttp.ClientTimeout(total=8), allow_redirects=False,
            ) as response:
                if response.status in (204, 404):
                    raise RankCommandError("Dieses Java-Minecraft-Konto wurde nicht gefunden.")
                if response.status != 200:
                    raise RankCommandError("Die Minecraft-Kontosuche ist gerade nicht erreichbar.")
                profile = await bounded_json(response)
                identifier, canonical = profile.get("id"), profile.get("name")
                if (not isinstance(identifier, str) or not re.fullmatch(r"[a-fA-F0-9]{32}", identifier)
                        or not isinstance(canonical, str) or not NAME.fullmatch(canonical)
                        or canonical.lower() != name.lower()):
                    raise RankCommandError("Die Minecraft-Identität konnte nicht bestätigt werden.")
                return {"uuid": str(UUID(identifier)), "name": canonical}
        except RankCommandError:
            raise
        except (aiohttp.ClientError, asyncio.TimeoutError, ValueError, UnicodeError):
            raise RankCommandError("Die Minecraft-Kontosuche ist gerade nicht erreichbar.") from None

    async def grant(self, payload: dict) -> dict:
        try:
            async with self.session.put(
                f"{self.backend_url}/v1/admin/rank", json=payload,
                headers={"Authorization": f"Bearer {self._admin_key}"},
                timeout=aiohttp.ClientTimeout(total=10), allow_redirects=False,
            ) as response:
                if response.status != 200:
                    raise RankCommandError("Der Rangdienst hat die Änderung abgelehnt. Konfiguration und Dienst prüfen.")
                result = await bounded_json(response)
                expiry = result.get("rankExpiresAt")
                if (result.get("uuid") != payload["uuid"] or result.get("rank") != payload["rank"]
                        or "rankExpiresAt" not in result
                        or expiry is not None and (type(expiry) is not int or expiry <= 0)):
                    raise ValueError("Invalid rank-service confirmation")
                return result
        except RankCommandError:
            raise
        except (aiohttp.ClientError, asyncio.TimeoutError, ValueError, UnicodeError):
            raise RankCommandError("Der Rangdienst ist gerade nicht erreichbar. Bitte später erneut versuchen.") from None
