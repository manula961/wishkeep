# Wishkeep 1.2.0 — Verification

Date: **6 December 2026**

## Delivered Android build

| Item | Verified value |
| --- | --- |
| APK | Wishkeep-v1.2.0-preview.apk |
| Package | com.wishkeep.app |
| Version | 1.2.0, version code 4 |
| Minimum Android | Android 8.0 / API 26 |
| Target and compile SDK | 35 |
| APK size | 9,748,383 bytes |
| APK SHA-256 | `c187731eef76dbb8ab1ff508ce70a63253ff9acc7b0e118ad5f85207d72afec6` |
| Signing certificate SHA-256 | `d7825a3370782ef895fa427e68af693b3a678a6ecda304f4906725c1c1d78565` |

The package and signing certificate match the earlier 1.0, 1.1, and 1.1.1 previews. Android can accept an in-place update of a compatible earlier installation. This was established by package/certificate inspection, not by upgrading the user's physical phone. The final package metadata is retained in [build-verification.json](build-verification.json).

## Completed automated checks

| Check | Result | Evidence and scope |
| --- | --- | --- |
| Native Java and Android resources | Passed | All 36 native source classes and resources compiled against Android SDK 35 with Java 8 source/bytecode compatibility |
| D8, ZIP alignment, APK signatures | Passed | Final APK verified using signature schemes v2 and v3; alignment and ZIP integrity checked |
| Manifest inspection | Passed | Version code 4, API 26 minimum, API 35 target, nonexported login Activity, both permission-protected job services, four permissions, and no exact-alarm permission |
| Packaged interface identity | Passed | All 389 recursively packaged assets are byte-for-byte identical to the validated source files; duplicate paths checked |
| Bundled pictures | Passed | All 128 character and 243 weapon images match pinned source byte lengths and Git blob hashes; 369 PNG and 2 WebP files total 9,387,852 bytes |
| Wish-history core | 68 assertions passed | Synthetic URL validation, encoding, large IDs, banner grouping, pity uncertainty, import/export, duplicate/pagination/cancellation cases |
| UIGF v4.2 export schema | Passed | Actual 1.2.0-generated synthetic export validated against the official schema |
| Upgrade calculator | 67 assertions passed | Exact EXP, ascensions, talent costs, inventory, cap flags, breakthroughs, input bounds and farm days; all 128 character and 243 weapon recipes also checked |
| Reminder rules | 88 assertions passed, retained regression | Fixed server offsets, 04:00/Sunday boundaries, timezone/DST independence, delayed/duplicate alarms, manual resin interval/cap edges, clock rollback and reading replacement |
| Native AI protocol | 25 assertions passed | HTTPS relay boundaries, tokens, questions, opt-in context filtering and safe sources |
| Saved-plan boundaries | 26 assertions passed | Round-trip fields, inventory, active selection, limits, Unicode and exclusion of unrelated fields |
| Manual-wallet boundaries | 24 assertions passed | Numeric limits, Fate/banner choices and private stored-state shape |
| Diagnostic protocol | 47 assertions passed | Fixed report schema, secret exclusion, temporary-resource ownership, status semantics, version boundaries and notification receipt tokens |
| Account protocol | 71 assertions passed | Cookie identity/capability, DS signature, returned roles/notes/roster, equipped items, invested talents, selected-plan quantities, missing fields, bounds and fixed safe failures |
| Account resin rules | 60 assertions passed | Partial first interval, recovery deadlines, over-cap readings, malformed inputs, clock rollback and threshold acknowledgment across refreshes |
| Official login policy | 35 assertions passed | HTTPS host/port boundaries, spoofed origins, unsafe headers, cookie allowlist/merge, cross-identity rejection and stronger wish-only sessions |
| Account/history identity | 28 assertions passed | Matching/mismatched UIDs, role-authorized empty history, missing identities and manual links that must establish their own returned UID |
| Wallet/Today arithmetic | Passed | Currency conversion, separate Fate pools, reliable-pity requirement, invalid inputs, manual and account resin, cached sources, clock skew and server reset |
| AI relay | 12 groups passed, retained regression | Mock-provider tool loop, authentication, context exclusions, sources, quotas, concurrency, unavailable configuration, sanitized errors and timeout cancellation |
| Wish interface | 12 groups passed | Isolated demo, banners, filters, connection calls, incomplete-history confidence, safe text, confirmation, busy state, shared links and back navigation |
| Enhancement/AI/reminder interface | 20 groups passed | Calculators, saved plans and drafts, combined raw requirements, reminders, AI setup/consent/citations/retry and demo isolation |
| Today/wallet interface | 5 groups passed | Native readings, manual wallet persistence/labeling, separate pools, unknown versus zero, responsive widths and demo isolation |
| Diagnostics/artwork interface | 9 groups passed | Actual frontend probes, PNG/WebP decoding, fallbacks, reduced motion, failure/cancellation states, safe reports and distinct notification outcomes |
| Account interface | 17 groups passed | Source states, native actions, owned-level locks, equipped-copy selection, real cooldown, plan scoping, stale-response rejection, verified talent IDs/levels, shortage semantics, source-aware resin and demo privacy |
| Responsive layout | Passed | No horizontal overflow at widths 320, 360, 393, 480 and 900 px in the tested screens; zero recorded browser errors |

