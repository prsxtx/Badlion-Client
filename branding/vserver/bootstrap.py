"""Provision Badlion's static HTTPS feed and a key-only upload account."""

import argparse
import getpass
import hashlib
import json
from pathlib import Path, PurePosixPath
import re
import runpy
import shlex
import stat
import sys
import time
import urllib.error
import urllib.request

import paramiko


HOST = "169.58.79.130"
HTTPS = f"https://{HOST}"
USER = "badlion-release"
AUTHORIZED = "/etc/ssh/badlion-release.authorized_keys"
SSHD_DROPIN = "/etc/ssh/sshd_config.d/90-badlion-release.conf"
MARKER = "# Badlion update channel"


def status(directory, state, **details):
    temporary = directory / "status.tmp"
    temporary.write_text(json.dumps({"state": state, **details}), encoding="utf-8")
    temporary.replace(directory / "status.json")


def command(client, script, *, check=True):
    stdin, stdout, stderr = client.exec_command(script, timeout=60)
    stdin.close()
    output = stdout.read(128_001)
    diagnostic = stderr.read(128_001)
    code = stdout.channel.recv_exit_status()
    if len(output) > 128_000 or len(diagnostic) > 128_000:
        raise RuntimeError("SSH-Ausgabe überschreitet das erwartete Limit.")
    if check and code:
        raise RuntimeError(f"Server-Schritt fehlgeschlagen (Exit {code}).")
    return code, output.decode("utf-8", errors="replace").strip()


def client_for_host():
    client = paramiko.SSHClient()
    client.load_host_keys(str(Path.home() / ".ssh" / "known_hosts"))
    client.set_missing_host_key_policy(paramiko.RejectPolicy())
    return client


def read_https(relative):
    try:
        with urllib.request.urlopen(HTTPS + relative, timeout=15) as response:
            return response.read(16 * 1024 * 1024 + 1)
    except urllib.error.HTTPError as error:
        raise RuntimeError(f"HTTPS {relative}: {error.code}, {error.headers.get('Content-Type', 'kein Content-Type')}.") from error


def host_mount(path, mounts):
    target = PurePosixPath(path)
    matches = []
    for mount in mounts:
        destination = PurePosixPath(mount["Destination"])
        if target.is_relative_to(destination):
            matches.append((len(destination.parts), PurePosixPath(mount["Source"]) / target.relative_to(destination)))
    if not matches:
        raise RuntimeError(f"Kein dauerhafter Mount für {path} gefunden.")
    return str(max(matches, key=lambda match: match[0])[1])


def discover_caddy(client):
    if command(client, "systemctl is-active --quiet caddy && command -v caddy", check=False)[0] == 0:
        _, start = command(client, "systemctl show --property=ExecStart --value caddy")
        if "--config /etc/caddy/Caddyfile" not in start:
            raise RuntimeError("Caddy verwendet einen abweichenden Startpfad.")
        return {
            "prefix": "", "config": "/etc/caddy/Caddyfile", "host_config": "/etc/caddy/Caddyfile",
            "data": "/srv/badlion-updates", "host_data": "/srv/badlion-updates",
            "reload": "systemctl reload caddy", "container": None,
        }

    _, containers = command(client, "docker ps --format '{{.ID}} {{.Image}} {{.Names}}'")
    ids = [fields[0] for line in containers.splitlines() if
           (fields := line.split()) and len(fields) == 3
           and any("caddy" in value.lower() for value in fields[1:])
           and re.fullmatch(r"[a-f0-9]{12,64}", fields[0])]
    if len(ids) != 1:
        raise RuntimeError("Der aktive Caddy-Container ist nicht eindeutig.")
    container = ids[0]
    _, args_json = command(client, f"docker inspect --format '{{{{json .Args}}}}' {container}")
    args = json.loads(args_json)
    if "--resume" in args or "--config" not in args or args.index("--config") + 1 >= len(args):
        raise RuntimeError("Der Container lädt keinen eindeutig erkennbaren Caddyfile.")
    config = args[args.index("--config") + 1]
    if config != "/etc/caddy/Caddyfile":
        raise RuntimeError("Der Container verwendet einen abweichenden Caddyfile-Pfad.")
    _, mounts_json = command(client, f"docker inspect --format '{{{{json .Mounts}}}}' {container}")
    mounts = json.loads(mounts_json)
    data = "/data/badlion-updates"
    return {
        "prefix": f"docker exec {container} ", "config": config,
        "host_config": host_mount(config, mounts), "data": data,
        "host_data": host_mount(data, mounts), "container": container,
        "reload": f"docker exec {container} caddy reload --config {config} --adapter caddyfile",
    }


