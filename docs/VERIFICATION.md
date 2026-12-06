# Wishkeep 1.2.1 — Verification

Date: **6 December 2026**

The audit fixes pass the local checks listed below, and the signed SDK preview was built successfully. **The APK has not been installed or run on a physical Android phone or emulator in this audit. No live HoYoLAB account or model provider was used.** Detailed findings are in [AUDIT-2026-12-06.md](AUDIT-2026-12-06.md); reproducible runner instructions are in [TESTING.md](TESTING.md).

## Verified preview package

| Item | Observed value |
| --- | --- |
| APK | `Wishkeep-v1.2.1-preview.apk` |
| Package | `com.wishkeep.app` |
| Version | 1.2.1, version code 5 |
| Minimum Android | Android 8.0 / API 26 |
| Target and compile SDK | 35 |
| APK size | 9,752,719 bytes |
| APK SHA-256 | `cbf4c3f97a8d5c2894d904d8de357f0109c9c27b0228f2237aa20c0c496ae99c` |
| Signing certificate SHA-256 | `d7825a3370782ef895fa427e68af693b3a678a6ecda304f4906725c1c1d78565` |
| APK signature verification | v2 and v3 passed |
| ZIP alignment | Passed |

The preview was packaged with `tools/build_preview.py`, Android SDK 35 and Build Tools 35.0.0, with Java 8 source/bytecode compatibility. All 36 native Java source files and Android resources compiled. The package and signing certificate match the 1.2.0 preview; this establishes their identity compatibility, while an actual installed-app upgrade remains untested. Machine-readable values and execution limits are in [the current build report](audit-2026-12-06/build-verification.json).

`tools/verify_assets.py --apk` passed: all **392 packaged assets** match the current source bytes, with no duplicate or unexpected asset paths. This includes all three offline notice files, and the app contains readable upstream license text. The **128 character and 243 weapon pictures** match pinned byte lengths and Git blob hashes and total **9,387,852 bytes**. Preserving notices does not establish separate rights to all third-party artwork.

## Completed local checks

| Check | Observed result | Scope |
| --- | --- | --- |
| Wish-history core | 77 assertions passed | Link/secret validation, large IDs, pity grouping and confidence, imported history, legacy timezone rejection, UIGF round trips, UID rules, duplicates, pagination and cancellation fixtures |
| Upgrade calculator | 67 assertions passed | EXP, ascensions, talents, inventory, cap flags, breakthroughs, bounds and farm days; all 128 character and 243 weapon recipes also checked |
| Reminder rules | 88 assertions passed | Server offsets, 04:00/Sunday boundaries, delayed/duplicate alarms, resin interval/cap edges, clock rollback and reading replacement |
| Eight native protocol suites | 330 assertions passed | AI 25; saved plans 26; wallet 24; diagnostics 47; account 82; account resin 60; login policy 38; wish identity 28 |
| Wallet/Today arithmetic | Passed | Currency conversion, separate Fate pools, reliable-pity requirement, invalid inputs, manual/account resin, cached sources, clock skew and server reset |
| Six browser suites | 68 groups passed | Core UI 12; enhancement/AI/reminders 20; Today/wallet 5; diagnostics/artwork 9; account 17; privacy/timing/accessibility regressions 5 |
| AI relay | 15 groups passed | Mock-provider authorization/tool flow, consent boundaries, sources, quotas/reset, concurrency, malformed responses, bounded normalization, cancellation and timeouts |
| Focused accessibility scan | Zero axe violations in 13 scanned states | Six screens at 393 px and 320 px, plus the destructive dialog; separate keyboard and contrast checks |

The four numbered assertion inventories total **562**. Browser groups, relay groups, catalog checks and arithmetic coverage are separate measures. All listed local runners were rerun during this audit; counts do not imply end-to-end phone or authenticated service coverage. The portable inventory is [automated-checks.json](audit-2026-12-06/automated-checks.json).

The final browser reports are [core UI](audit-2026-12-06/ui-results.json), [features](audit-2026-12-06/feature-results.json), [Today/wallet](audit-2026-12-06/journey-results.json), [diagnostics](audit-2026-12-06/diagnostics-ui-results.json), [account](audit-2026-12-06/account-ui-results.json), and [privacy/timing](audit-2026-12-06/privacy-timing-results.json). They exercise the actual bundled interface and a synthetic native bridge with Playwright Core 1.57.0 and desktop Chromium. The suites reported no browser errors or tested-layout overflow. Screenshot paths were removed from the portable copies; the images themselves are not included in these reports.

