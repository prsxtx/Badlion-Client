"""Offline command registration and permissions test using the deployed discord.py."""
import asyncio
from types import SimpleNamespace
from unittest.mock import AsyncMock

import discord
from discord import app_commands
import rank_command

EXPECTED = {
    'user': 'User', 'insider': 'Insider', 'mod': 'Mod', 'srmod': 'SrMod',
    'admin': 'Admin', 'twitch': 'Twitch', 'youtube': 'YouTube',
    'beta': 'Beta', 'vip': 'VIP', 'insiderplus': 'Insider+', 'owner': 'Owner',
}
GUILD = 123456789012345678


def interaction(guild=GUILD, permitted=True):
    return SimpleNamespace(
        guild_id=guild, guild=object(),
        permissions=SimpleNamespace(administrator=False, manage_guild=permitted),
        user=SimpleNamespace(id=234567890123456789),
        response=SimpleNamespace(send_message=AsyncMock(), defer=AsyncMock()),
        edit_original_response=AsyncMock(),
    )


async def verify():
    assert rank_command.RANKS == EXPECTED
    client = discord.Client(intents=discord.Intents.none())
    tree = app_commands.CommandTree(client)
    service = SimpleNamespace(minecraft_profile=AsyncMock(), grant=AsyncMock())
    command = rank_command.make_command(GUILD, service)
    payload = command.to_dict(tree)
    choices = next(o['choices'] for o in payload['options'] if o['name'] == 'rang')
    assert {c['value']: c['name'] for c in choices} == EXPECTED
    assert str(payload['default_member_permissions']) == str(discord.Permissions(manage_guild=True).value)
    assert command.guild_only is True
    for rank, label in EXPECTED.items():
        current = interaction()
        lookup = AsyncMock(return_value={'uuid': '12345678-1234-4234-8234-123456789abc', 'name': 'RankProbe'})
        grant = AsyncMock(return_value={'rankExpiresAt': None})
        await rank_command.handle_rank(current, guild_id=GUILD, mcname='RankProbe', rank=rank,
                                       dauer=None, lookup=lookup, grant=grant)
        assert grant.await_count == 1
        assert grant.call_args.args[0]['rank'] == rank
        assert f'Rang {label} dauerhaft' in current.edit_original_response.call_args.kwargs['content']
        current.response.defer.assert_awaited_once_with(ephemeral=True, thinking=True)
    for current in (interaction(permitted=False), interaction(guild=GUILD + 1)):
        lookup, grant = AsyncMock(), AsyncMock()
        await rank_command.handle_rank(current, guild_id=GUILD, mcname='RankProbe', rank='owner',
                                       dauer=None, lookup=lookup, grant=grant)
        assert lookup.await_count == grant.await_count == 0
        assert current.response.send_message.call_args.kwargs['ephemeral']
    print('BOT_RANKS_PASS 11 choices, Insider+ label, stable IDs, private replies and permission/guild checks')


asyncio.run(verify())