def site_lines(source):
    depth = 0
    candidates = []
    imports = []
    for number, line in enumerate(source.splitlines(), 1):
        # Quoted values and Caddy placeholders do not open config blocks.
        code = re.sub(r'"(?:\\.|[^"\\])*"|\{[^{}\s]+\}', "", line)
        code = code.split("#", 1)[0].strip()
        raw = line.split("#", 1)[0].strip()
        if depth == 0:
            if code.startswith("import "):
                imports.append(number)
            elif raw and raw not in {"{", "}"} and not raw.startswith("("):
                header = raw.removesuffix("{").strip()
                if code.endswith("{") or (not candidates and not imports and " " not in header):
                    candidates.append((number, header))
        depth += code.count("{") - code.count("}")
    return candidates, imports


def update_caddyfile(source, public, line_override=None):
    if MARKER in source or "/badlion/" in source:
        raise RuntimeError("Im Caddyfile ist bereits ein Badlion-Pfad definiert.")
    candidates, _ = site_lines(source)
    host = re.compile(rf"(?:https://)?{re.escape(HOST)}(?::443)?$")
    exact = [line for line, address in candidates if any(host.fullmatch(item) for item in re.split(r"[,\s]+", address))]
    https_sites = [line for line, address in candidates if not (
        address.startswith("http://") or address == ":80" or address.endswith(":80")
    )]
    matches = exact or https_sites
    if line_override is not None:
        matches = [line_override] if any(line == line_override for line, _ in candidates) else []
    if len(matches) != 1:
        raise RuntimeError("Der HTTPS-Siteblock für den Titans-Endpunkt ist nicht eindeutig.")
    route = (
        f"\t{MARKER}\n"
        "\thandle_path /badlion/* {\n"
        f"\t\troot * {public}\n"
        '\t\theader Cache-Control "no-cache"\n'
        "\t\tfile_server\n"
        "\t}\n"
    )
    lines = source.splitlines(keepends=True)
    line = matches[0]
    return "".join(lines[:line]) + route + "".join(lines[line:])


def upload_text(sftp, remote, data):
    with sftp.open(remote, "x+b") as file:
        sftp.chmod(remote, 0o600)
        file.write(data)


def replace_contents(sftp, remote, data):
    # A Docker file bind mount must retain its inode.
    with sftp.open(remote, "wb") as file:
        file.write(data)


def release_files(public):
    envelope = (public / "mods.json").read_bytes()
    bundles = json.loads(json.loads(envelope)["payload"])["bundles"]
    assets = {}
    for bundle in bundles:
        checksum = bundle["sha256"]
        if not re.fullmatch(r"[a-f0-9]{64}", checksum):
            raise RuntimeError("Ungültiger Paketname im lokalen Release.")
        file = public / "bundles" / (checksum + ".mrpack")
        data = file.read_bytes()
        if len(data) != bundle["size"] or hashlib.sha256(data).hexdigest() != checksum:
            raise RuntimeError("Ein lokales Release-Paket ist beschädigt.")
        assets[file.name] = file
    if not assets:
        raise RuntimeError("Der lokale Release enthält keine Pakete.")
    return envelope, assets


