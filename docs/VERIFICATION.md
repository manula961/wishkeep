# Wishkeep 1.3.0 — Verification

Date: **6 December 2026**. Scope: the companion expansion described in [HOYOLAB_COVERAGE.md](HOYOLAB_COVERAGE.md), including the existing 1.2.1 audit fixes. Historical evidence remains in [VERIFICATION-v1.2.1.md](VERIFICATION-v1.2.1.md), [VERIFICATION-v1.2.0.md](VERIFICATION-v1.2.0.md), and [AUDIT-2026-12-06.md](AUDIT-2026-12-06.md).

**No physical Android phone, emulator, live HoYoLAB account or live model provider was used in this release's checks.** Compilation, fixtures and desktop browser tests establish the narrower results below; they do not establish successful device login, launcher operation or background notification delivery.

## Verified preview package

| Item | Observed value |
| --- | --- |
| APK | `Wishkeep-v1.3.0-preview.apk` |
| Package | `com.wishkeep.app` |
| Version | 1.3.0, version code 6 |
| Minimum Android | Android 8.0 / API 26 |
| Target / compile SDK | 35 |
| Size | 9,802,405 bytes |
| APK SHA-256 | `e2385a46d77ce6b3fe544a865ce005cfc89d68fbcb5737623c3c5e3cc6661b3e` |
| Signing certificate SHA-256 | `d7825a3370782ef895fa427e68af693b3a678a6ecda304f4906725c1c1d78565` |
| Signature verification | APK v2 and v3 passed |
| ZIP alignment | Passed |
| Asset identity | All 395 packaged assets exactly match source; 128 character pictures, 243 weapon pictures and 3 offline notice files verified |

The SDK path compiled **41 application Java files plus generated `R.java`**, linked all Android resources, ran D8, aligned and signed the preview. The APK manifest identifies the expected widget component and adds no calendar, storage, contacts, microphone, location or accessibility permission. It uses the existing preview certificate; the GitHub debug artifact has its own debug signing identity.

## Automated checks

| Check | Result | Scope |
| --- | --- | --- |
| History/import/pity | 77 assertions passed | Synthetic UID, history, pagination, import and uncertainty boundaries |
| Reminder rules | 88 assertions passed | Fixed clocks, daily reset, domain dates, resin and notification bookkeeping |
| Planner logic | 67 assertions plus all 371 recipes passed | Offline character, weapon, artifact and talent calculations |
| Ten native protocol suites | 548 assertions passed | Existing AI/plan/wallet/diagnostics/account/resin/login/identity boundaries plus Chronicle and companion |
| Companion JavaScript logic | 88 assertions passed | Server recurrence, dates, safe URLs, catalog selection, materials and teams |
| Journal arithmetic | Passed | Wallet separation, unknown balances, account/manual resin and clock rules |
| Seven browser suites | 78 scenario groups passed | Existing UI/account/privacy regressions plus 10 companion scenarios |
| Mock-provider AI relay | 15 groups passed | No live model calls; authentication, quotas, tool context, cancellation and source boundaries |
| Targeted accessibility review | 14 scans passed with no confirmed violations | Seven companion tabs at 393px and 320px; axe-core 4.14.1, keyboard checks and screenshot review |
| Asset/license verifier | Passed | Pinned image hashes, readable license notices and APK/source byte equality |
| Whitespace checks | Passed | `git diff --check` |

The explicitly counted arithmetic/protocol assertions total **868**, excluding unnumbered journal/recipe checks, browser scenarios and relay groups. Counts represent individual test assertions, not independent real-world account or phone sessions.

The new companion scenarios cover all seven secondary tabs, missing versus zero readings, hostile text and links, team editing/duplicate prevention, catalog filters, Monday 04:00 resets, invalid/missing server behavior, personal-calendar handoff, bookmark persistence, replacement confirmation, and Demo isolation for saved data and unsaved drafts. They also check team/catalog-to-planner confirmation, farming-reminder payloads, and names-only AI question preparation without sending.

The accessibility review caught and fixed a skipped heading level and invisible checklist checkboxes caused by the global input reset. Native appearance and keyboard state have regression assertions. Automated incomplete checks and screenshot review do not establish Android TalkBack, large-font or launcher accessibility certification.

## Reliability and privacy corrections made during this expansion

- Optional-source authentication rejection remains scoped to that source and an overall partial state; valid core Notes/roster readings continue. Public-feed success cannot clear core expiry.
- Each source has its own hourly eligibility, bounded UTF-8 payload and last-success timestamp. Account snapshot persistence succeeds before a fresh source replaces the in-memory reading.
- Diary UID/server/month must match the request. Income is never treated as wallet balance. Check-in and daily-income labels explicitly describe the cached reading.
- Exploration percentages above 100 remain visible if returned; only the visual bar is clamped.
- Workspace imports enforce a 1 MiB file limit, 32-level JSON preflight, complete Unicode, atomic schema validation and an opening-revision check. Invalid or stale replacements retain saved data.
- External source links and bookmarks reject common credential/account parameters, including repeated encoding. Account response HTML and remote images are not injected into the local interface.
- Demo uses separate temporary companion state, hides private entries and unfinished drafts, restores personal drafts, and blocks native/external actions.
- Recurring checkboxes remain disabled without a valid game server; one-time tasks remain available.

## GitHub build gate

[GitHub run 47683371759](https://github.com/manula961/wishkeep/actions/runs/47683371759) passed for source commit `126ed533f45add3a7e216f02f523f5898128bfaf`: all seven UI suites, core/reminder/protocol/logic/relay checks, Gradle debug assembly, Android lint and packaged-asset verification. The downloaded report artifact was verified against GitHub's SHA-256 digest. Its [initial lint report](companion-v1.3.0/android-lint-initial.json) has 0 errors and 23 warnings. Three small-text widget warnings and one redundant SDK check were subsequently corrected; the follow-up source runs through the same gate. The remaining warnings include intentional synchronous commit acknowledgment, existing login-screen localization, WebView setup, application-context singletons, target-API age and the existing boot receiver review.

Portable evidence: [companion scenarios](companion-v1.3.0/companion-ui.json), [14 accessibility scans](companion-v1.3.0/companion-accessibility.json), and [APK assets](companion-v1.3.0/assets.json).

## Still requires device and account acceptance

Official sign-in and verification challenges, the availability of all 11 new account sources, fresh wish authorization, manufacturer-specific scheduling, widget launcher layout/refresh, Android Keystore persistence, document-provider import/export and installed-calendar handoff need testing on a device. The new APIs are community-documented read integrations; service access and behavior can change.

The app's **Sync → Test this phone** diagnostics remain available. They test isolated local Android resources and explicit test notifications; they do not automatically prove game-account access. [Phone acceptance guide](PHONE_TEST.md) and [running the checks](TESTING.md) provide the exact next steps.
