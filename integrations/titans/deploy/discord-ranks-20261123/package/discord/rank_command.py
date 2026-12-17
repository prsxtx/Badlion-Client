"""/rang: guild restriction and permissions are checked on every invocation."""

import logging
import re

import discord
from discord import app_commands

from rank_service import RankCommandError

LOG = logging.getLogger("titans.rank_bot")
RANKS = {"user": "User", "insider": "Insider", "mod": "Mod", "srmod": "SrMod",
         "admin": "Admin", "twitch": "Twitch", "youtube": "YouTube",
         "beta": "Beta", "vip": "VIP", "insiderplus": "Insider+", "owner": "Owner"}


def duration(value: str | None) -> int | None:
    if value is None or not value.strip():
        return None
    match = re.fullmatch(r"([0-9]{1,7})\s*(m|h|d|t|w)", value.strip(), flags=re.IGNORECASE)
    if not match:
        raise RankCommandError("Dauer bitte als 30m, 12h, 7d oder 2w angeben. Ohne Dauer bleibt der Rang dauerhaft.")
    seconds = int(match[1]) * {"m": 60, "h": 3600, "d": 86400, "t": 86400, "w": 604800}[match[2].lower()]
    if not 60 <= seconds <= 10 * 366 * 86400:
        raise RankCommandError("Die Dauer muss zwischen einer Minute und zehn Jahren liegen.")
    return seconds


def permitted(interaction: discord.Interaction, guild_id: int) -> bool:
    permissions = interaction.permissions
    return (interaction.guild_id == guild_id and interaction.guild is not None
            and (permissions.administrator or permissions.manage_guild))


async def handle_rank(interaction, *, guild_id: int, mcname: str, rank: str,
                      dauer: str | None, lookup, grant):
    if not permitted(interaction, guild_id):
        await interaction.response.send_message(
            "Dafür brauchst du auf dem eingerichteten Discord-Server die Berechtigung „Server verwalten“.",
            ephemeral=True, allowed_mentions=discord.AllowedMentions.none(),
        )
        return
    await interaction.response.defer(ephemeral=True, thinking=True)
    try:
        if rank not in RANKS:
            raise RankCommandError("Unbekannter Rang.")
        seconds = duration(dauer)
        if rank == "user" and seconds is not None:
            raise RankCommandError("User ist der Standardrang; dafür ist keine Dauer erforderlich.")
        profile = await lookup(mcname)
        result = await grant({**profile, "rank": rank, "durationSeconds": seconds,
                              "actor": str(interaction.user.id)})
        expiry = result["rankExpiresAt"]
        until = "dauerhaft" if expiry is None else f"bis <t:{expiry // 1000}:F>"
        message = (f"{profile['name']}: Rang {RANKS[rank]} {until}. "
                   "Sichtbar bei bestätigten Titans-Nutzern, Aktualisierung nach wenigen Sekunden.")
    except RankCommandError as error:
        message = str(error)
    except Exception:
        LOG.warning("Rank command could not complete; no service details or credentials were logged")
        message = "Rang konnte nicht geändert werden. Dienst oder Kontosuche prüfen."
    await interaction.edit_original_response(content=message, allowed_mentions=discord.AllowedMentions.none())


def make_command(guild_id: int, service) -> app_commands.Command:
    @app_commands.command(name="rang", description="Vergibt einen Titans-Client-Rang an ein Minecraft-Konto.")
    @app_commands.guild_only()
    @app_commands.default_permissions(manage_guild=True)
    @app_commands.describe(mcname="Java-Minecraft-Spielername", rang="User setzt auf den Standard zurück.",
                           dauer="Optional: 30m, 12h, 7d, 2w. Ohne Angabe dauerhaft.")
    @app_commands.choices(rang=[app_commands.Choice(name=label, value=value) for value, label in RANKS.items()])
    async def command(interaction: discord.Interaction, mcname: app_commands.Range[str, 1, 16],
                      rang: app_commands.Choice[str], dauer: app_commands.Range[str, 1, 20] | None = None):
        await handle_rank(interaction, guild_id=guild_id, mcname=mcname, rank=rang.value, dauer=dauer,
                          lookup=service.minecraft_profile, grant=service.grant)

    return command
