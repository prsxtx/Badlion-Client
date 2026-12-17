const PROFILE_ORIGIN = 'https://169.58.79.130';

const discordTime = timestamp => `<t:${Math.floor(timestamp / 1000)}:F>`;
const escape = text => text.replace(/([\\`*_~|>\[\]])/g, '\\$1');

export function bacNotice(event, privateLog) {
  const ban = event.action === 'ban';
  const expires = event.permanent ? 'Dauerhaft' : discordTime(event.expiresAt);
  const profile = `https://namemc.com/profile/${encodeURIComponent(event.name)}`;
  const hardware = privateLog && event.machine
    ? `${event.machine.platform} · ${event.machine.architecture} · ${event.machine.cores} logische Kerne`
    : 'Keine verifizierte BAC-Installation erfasst';
  const fields = [
    { name: 'Minecraft', value: event.name, inline: true },
    { name: 'Zeitpunkt', value: discordTime(event.at), inline: true },
    { name: ban ? 'Ablauf' : 'Ursprünglicher Ablauf', value: expires, inline: true },
    { name: 'Fall-ID', value: `\`${event.caseId}\`` },
  ];
  if (privateLog) {
    fields.splice(2, 0, { name: 'PC-Übersicht', value: hardware },
      { name: 'Gerätesperre', value: event.devices ? `${event.devices} bekannte Installationen` : 'Keine bekannte Installation', inline: true });
    if (ban && event.reason) fields.splice(1, 0, { name: 'Grund', value: escape(event.reason).slice(0, 900) });
  }
  return {
    allowed_mentions: { parse: [] },
    embeds: [{
      title: ban ? 'BAC · Spieler gesperrt' : 'BAC · Sperre aufgehoben',
      color: ban ? 0xed4245 : 0x57f287,
      thumbnail: { url: `https://mc-heads.net/avatar/${event.uuid}/128` },
      fields, timestamp: new Date(event.at).toISOString(),
      footer: { text: 'Badlion Anti-Cheat · Moderation' },
    }],
    components: [{ type: 1, components: [
      { type: 2, style: 5, label: 'Minecraft-Profil', url: profile },
      { type: 2, style: 5, label: 'BAC-Fall im Dashboard', url: `${PROFILE_ORIGIN}/v1/bac/staff/#case=${event.caseId}` },
    ] }],
  };
}