## Regression evidence

The [privacy/clock comparison](audit-2026-12-06/privacy-timing-before-after.json) records three failures on the baseline and the same three scenarios passing after the fixes: demo-mode AI privacy, material-check retry after clock rollback, and talent-detail retry after clock rollback. The final five-group suite also covers offline notices and keyboard tabs.

The [account comparison](audit-2026-12-06/account-before-after.json) uses the actual baseline and updated native classes with identical synthetic fixtures. Missing inventory capability changes from an available result to unavailable, and the supported alternate basic-session identity is retained. These are parser/protocol observations; they are not live service results.

The [accessibility summary](audit-2026-12-06/accessibility-summary.json) records final keyboard focus, tab selection/wrapping, linked panel labels and destructive-dialog behavior. The unchecked switch knob now measures **3.9035:1**, the history dropdown arrow **4.7812:1**, and the planner dropdown arrow **5.2483:1** against their adjacent backgrounds. Axe leaves some contrast nodes for manual review because of gradients, SVG backgrounds or transient overlays. Zero reported violations in these states is not WCAG certification or proof of Android assistive-technology behavior.

## What remains to verify on Android and a live account

Pure Java assertions and desktop browser fixtures do not execute the Android JavaScript bridge, CookieManager, native lifecycle/concurrency, SQLite archive transactions, SharedPreferences, hardware Keystore, file pickers, AlarmManager or JobScheduler. Those implementations compile and were source reviewed. Real sign-in compatibility, session issuance, permission/challenge handling, authenticated notes/roster/material/wish data, background behavior and delivery remain unverified.

Use **Sync → Test this phone → Run phone checks** on the installed APK. Those opt-in diagnostics use isolated temporary resources and exclude player secrets from the safe report. A requested test notification, a token-bound notification interaction and manual confirmation remain distinct outcomes. An immediate test notification does not establish delayed/background reminder delivery. [PHONE_TEST.md](PHONE_TEST.md) and the real-device scenarios in [TESTING.md](TESTING.md) cover the required follow-up.

The account connection supports certain readings and selected-plan shortages; it does not supply a complete exact backpack or current Primogem/Fate wallet. Imported wish archives are conservatively treated as potentially incomplete. Imported-only legacy state can be identified, but old mixed file/network archives lack enough provenance to reconstruct every earlier import. Resin between successful readings is an estimate and cannot detect spending until another reading arrives. Android may defer background work.

No AI relay was deployed and no live model request was made. Ask AI needs a separately configured HTTPS relay with a server-side provider key/model and an app token. Real-device TLS, provider/model access, answer quality and current retrieval require their own end-to-end check.

## Gradle, CI and historical evidence

The local Gradle attempt could not download its distribution. The successful local APK evidence above comes from the direct SDK packaging path. The audited source commit **ff45ac03c5ba51b3393a19ffa9398667b97d008c** then passed [GitHub Actions run 47630672322](https://github.com/manula961/wishkeep/actions/runs/47630672322): host/relay checks, all six browser suites, Gradle build/lint, and packaged-asset verification. The downloaded report artifact's digest was checked and all 68 browser groups were confirmed from its JSON files.

Android lint reported **0 errors and 18 warnings**, not a warning-free result. The warning categories are target SDK (1), localization (9), required JavaScript capabilities (2), application-context singletons (4), worker-thread synchronous preference clearing (1), and a nonexported receiver lacking an action allowlist (1). They were source reviewed; the target/API release gate and localization debt remain open, while no additional blocking runtime/security defect was demonstrated by the warnings. See [the full triage](AUDIT-2026-12-06.md#android-lint-review-0-errors-18-warnings) and [the recorded CI receipt](audit-2026-12-06/ci-result.json). The follow-up that records this result changes documentation only; the supplied APK identity is unchanged.

The prior verification is preserved unchanged as [VERIFICATION-v1.2.0.md](VERIFICATION-v1.2.0.md). Its [build metadata](build-verification.json) and the five older UI JSON files remain historical 1.2.0 evidence. Current 1.2.1 evidence is kept separately under [audit-2026-12-06](audit-2026-12-06/README.md).

This is a signed installation preview with the bounded audit evidence described above. It does not establish Google Play publication, production security certification, official HoYoverse partnership, successful phone/account testing or complete superiority over other companion apps.
