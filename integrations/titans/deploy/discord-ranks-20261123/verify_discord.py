"""Read registered commands using existing secrets only inside the bot container."""
import asyncio
import json
import os
from pathlib import Path
import sys

import aiohttp
from rank_service import BotConfig, read_secret


async def verify():
    config = BotConfig.load(os.environ.get('BOT_CONFIG_FILE', '/app/config/bot.json'))
    token = read_secret(Path(os.environ.get('DISCORD_TOKEN_FILE', '/run/secrets/discord_token')), 20)
    async with aiohttp.ClientSession(timeout=aiohttp.ClientTimeout(total=15), trust_env=False) as session:
        url = f'https://discord.com/api/v10/applications/{config.application_id}/guilds/{config.guild_id}/commands'
        async with session.get(url, headers={'Authorization': f'Bot {token}'}, allow_redirects=False) as response:
            assert response.status == 200, f'Discord command listing returned {response.status}'
            commands = await response.json()
    ranks = next(command for command in commands if command['name'] == 'rang')
    choices = next(option['choices'] for option in ranks['options'] if option['name'] == 'rang')
    actual = {choice['value']: choice['name'] for choice in choices}
    if '--after' in sys.argv:
        from rank_command import RANKS
        assert actual == RANKS and len(actual) == 11 and actual['insiderplus'] == 'Insider+'
    print(json.dumps({
        'commands': {command['name']: command['id'] for command in commands},
        'rankChoices': actual,
        'verified': True,
    }))


asyncio.run(verify())