def prepare_upload_account(client, sftp, directory, identity):
    target = shlex.quote(directory)
    public_key = identity.with_suffix(".pub").read_text(encoding="ascii").strip()
    if not re.fullmatch(r"ssh-ed25519 [A-Za-z0-9+/=]+(?: [^ \r\n]+)?", public_key):
        raise RuntimeError("Der öffentliche Upload-Schlüssel ist ungültig.")
    settings = (
        f"Match User {USER}\n"
        f"    ChrootDirectory {directory}\n"
        f"    AuthorizedKeysFile {AUTHORIZED}\n"
        "    AuthenticationMethods publickey\n"
        "    PasswordAuthentication no\n"
        "    KbdInteractiveAuthentication no\n"
        "    PermitTTY no\n"
        "    DisableForwarding yes\n"
        "    ForceCommand internal-sftp -d /public\n"
        "Match all\n"
    ).encode()
    if not re.fullmatch(r"/[a-zA-Z0-9_/.-]+", directory):
        raise RuntimeError("Der Release-Pfad kann nicht sicher für SFTP verwendet werden.")
    command(client, "command -v sshd >/dev/null && command -v useradd >/dev/null && test -d /etc/ssh/sshd_config.d")
    ssh_service = "ssh" if command(client, "systemctl is-active --quiet ssh", check=False)[0] == 0 else "sshd"
    command(client, f"systemctl is-active --quiet {ssh_service}")
    key_contents = f"restrict {public_key}\n".encode()

    def verify_account():
        _, effective = command(client, f"sshd -T -C user={USER},host=localhost,addr=127.0.0.1")
        if f"chrootdirectory {directory}" not in effective.splitlines() or "forcecommand internal-sftp -d /public" not in effective.splitlines():
            raise RuntimeError("Die isolierte SFTP-Konfiguration ist nicht aktiv.")
        with upload_connection(identity) as uploader, uploader.open_sftp() as uploaded:
            if uploaded.normalize(".") != "/public":
                raise RuntimeError("Der SFTP-Upload ist nicht im öffentlichen Release-Ordner.")

    if command(client, f"getent passwd {USER} >/dev/null", check=False)[0] == 0:
        with sftp.open(SSHD_DROPIN, "rb") as existing, sftp.open(AUTHORIZED, "rb") as keys:
            if existing.read(len(settings) + 1) != settings or keys.read(len(key_contents) + 1) != key_contents:
                raise RuntimeError("Der vorhandene Upload-Account gehört zu einer anderen Einrichtung.")
        verify_account()
        return

    command(client, f"test ! -e {SSHD_DROPIN} && test ! -e {AUTHORIZED} && test ! -e {target}")
    created_user = False
    try:
        command(client, f"install -d -o root -g root -m 0755 {target}")
        command(client, f"useradd --system --user-group --home-dir /public --shell /usr/sbin/nologin {USER}")
        created_user = True
        command(client, f"install -d -o {USER} -g {USER} -m 0755 {target}/public")
        upload_text(sftp, AUTHORIZED, key_contents)
        command(client, f"chmod 0644 {AUTHORIZED}")
        upload_text(sftp, SSHD_DROPIN, settings)
        command(client, "sshd -t")
        command(client, f"systemctl reload {ssh_service}")
        verify_account()
    except Exception:
        command(client, f"rm -f -- {SSHD_DROPIN} {AUTHORIZED}", check=False)
        command(client, f"sshd -t && systemctl reload {ssh_service}", check=False)
        if created_user:
            command(client, f"userdel {USER}", check=False)
        command(client, f"rmdir -- {target}/public {target}", check=False)
        raise


def upload_connection(identity):
    uploader = client_for_host()
    try:
        uploader.connect(HOST, username=USER, key_filename=str(identity),
                         allow_agent=False, look_for_keys=False, timeout=15, auth_timeout=15)
        return uploader
    except Exception:
        uploader.close()
        raise


