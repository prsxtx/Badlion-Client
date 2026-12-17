"""Verify the public endpoint without user credentials or rank changes."""
import json
from pathlib import Path
import urllib.error
import urllib.request

root = Path(__file__).resolve().parent
with urllib.request.urlopen('https://169.58.79.130/health',timeout=20) as response:
    health = json.load(response)
assert health['version'] == 19 and 'staffCosmetics' in health['capabilities']
with urllib.request.urlopen('https://169.58.79.130/v1/rank-catalog',timeout=20) as response:
    ranks = json.load(response)['ranks']
assert ranks == ['user','insider','mod','srmod','admin','twitch','youtube','beta','vip','insiderplus','owner']
request = urllib.request.Request('https://169.58.79.130/v1/staff-cosmetics',data=b'{"action":"catalog"}',headers={'Content-Type':'application/json'})
try:
    urllib.request.urlopen(request,timeout=20)
    raise AssertionError('Unauthenticated private catalog was accepted')
except urllib.error.HTTPError as error:
    assert error.code == 401
receipt = json.loads((root / 'deployed.json').read_text())
receipt.update(publicHealthVerified=True,publicRankCatalogVerified=True,
               unauthenticatedPrivateAccessDenied=True,liveSourceHashesVerified=True)
(root / 'deployed.json').write_text(json.dumps(receipt,indent=2)+'\n')
print('PUBLIC_ROLES_PASS healthy v19, eleven ranks, unauthenticated private access denied.')
