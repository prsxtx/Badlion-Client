from premium_commands import register as register_premium_commands
from community_commands import register as register_community_commands
"""Titans Development's optional discord.py rank bot."""

import asyncio
import logging
import os
import json
import time
from pathlib import Path

import aiohttp
import discord
from discord import app_commands

from rank_command import make_command
from rank_service import BotConfig, RankService, read_secret

LOG = logging.getLogger("titans.rank_bot")


class RankBot(discord.Client):
    def __init__(self, config: BotConfig, admin_key: str):
        intents = discord.Intents.none()
        intents.guilds = True
        super().__init__(intents=intents, application_id=config.application_id,
                         allowed_mentions=discord.AllowedMentions.none())
        self.config = config
        self._admin_key = admin_key
        self.service_session = None
        self.heartbeat_task = None
        self.tree = app_commands.CommandTree(self)
        self.tree.on_error = self.command_error

    async def setup_hook(self):
        application = await self.application_info()
        if application.id != self.config.application_id:
            raise ValueError("Configured application does not match the bot token")
        self.service_session = aiohttp.ClientSession(timeout=aiohttp.ClientTimeout(total=10), trust_env=False)
        service = RankService(self.service_session, self.config.backend_url, self._admin_key)
        command = make_command(self.config.guild_id, service)
        self.tree.add_command(command, guild=discord.Object(id=self.config.guild_id))
        # A single-command POST preserves other commands. CommandTree.sync bulk-overwrites the guild.
        # This HTTP method is covered by our tests against pinned discord.py 2.7.1.
        await self.http.upsert_guild_command(self.config.application_id, self.config.guild_id,
                                             payload=command.to_dict(self.tree))
        await register_community_commands(self.tree)
        await register_premium_commands(self.tree)
        if self.config.monitor_channel_id:
            self.heartbeat_task = asyncio.create_task(self.heartbeat())

    async def heartbeat(self):
        directory = Path(os.environ.get('MONITOR_DIR', '/app/monitor'))
        directory.mkdir(parents=True, exist_ok=True)
        while True:
            try:
                temporary = directory / 'heartbeat.tmp'
                temporary.write_text(json.dumps({'ready': self.is_ready(), 'at': time.time()}))
                temporary.replace(directory / 'heartbeat.json')
            except OSError:
                LOG.warning('Could not write rank-bot monitoring heartbeat')
            await asyncio.sleep(10)

    async def on_ready(self):
        LOG.info("Titans rank bot ready; guild command /rang registered (discord.py)")

    async def command_error(self, interaction, error):
        LOG.warning("Could not complete rank command reply")
        message = "Der Befehl konnte nicht ausgeführt werden. Bitte erneut versuchen."
        try:
            if interaction.response.is_done():
                await interaction.followup.send(message, ephemeral=True, allowed_mentions=discord.AllowedMentions.none())
            else:
                await interaction.response.send_message(message, ephemeral=True, allowed_mentions=discord.AllowedMentions.none())
        except discord.HTTPException:
            LOG.warning("Discord reply unavailable")

    async def on_error(self, event_method, *args, **kwargs):
        LOG.warning("Discord event failed; event details were not logged")

    async def close(self):
        if self.heartbeat_task is not None:
            self.heartbeat_task.cancel()
            await asyncio.gather(self.heartbeat_task, return_exceptions=True)
            self.heartbeat_task = None
        if self.service_session is not None:
            await self.service_session.close()
        await super().close()


async def main():
    config = BotConfig.load(os.environ.get("BOT_CONFIG_FILE", "/app/config/bot.json"))
    token = read_secret(Path(os.environ.get("DISCORD_TOKEN_FILE", "/run/secrets/discord_token")), 20)
    key = read_secret(Path(os.environ.get("RANK_ADMIN_KEY_FILE", "/run/secrets/rank_admin_key")), 32)
    async with RankBot(config, key) as client:
        await client.start(token)


if __name__ == "__main__":
    logging.basicConfig(level=logging.WARNING, format="%(levelname)s %(name)s: %(message)s")
    LOG.setLevel(logging.INFO)
    try:
        asyncio.run(main())
    except KeyboardInterrupt:
        pass
    except Exception:
        LOG.error("Titans rank bot startup failed. Check local configuration and secret files.")
        raise SystemExit(1) from None
