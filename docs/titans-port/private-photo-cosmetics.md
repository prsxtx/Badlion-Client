# Private photo and art capes/shields

Client build: 0.1.27. Cosmetic service: v19. Launcher 2.9.16 can install this client through the signed mod feed.

The 54 supplied references contain 52 distinct files. References 33 and 36 repeat 31 and 35. Each unique reference has a photo cape, photo shield, illustrated cape and illustrated shield: 208 cosmetic entries in total. The wardrobe labels use `Photo 01` / `Art 01` and preserve the original reference numbers. Search for `Photo` or `Art` within the cape or shield category.

The user selected both deterministic photo packing and generated art variants. The built-in Imagegen tool produced 52 illustrations; all outputs and prompts are retained under `oneclient-unified/build/staff-cosmetics/`. The original-photo pipeline preserves the complete source frame with letterboxing and honors EXIF orientation. It does not stretch images. The cape atlas has mirrored front/back faces and filled edge strips. Shields use the existing Aegis geometry and a dark border. The local gallery is `oneclient-unified/build/staff-cosmetics/index.html`; the comparison image and four art overview pages are in the same directory.

## Access and delivery

Both viewers and wearers must have an active `admin` or `srmod` rank. Public rank badges and local config values grant no authority. The client requires a fresh, UUID/name-bound `/v1/account` result and online-services consent. Existing NoJumpDelay, sneaking nametags and the Sativa bridge retain their stricter Admin rules.

The photo textures, generated prints and private catalog are excluded from the public client JAR and public mod-pack assets. The service loads reviewed, checksum-verified PNGs from its private server image. It exposes them through the authenticated `/v1/staff-cosmetics` route, with `Cache-Control: no-store`; there is no public asset URL. Public profiles, cosmetic activity and public catalog responses do not disclose the private selections. The server rejects unauthorized equipment changes and checks current ranks on every private catalog, image and roster request.

Private catalogs, roster permissions, previews and decoded images are held in client session memory. No image or token is written to the normal cosmetic cache. Account changes, sign-out and loss of privacy consent invalidate the generation and release cape/shield textures. A stale or expired grant fails closed. Rank changes propagate through the existing short-lived account confirmation and private roster leases; an offline client loses private access within at most 30 seconds. Authorized users can naturally capture images they are allowed to view; this is access control, not copy protection.

## Validation

- Seven isolated, muted Minecraft tests: 1.8.9, 1.21.1, 1.21.10, 1.21.11, 26.1.2, 26.2 and 26.3.
- Native cape and shield GPU uploads; Admin/SrMod acceptance; denial of every other rank, mismatched names/UUIDs, stale grants and expired wearer leases; checksum checks and cache invalidation.
- Existing font, cosmetic account, native cape, NoJumpDelay, sneaking-name and Mouse Tweaks checks pass. The 1.8.9 Forge bridge still loads its verified 93 Sativa classes and opens its menu.
- 65 service tests, including actual HTTP authentication, public redaction, wearer/viewer restrictions, invalid paths and server-side revocation.
- Real Java-to-Node private catalog, PNG and roster transport passes with current and legacy Gson.
- All 208 entries and their previews have verified SHA-256 checksums. The public client changes contain code and metadata only; existing public artwork and nested Mouse Tweaks JARs are unchanged.

## Release and rollback

The client is published as signed catalog revision 26. Revision 25 was an unpublished packaging candidate. Activation followed the guarded v19 service deployment, 28 passing tests in the server container and HTTPS checks. `oneclient-unified/build/verify-release-0.1.27.py active` wrote the release receipt and current artifact pointer after publication. The server's import order was preserved when rebasing the exact-context patch; live config schemas and templates were retained.

`integrations/titans/deploy/staff-cosmetics/` contains the reviewed package, exact-context server patches, checksum manifest, deployment script and rollback script. The deployment preserves unrelated live settings and refuses an unexpected baseline. A previous Docker image is retained. Service rollback removes only the newly unsupported `staff/` choices from current profile data, preserving other selections and ranks.

After publication, `branding/cleanup-workspace.ps1 -CheckOnly` and the normal cleanup must run. Keep 0.1.27, verified rollback 0.1.26, test dependencies, sources, worlds, all private collection source/output artifacts and release evidence.

Completed on 16 November 2026: 47 reviewed generated targets removed, 12.69 GB freed, retained release checksums verified, no errors. Result: `oneclient-unified/build/logs/workspace-cleanup-20261116-121339-result.json`. The collection, gallery and prompts remain available.
