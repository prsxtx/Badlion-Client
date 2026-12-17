"""Deploy only the reviewed v16 service archive using a password typed at the terminal."""

import getpass
import hashlib
import json
from pathlib import Path
import sys
import urllib.request
from uuid import uuid4

import paramiko

HOST = "169.58.79.130"
ROOT = Path(__file__).resolve().parent


def run():
    archive = ROOT / "titans-hat-positions-20261112.tar.gz"
    checksum = (ROOT / "archive.sha256").read_text(encoding="ascii").strip()
    if hashlib.sha256(archive.read_bytes()).hexdigest() != checksum:
        raise ValueError("Das geprÃ¼fte Dienstpaket wurde verÃ¤ndert.")
    client = paramiko.SSHClient()
    client.load_host_keys(str(Path.home() / ".ssh" / "known_hosts"))
    client.set_missing_host_key_policy(paramiko.RejectPolicy())
    with client:
        password = getpass.getpass("Root-Passwort fÃ¼r deinen vServer: ")
        try:
            client.connect(HOST, username="root", password=password, allow_agent=False,
                           look_for_keys=False, timeout=15, auth_timeout=30)
        finally:
            password = None
        remote = "/root/titans-hat-positions-" + uuid4().hex
        with client.open_sftp() as sftp:
            sftp.mkdir(remote, 0o700)
            sftp.put(str(archive), remote + "/service.tar.gz")
        command = (f"cd {remote} && printf '%s  service.tar.gz\\n' {checksum} | sha256sum --check "
                   "&& tar -xzf service.tar.gz && bash update.sh")
        channel = client.get_transport().open_session(timeout=20)
        channel.set_combine_stderr(True)
        channel.settimeout(600)
        channel.exec_command(command)
        with channel.makefile("rb") as output:
            for line in output:
                print(line.decode("utf-8", errors="replace").rstrip(), flush=True)
        if channel.recv_exit_status() != 0:
            raise RuntimeError("Server-Update fehlgeschlagen. Die Ausgabe enthÃ¤lt die Ursache.")
    with urllib.request.urlopen(f"https://{HOST}/health", timeout=12) as response:
        health = json.load(response)
    if health.get("version") != 16 or "hatPositions" not in health.get("capabilities", []):
        raise RuntimeError("Der neue Cloud-Dienst ist noch nicht Ã¼ber HTTPS erreichbar.")
    print("Badlion Cloud-Sync und Cosmetic-GrÃ¶ÃŸen sind auf dem vServer aktiv.")


if __name__ == "__main__":
    try:
        run()
    except Exception as error:
        print(f"Update beendet: {error}", file=sys.stderr)
        sys.exit(1)