def put_initial_release(identity, envelope, files):
    with upload_connection(identity) as uploader, uploader.open_sftp() as sftp:
        try:
            sftp.mkdir("/public/bundles", mode=0o755)
        except OSError:
            if not stat.S_ISDIR(sftp.lstat("/public/bundles").st_mode):
                raise
        for name, local in files.items():
            remote = "/public/bundles/" + name
            sftp.put(str(local), remote, confirm=True)
            sftp.chmod(remote, 0o644)
        try:
            with sftp.open("/public/mods.json", "rb") as existing:
                if existing.read(len(envelope) + 1) != envelope:
                    raise RuntimeError("Auf dem Server liegt bereits ein anderer Release.")
        except FileNotFoundError:
            upload_text(sftp, "/public/mods.json.next", envelope)
            sftp.chmod("/public/mods.json.next", 0o644)
            sftp.rename("/public/mods.json.next", "/public/mods.json")


def deploy(client, args):
    status(args.status_dir, "inspecting")
    before = json.loads(read_https("/health"))
    if not isinstance(before.get("version"), int):
        raise RuntimeError("Der Titans-Health-Endpunkt antwortet unerwartet.")
    caddy = discover_caddy(client)
    envelope, files = release_files(args.public)
    with client.open_sftp() as sftp:
        with sftp.open(caddy["host_config"], "rb") as source:
            original = source.read(262_145)
        if len(original) > 262_144:
            raise RuntimeError("Der Caddyfile ist größer als erwartet.")
        source = original.decode("utf-8")
        site_candidates, imports = site_lines(source)
        addresses = [{"line": line, "address": address} for line, address in site_candidates
                     if re.fullmatch(r"[A-Za-z0-9.:/{},* _$-]{1,200}", address)]
        args.discovery = {"sites": addresses, "importLines": imports, "docker": bool(caddy["container"])}
        configured_site = getattr(args, "site_line", None)
        if configured_site:
            _, site_environment = command(client, f"{caddy['prefix']}printenv COSMETICS_HOST", check=False)
            args.discovery["cosmeticsSiteMatchesIp"] = bool(
                re.fullmatch(rf"(?:https://)?{re.escape(HOST)}(?::443)?", site_environment)
            )
            next_site = next((line for line, _ in site_candidates if line > configured_site), None)
            args.discovery["siteDirectives"] = [
                [number, directive.group(1), directive.group(2) or ""]
                for number, line in enumerate(source.splitlines()[configured_site:next_site], configured_site + 1)
                if (directive := re.match(r"\s*([a-z_][a-z0-9_]*)(?:\s+(/[A-Za-z0-9_.*/-]+))?", line))
            ]
        if caddy["container"]:
            _, remote_hash = command(client, f"{caddy['prefix']}sha256sum {caddy['config']}")
            if remote_hash.split()[0] != hashlib.sha256(original).hexdigest():
                raise RuntimeError("Der Caddyfile im Container weicht von seiner Host-Datei ab.")
        amended = update_caddyfile(source, caddy["data"] + "/public", configured_site).encode()
        _, backup = command(client, "mktemp -d /root/badlion-caddy.XXXXXXXX")
        upload_text(sftp, backup + "/Caddyfile.original", original)
        upload_text(sftp, backup + "/Caddyfile.next", amended)
        staged = caddy["config"] + ".badlion-check"
        if caddy["container"]:
            command(client, f"docker cp {shlex.quote(backup + '/Caddyfile.next')} {caddy['container']}:{staged}")
        else:
            upload_text(sftp, staged, amended)
        try:
            _, adapted = command(client, f"{caddy['prefix']}caddy adapt --config {staged} --adapter caddyfile")
            candidate = json.loads(adapted)
            servers = candidate.get("apps", {}).get("http", {}).get("servers", {})
            args.discovery["candidateRoutes"] = [
                {"listen": server.get("listen", []),
                 "hasBadlionRoute": "/badlion/*" in json.dumps(server.get("routes", []))}
                for server in servers.values()
            ]
            status(args.status_dir, "setting_up_upload")
            prepare_upload_account(client, sftp, caddy["host_data"], args.identity)
            put_initial_release(args.identity, envelope, files)
            command(client, f"{caddy['prefix']}test -r {caddy['data']}/public/mods.json")
            command(client, f"{caddy['prefix']}caddy validate --config {staged} --adapter caddyfile >/dev/null")
            status(args.status_dir, "activating_https")
            try:
                replace_contents(sftp, caddy["host_config"], amended)
                reload_command = caddy["reload"]
                if caddy["container"]:
                    reload_command = reload_command.replace(caddy["config"], staged)
                command(client, reload_command)
                after = json.loads(read_https("/health"))
                if after.get("version") != before.get("version") or after.get("capabilities") != before.get("capabilities"):
                    raise RuntimeError("Der Titans-Health-Check hat sich geändert.")
                if read_https("/badlion/mods.json") != envelope:
                    raise RuntimeError("Der öffentliche Mod-Katalog stimmt nicht mit dem Release überein.")
                for name in files:
                    if hashlib.sha256(read_https("/badlion/bundles/" + name)).hexdigest() != name.removesuffix(".mrpack"):
                        raise RuntimeError("Ein öffentliches Paket stimmt nicht mit dem Release überein.")
            except Exception:
                replace_contents(sftp, caddy["host_config"], original)
                command(client, caddy["reload"])
                raise
        finally:
            command(client, f"{caddy['prefix']}rm -f -- {staged}", check=False)
    status(args.status_dir, "published", archives=len(files), healthVersion=before["version"],
           endpoint=HTTPS + "/badlion/mods.json", backup=backup)


