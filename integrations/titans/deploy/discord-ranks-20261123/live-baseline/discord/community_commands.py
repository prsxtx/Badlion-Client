"""Additive discord.py commands for the existing Titans rank bot; no second bot login."""
import asyncio
import json
import re
import uuid
from pathlib import Path
from urllib.request import Request, urlopen
from urllib.parse import urlsplit

import discord
from discord import app_commands

def mark_ready():
    Path('/tmp/titans-community-ready').write_text('registered')

async def register(tree, *, config_path=None, start_heartbeat=True):
    config=json.loads(Path(config_path or Path(__file__).with_name('community-extension-config.json')).read_text())
    group=install(tree,config_path=config_path,start_heartbeat=start_heartbeat)
    await tree.client.http.upsert_guild_command(tree.client.application_id,int(config['guildId']),payload=group.to_dict(tree))
    if start_heartbeat:
        mark_ready()
    return group


def install(tree, *, config_path=None, start_heartbeat=True):
    config = json.loads(Path(config_path or Path(__file__).with_name('community-extension-config.json')).read_text())
    guild_id = int(config['guildId'])
    base = config['serviceUrl'].rstrip('/')
    if urlsplit(base).hostname not in {'cosmetics', '127.0.0.1', 'localhost'} or urlsplit(base).scheme != 'http':
        raise ValueError('Community administration requires the private service network')
    key_file = Path(config['adminKeyFile'])
    group = app_commands.Group(name='titans', description='Titans Community und Dienste verwalten',
                               guild_only=True, default_permissions=discord.Permissions(administrator=True))

    def json_request(url, body=None, key=None):
        headers = {'Accept': 'application/json'}
        if body is not None:
            headers['Content-Type'] = 'application/json'
        if key:
            headers['Authorization'] = 'Bearer ' + key
        request = Request(url, data=json.dumps(body).encode() if body is not None else None, headers=headers)
        with urlopen(request, timeout=8) as response:
            raw = response.read(65_537)
            if len(raw) > 65_536:
                raise ValueError('Response size limit')
            return json.loads(raw)

    async def admin(body):
        key = await asyncio.to_thread(key_file.read_text)
        if len(key.strip()) < 32:
            raise ValueError('Administrator key unavailable')
        return await asyncio.to_thread(json_request, base + '/v1/admin/community', body, key.strip())

    async def ready(interaction):
        if interaction.guild_id != guild_id or not interaction.permissions.administrator:
            await interaction.response.send_message('Nur fuer die Administration dieses Servers.', ephemeral=True)
            return False
        await interaction.response.defer(ephemeral=True)
        return True

    async def reply(interaction, text):
        await interaction.followup.send(text[:1900], ephemeral=True, allowed_mentions=discord.AllowedMentions.none())

    @group.command(name='meldungen', description='Offene Community-Config-Meldungen anzeigen')
    async def reports(interaction: discord.Interaction):
        if not await ready(interaction):
            return
        try:
            result = await admin({'action': 'reports'})
            rows = [f"{r['id']} | {r['code']} | {discord.utils.escape_markdown(r['reason'])[:180]}" for r in result['reports'][:8]]
            await reply(interaction, '\n'.join(rows) or 'Keine offenen Meldungen.')
        except Exception:
            await reply(interaction, 'Community-Dienst nicht erreichbar; keine Aenderung ausgefuehrt.')

    @group.command(name='meldung_erledigen', description='Eine bearbeitete Config-Meldung abschliessen')
    async def resolve(interaction: discord.Interaction, meldung_id: str):
        if not await ready(interaction):
            return
        try:
            if not re.fullmatch(r'[A-Za-z0-9_-]{12}', meldung_id):
                raise ValueError()
            await admin({'action': 'resolve', 'id': meldung_id, 'actor': str(interaction.user.id)})
            await reply(interaction, 'Meldung als erledigt markiert.')
        except Exception:
            await reply(interaction, 'Meldung nicht verfuegbar oder Dienst nicht erreichbar.')

    @group.command(name='autor_verifizieren', description='Einen Minecraft-Config-Autor verifizieren oder entfernen')
    async def verify(interaction: discord.Interaction, mcname: str, verifiziert: bool):
        if not await ready(interaction):
            return
        try:
            if not re.fullmatch(r'[A-Za-z0-9_]{1,16}', mcname):
                raise ValueError()
            profile = await asyncio.to_thread(json_request, 'https://api.mojang.com/users/profiles/minecraft/' + mcname)
            identity = str(uuid.UUID(profile['id']))
            await admin({'action': 'verify', 'uuid': identity, 'verified': verifiziert, 'actor': str(interaction.user.id)})
            await reply(interaction, f"Autor {discord.utils.escape_markdown(profile['name'])}: Verifizierung {'aktiv' if verifiziert else 'entfernt'}.")
        except Exception:
            await reply(interaction, 'Minecraft-Konto oder Dienst nicht erreichbar; keine Verifizierung bestaetigt.')

    @group.command(name='rangauslaeufe', description='Die naechsten zeitlich begrenzten Rangzuweisungen anzeigen')
    async def expiries(interaction: discord.Interaction):
        if not await ready(interaction):
            return
        try:
            result = await admin({'action': 'rankExpiries'})
            rows = [f"{discord.utils.escape_markdown(r['name'])}: {r['rank']} bis <t:{r['expiresAt']//1000}:f>" for r in result['entries'][:15]]
            await reply(interaction, '\n'.join(rows) or 'Keine auslaufenden Raenge.')
        except Exception:
            await reply(interaction, 'Rangdienst nicht erreichbar.')

    @group.command(name='dienststatus', description='Cosmetic-Dienst und Bot-Heartbeat pruefen')
    async def services(interaction: discord.Interaction):
        if not await ready(interaction):
            return
        try:
            result = await admin({'action': 'services'})
            await reply(interaction, f"Cosmetics: {result['cosmetics']} | Bot-Heartbeat: {result['bot']}")
        except Exception:
            await reply(interaction, 'Cosmetic-Dienst nicht erreichbar; dieser Discord-Bot antwortet.')

    guild = discord.Object(id=guild_id)
    existing = tree.get_command('titans', guild=guild)
    if existing is not None:
        if not isinstance(existing, app_commands.Group):
            raise ValueError('Existing /titans command is not a command group')
        for command in list(group.commands):
            if existing.get_command(command.name) is not None:
                raise ValueError('Existing Titans administration command name is already used')
            group.remove_command(command.name)
            existing.add_command(command)
        group = existing
    else:
        tree.add_command(group, guild=guild)
    if start_heartbeat:
        Path('/tmp/titans-community-ready').unlink(missing_ok=True)
        async def heartbeat():
            while not tree.client.is_closed():
                try:
                    await admin({'action': 'botHeartbeat'})
                except Exception:
                    pass  # Existing service monitoring handles outage notifications.
                await asyncio.sleep(30)
        tree.client._titans_community_heartbeat = asyncio.create_task(heartbeat())
    return group
