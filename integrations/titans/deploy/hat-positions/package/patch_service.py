import re
import sys
from pathlib import Path

ADDITION = "  if (Object.hasOwn(input, 'hatPositions')) {\n    const positions = input.hatPositions;\n    if (!positions || typeof positions !== 'object' || Array.isArray(positions)) {\n      throw new HttpError(422, 'Invalid hat positions');\n    }\n    message.hatPositions = Object.create(null);\n    for (const [id, offset] of Object.entries(positions)) {\n      if (!catalog.hats.includes(id) || !offset || typeof offset !== 'object' || Array.isArray(offset)) {\n        throw new HttpError(422, 'Unknown hat position');\n      }\n      const position = {};\n      for (const axis of ['x', 'y', 'z']) {\n        const pixels = offset[axis] ?? 0;\n        if (!Number.isInteger(pixels) || pixels < -16 || pixels > 16) {\n          throw new HttpError(422, 'Hat position outside permitted range');\n        }\n        position[axis] = pixels;\n      }\n      message.hatPositions[id] = position;\n    }\n  }\n"

source = Path(sys.argv[1]).read_text()
anchor = "  if (Object.hasOwn(input, 'sizes')) {"
if source.count(anchor) != 1 or 'function profile(input)' not in source or 'privateSync' not in source:
    raise SystemExit('The existing service does not have the expected profile and private-sync interfaces.')
if "Object.hasOwn(input, 'hatPositions')" in source:
    raise SystemExit('Hat position support already exists. Review the active service version.')
source = source.replace(anchor, ADDITION + anchor)
lines = source.splitlines(keepends=True)
found = 0
for index, line in enumerate(lines):
    if "request.url === '/health'" in line:
        if 'version: 15' not in line or "'privateSync'" not in line:
            raise SystemExit('The running service does not match the additive v15 to v16 interface.')
        lines[index] = line.replace('version: 15', 'version: 16').replace("'privateSync'", "'privateSync', 'hatPositions'")
        found += 1
if found != 1:
    raise SystemExit('The service health route was not unique.')
sys.stdout.write(''.join(lines))
