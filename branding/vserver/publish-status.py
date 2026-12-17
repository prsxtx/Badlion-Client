"""Publish a scheduled maintenance window with the existing release account."""

import argparse
import json
from datetime import datetime, timedelta, timezone
from pathlib import Path
from uuid import uuid4

from bootstrap import upload_connection
from publish import read_active


def parse_time(text):
    date = datetime.fromisoformat(text)
    if date.tzinfo is None:
        raise argparse.ArgumentTypeError("Use an ISO date with a timezone offset.")
    return date


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--identity", type=Path, required=True)
    parser.add_argument("--start", type=parse_time)
    parser.add_argument("--end", type=parse_time)
    parser.add_argument("--clear", action="store_true")
    args = parser.parse_args()
    now = datetime.now(timezone.utc)
    week = timedelta(days=7)
    if args.clear:
        if args.start or args.end:
            parser.error("--clear cannot include a maintenance window")
        status = {}
    else:
        if not (args.start and args.end and args.end > now
                and args.start <= now + week and timedelta(0) < args.end - args.start <= week):
            parser.error("Use a future end, a start within seven days and a duration of up to seven days")
        status = {"starts_at": int(args.start.timestamp()), "ends_at": int(args.end.timestamp())}

    name = "status.json"
    previous = read_active(name)
    if previous is not None and json.loads(previous) == status:
        print("Maintenance status is already current.")
        return
    data = (json.dumps(status, separators=(",", ":")) + "\n").encode()
    temporary = "/public/.status.json.upload-" + uuid4().hex
    with upload_connection(args.identity) as client, client.open_sftp() as sftp:
        try:
            with sftp.open(temporary, "x+b") as target:
                target.write(data)
            sftp.chmod(temporary, 0o644)
            if read_active(name) != previous:
                raise RuntimeError("Maintenance status changed during upload.")
            sftp.posix_rename(temporary, "/public/" + name)
        finally:
            try:
                sftp.remove(temporary)
            except FileNotFoundError:
                pass
    if read_active(name) != data:
        raise RuntimeError("Published maintenance status did not match over HTTPS.")
    print("Maintenance status published and verified over HTTPS.")


if __name__ == "__main__":
    main()
