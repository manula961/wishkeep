# Wishkeep 1.3.4 — account-first wish import and audit follow-up

**Verified on 9 December 2026.** Code commit [3ccca3d9](https://github.com/manula961/wishkeep/commit/3ccca3d9cfca7150f087a485c3ca60bf6fa7e6c1) passed [GitHub Actions run 48215360764](https://github.com/manula961/wishkeep/actions/runs/48215360764). This documentation-only follow-up changes no application code.

## Shipped behavior

- The Sync screen uses the official Genshin/HoYoLAB sign-in entry point to request automatic wish-history access. The legacy URL-entry form is hidden from normal navigation; users do not paste wish links.
- After a supported sign-in, Wishkeep can request a temporary read-only wish authkey using HoYoVerse's account authorization route, verify the linked game role, import published history into a UID-bound local archive and continue checking when eligible.
- Saved credentials from previous versions can still be reused while valid. Sharing an external history URL no longer autofills or imports it. The Android share receiver discards the sensitive URL rather than forwarding its contents to the local WebView.
- The optional UIGF JSON import/export remains for recovering older saved history; it does not constitute an online account authorization or change the automatic-import pause preference.
- Renewal succeeds only when the saved session still has supported additional cookies. A UID or basic HoYoLAB login cannot guarantee a history key. Expired, challenged or insufficient sessions require another **visible official sign-in**. Account passwords are never requested by Wishkeep outside HoYoVerse's first-party sign-in page.
- Wish scheduling is approximate and subject to Android background restrictions and the game's history-publication delay. No live account or physical Android phone was tested by CI.

## Verified engineering checks

The exact code revision passed all host-level regression suites, including **90 browser UI scenarios across eight suites**, native protocol and wish-history tests, calculator and reminder logic, mock AI-relay tests, Android debug APK assembly, lint and a packaged-asset/manifest verification gate. The browser tests use synthetic native bridges and do not validate real-game login.

The resulting debug APK is approximately 9.86 MB and is signed with the GitHub Actions development key. Its signing certificate may not match earlier preview APKs. Before uninstalling an older build, **export wish history**.

### Remaining lint warnings: 8, no errors

| Issue | Count | Decision |
| --- | ---: | --- |
| `StaticFieldLeak` | 4 | Controllers use application context; instrumented Android lifecycle/memory testing is still needed |
| `SetJavaScriptEnabled` | 2 | JavaScript is required for the bundled offline interface and the separate first-party sign-in; keep strict WebView origin/bridge boundaries |
| `ApplySharedPref` | 1 | Synchronous compensating write is intentional to detect and recover from failed persistence; permanent disk/crash durability is not guaranteed |
| `OldTargetApi` | 1 | Target SDK 35 retained for this tested preview; review current target requirements and test newer SDK behavior before distribution |

The earlier eleven hard-coded native sign-in string warnings have been resolved through Android string resources. The previous [13-finding audit](AUDIT-2026-12-07.md) remains the record of issue reproduction and fixes; its *verification limits* are not closed by a source-only change.

## Release limitations and acceptance

- **Not verified:** physical-phone installation, official live cookie/session issuance, a successful real Genshin history import, expiry renewal on a live account, Android Doze/reboot notifications, accessibility with TalkBack, a deployed AI relay or a production-signed release.
- **Not available through verified endpoints:** exact current Primogem/Fate wallet, complete backpack and full HoYoLAB-native feature parity. Keep manual and estimated values labeled.
- **Not claimed:** universal login success, bypassing verification challenges, continuous real-time updates, or superiority over HoYoLAB and other wish trackers.
- Next acceptance is [PHONE_TEST.md](PHONE_TEST.md): use the app's Test this phone report, verify an actual notification, and inspect account-based wish import status on the user's device.

## Download and audit evidence

- [Successful exact-code CI run](https://github.com/manula961/wishkeep/actions/runs/48215360764)
- [Android debug artifact](https://github.com/manula961/wishkeep/actions/runs/48215360764/artifacts/16243212082)
- [Browser and lint evidence](https://github.com/manula961/wishkeep/actions/runs/48215360764/artifacts/16243386420)
- APK SHA-256 (extracted from CI artifact): `f7aa2208065117aea9b7d8e0e0d8d489f3fab7ba81234fad5e87a6de2ed51cbf`
