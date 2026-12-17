"""Additive premium inventory/poll administration for the existing verified guild bot."""
import asyncio
import json
import re
from pathlib import Path
from urllib.request import Request, urlopen
from urllib.parse import urlsplit
import discord
from discord import app_commands


def request_json(url, body=None, key=None):
    headers={'Accept':'application/json'}
    if body is not None:
        headers['Content-Type']='application/json'
    if key:
        headers['Authorization']='Bearer '+key
    request=Request(url,data=json.dumps(body).encode() if body is not None else None,headers=headers)
    with urlopen(request,timeout=8) as response:
        raw=response.read(65537)
        if len(raw)>65536:
            raise ValueError('Response too large')
        return json.loads(raw)


def install(tree,config_path=None):
    config=json.loads(Path(config_path or Path(__file__).with_name('community-extension-config.json')).read_text())
    base=config['serviceUrl'].rstrip('/')
    if urlsplit(base).hostname not in {'cosmetics','127.0.0.1','localhost'} or urlsplit(base).scheme!='http':
        raise ValueError('Premium administration requires the private service network')
    guild_id=int(config['guildId'])
    group=app_commands.Group(name='premium',description='Titans Premium verwalten',guild_only=True,default_permissions=discord.Permissions(administrator=True))

    async def ready(interaction):
        if interaction.guild_id!=guild_id or not interaction.permissions.administrator:
            await interaction.response.send_message('Nur fuer die Administration dieses Servers.',ephemeral=True)
            return False
        await interaction.response.defer(ephemeral=True)
        return True

    async def reply(interaction,message):
        await interaction.followup.send(message[:1800],ephemeral=True,allowed_mentions=discord.AllowedMentions.none())

    async def admin(body):
        key=await asyncio.to_thread(Path(config['adminKeyFile']).read_text)
        if len(key.strip())<32:
            raise ValueError('Administrator key unavailable')
        return await asyncio.to_thread(request_json,base+'/v1/admin/premium',body,key.strip())

    @group.command(name='geben',description='Design, Premium-Zeit oder ein verschenkbares Ticket vergeben')
    @app_commands.choices(design=[app_commands.Choice(name=n,value=n) for n in ['royal','eclipse','verdant','astral','premium_30d']])
    async def give(interaction:discord.Interaction,mcname:str,design:app_commands.Choice[str],geschenkticket:bool=False,anzahl:app_commands.Range[int,1,100]=1):
        if not await ready(interaction):
            return
        try:
            if not re.fullmatch(r'[A-Za-z0-9_]{1,16}',mcname):
                raise ValueError('Invalid player')
            profile=await asyncio.to_thread(request_json,'https://api.mojang.com/users/profiles/minecraft/'+mcname)
            raw=profile.get('id','')
            if not re.fullmatch(r'[a-fA-F0-9]{32}',raw):
                raise ValueError('Invalid identity')
            import uuid
            await admin({'action':'grant','uuid':str(uuid.UUID(raw)),'item':design.value,'quantity':anzahl,'giftable':geschenkticket})
            await reply(interaction,'Premium-Zuweisung gespeichert. Bei Geschenktickets kann der Spieler im Client einen Freund auswaehlen.')
        except Exception:
            await reply(interaction,'Zuweisung konnte nicht bestaetigt werden. Namen, Dienst und Inventar pruefen; nicht blind erneut ausfuehren.')

    @group.command(name='abstimmung',description='Eine Premium-Abstimmung erstellen; Optionen mit | trennen')
    async def poll(interaction:discord.Interaction,titel:str,optionen:str,stunden:app_commands.Range[int,1,720]=168):
        if not await ready(interaction):
            return
        try:
            options=[part.strip() for part in optionen.split('|')]
            if not 2<=len(options)<=6 or len(titel)>100 or any(not x or len(x)>40 for x in options):
                raise ValueError('Invalid poll')
            result=await admin({'action':'poll','title':titel,'options':options,'hours':stunden})
            await reply(interaction,'Abstimmung erstellt: '+result['id'])
        except Exception:
            await reply(interaction,'Abstimmung konnte nicht erstellt werden. Zwei bis sechs Optionen mit | trennen.')

    guild=discord.Object(id=guild_id)
    if tree.get_command('premium',guild=guild) is not None:
        raise ValueError('Existing /premium command must not be overwritten')
    tree.add_command(group,guild=guild)
    return group,config


async def register(tree,*,config_path=None):
    Path('/tmp/titans-premium-ready').unlink(missing_ok=True)
    group,config=install(tree,config_path)
    await tree.client.http.upsert_guild_command(tree.client.application_id,int(config['guildId']),payload=group.to_dict(tree))
    Path('/tmp/titans-premium-ready').write_text('registered')
    return group