def configure_while_connected(client, args):
    deadline = time.monotonic() + 900
    retry_file = args.status_dir / "retry.json"
    configure = deploy
    while True:
        try:
            configure(client, args)
            return
        except Exception as error:
            status(args.status_dir, "waiting_for_retry", error=str(error), **getattr(args, "discovery", {}))
            print("Die SSH-Verbindung bleibt für die Korrektur geöffnet.")
            while not retry_file.is_file():
                if time.monotonic() >= deadline or not client.get_transport().is_active():
                    raise TimeoutError("Die einmalige SSH-Sitzung ist abgelaufen.") from error
                time.sleep(1)
            request = json.loads(retry_file.read_text(encoding="utf-8"))
            retry_file.unlink()
            if request.get("stop"):
                raise RuntimeError("Die SSH-Sitzung wurde beendet.") from error
            args.site_line = request.get("siteLine")
            if args.site_line is not None and (type(args.site_line) is not int or args.site_line < 1):
                raise ValueError("Ungültige Caddy-Site-Auswahl.")
            configure = runpy.run_path(__file__)["deploy"]


def main():
    parser = argparse.ArgumentParser()
    for name in ("status-dir", "public", "identity"):
        parser.add_argument("--" + name, type=Path, required=True)
    args = parser.parse_args()
    args.status_dir.mkdir(parents=True, exist_ok=True)
    status(args.status_dir, "password_required")
    print("Badlion-Updatekanal auf dem Titans-vServer einrichten.")
    print("Diese Anmeldung prüft Caddy, richtet einen begrenzten SFTP-Upload ein und veröffentlicht den Mod-Katalog.")
    print("Das Passwort wird verdeckt eingegeben und nicht gespeichert.")
    try:
        for attempt in range(2):
            password = getpass.getpass("Root-Passwort: ")
            client = client_for_host()
            try:
                client.connect(HOST, username="root", password=password, allow_agent=False,
                               look_for_keys=False, timeout=15, auth_timeout=30)
                break
            except paramiko.AuthenticationException:
                client.close()
                if attempt == 1:
                    raise
                status(args.status_dir, "password_required", authenticationRejected=True)
                print("Der Server hat die Anmeldung abgelehnt. Bitte prüfe die Eingabe.")
            except Exception:
                client.close()
                raise
            finally:
                password = None
        with client:
            client.get_transport().set_keepalive(20)
            configure_while_connected(client, args)
        print("Der Mod-Katalog und alle Pakete sind über HTTPS geprüft.")
        return 0
    except (Exception, KeyboardInterrupt) as error:
        state = "authentication_failed" if isinstance(error, paramiko.AuthenticationException) else "failed"
        status(args.status_dir, state, error=str(error) or type(error).__name__)
        print(f"Einrichtung beendet. {str(error) or type(error).__name__}")
        return 1


if __name__ == "__main__":
    sys.exit(main())