The eight protocol suites total **316 assertions**. Together with the core, planner, and retained reminder suites, the assertion inventory is **539**, plus separate arithmetic and catalog coverage. The 1.2 work reran all protocol suites, core/export, planner/arithmetic, and all **five browser suites (63 groups)**. The unchanged manual ReminderRules and AI relay retain their passing 1.1 regression evidence; this does not imply a live notification or model request was made in 1.2.

Current browser evidence is in [ui-results.json](ui-results.json), [feature-results.json](feature-results.json), [journey-results.json](journey-results.json), [diagnostics-ui-results.json](diagnostics-ui-results.json), and [account-ui-results.json](account-ui-results.json). The account runner covers the actual 5.2-second request cooldown, duplicate equipped weapons, invested talent level 6 versus displayed level 9, unnamed talent exclusions, source/error transitions, long nicknames, checkbox visibility, and unknown balances. Screenshot paths have been removed from the portable reports; screenshots were inspected during development but are not included in this source archive.

## What account verification establishes

The actual Java account client, encrypted-vault code, official-login Activity, scheduler/services, UID gates, reminder integration, and bundled interface are present and compile together. Pure boundary tests and desktop browser fixtures establish their described parsing, calculation, rendering, and bridge-contract behavior within those tests.

The account integration was reviewed against the pinned primary implementations and official tools listed in [SOURCES.md](SOURCES.md). Requests have fixed endpoints, bounded responses, no authenticated redirects, validated roles and separate source timestamps. A linked HoYoLAB UID binds even an empty or cleared archive. The saved account restores that binding before cold-start history operations; canceled session commits restore only their own binding lease. A pasted empty history link cannot borrow a separate HoYoLAB sign-in as proof of its UID. History and account automatic-refresh settings remain independent.

The Java service lifecycle, binding/rollback concurrency, native cancellation and storage are compiled and source reviewed, but are not exercised by the pure parsing tests or desktop browser mocks. Account fixture values are synthetic. **No personal HoYoLAB account was accessed, no live first-party login succeeded in this environment, and no authenticated notes/roster/material/wish response was verified.** Sign-in compatibility, session-cookie availability, permissions, challenges, service changes and expiry require a real phone/account test.

## On-device test entry point

The installed app provides **Sync → Test this phone → Run phone checks**. It can execute isolated file, SharedPreferences, SQLite and temporary Android Keystore probes, check interface calculations and image decoding, inspect notification settings and generate a report. These checks have not been run on the user's phone from this environment.

The immediate test notification uses a separate channel and identity. Its report distinguishes a notification request, a token-bound notification interaction and the user's manual confirmation. It does not change resin readings or farming selections. A visible immediate test does not establish delayed/background reminder delivery.

Reports exclude account UIDs, cookies, wishes, history links, AI messages, relay addresses, tokens, keys, device identifiers and raw exceptions. Copying or saving is explicit; no automatic upload is implemented. Temporary probes use separate private resources. Normal, exceptional and returning timeout paths attempt cleanup; abrupt process death can leave an isolated resource. See [PHONE_TEST.md](PHONE_TEST.md) for the procedure and the separate real-account checklist.

## Build and reproducibility

The supplied APK was packaged with `tools/build_preview.py`, official Android SDK 35 / Build Tools 35.0.0 and a JDK 21 compiler targeting Java 8. Resource compilation, native compilation, D8, alignment and signing ran successfully. There is no runtime npm dependency or remotely hosted application UI. Official sign-in pages still need network access.

The Android Studio/Gradle project and GitHub Actions build/lint workflow are included. The Gradle workflow and Android lint were not executed in this environment. The desktop JSON test dependency is checksum pinned and absent from the APK. Provider API keys, actual account data, session secrets and signing keystores are absent from the source archive. [TESTING.md](TESTING.md) documents the runners.

## Remaining practical boundaries

The APK has not run on a physical Android device or emulator. Actual WebView sign-in/bridge behavior, account session issuance, SQLite/preferences persistence across process death, Keystore operations, file pickers, notification prompts/channels, reboot restoration, AlarmManager and JobScheduler still need device validation. The earlier history endpoint's rejection of a synthetic invalid credential is not authenticated-import evidence.

No AI service was deployed and no live model request was made. Ask AI needs an HTTPS relay with a server-side provider key/model and a separate app access token. Provider/model access, answer quality, current-event retrieval and real-device TLS are not established by mock-provider tests.

The account connection can supply supported readings and selected-plan shortages, but it does not expose a complete exact backpack or current Primogem/Fate wallet. Only named, verified invested ordinary talent groups are offered. The bundled recipe/art catalog is a dated snapshot. Local current-level EXP assumptions remain visible. Independently checked plans can reuse the same inventory; their shortages are not a shared-inventory optimizer.

Wish history can be incomplete and authorization can expire. Resin between readings is an estimate; it cannot detect spending before another successful reading. Android can defer inexact notifications, delay jobs, or stop work after force-stop. These limitations are explained in the interface and guides.

This is a signed installation preview and complete source package with the evidence described above. It does not claim Google Play publication, a production security audit, official HoYoverse partnership, successful phone/account testing, or superiority over every competitor feature.
