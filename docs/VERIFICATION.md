# Wishkeep 1.3.1 — Automatic wish import verification

Date: **7 December 2026**. Scope: account-first automatic wish importing, independent scheduling, session renewal, cancellation and the related interface. The companion expansion and its prior evidence are preserved in [VERIFICATION-v1.3.0.md](VERIFICATION-v1.3.0.md); earlier audits remain linked there.

**No physical Android phone, emulator, live HoYoLAB account or live model provider was used for these checks.** The results below cover source review, deterministic fixtures, the bundled interface in desktop Chromium, and Android package compilation. They do not establish successful official login, live wish authorization or background execution on a particular phone.

## Verified preview package

| Item | Observed value |
| --- | --- |
| APK | `Wishkeep-v1.3.1-preview.apk` |
| Package | `com.wishkeep.app` |
| Version | 1.3.1, version code 7 |
| Minimum Android | Android 8.0 / API 26 |
| Target / compile SDK | 35 |
| Size | 9,810,597 bytes |
| APK SHA-256 | `ac597bc2bcfc35b1e65d168fb52f19d795ce7b7fd673db3cdc95e78ca4645fae` |
| Signing certificate SHA-256 | `d7825a3370782ef895fa427e68af693b3a678a6ecda304f4906725c1c1d78565` |
| Signature verification | APK v2 and v3 passed |
| ZIP alignment | Passed |
| Asset identity | All 395 packaged assets match source; 128 character images, 243 weapon images and three offline notices verified |

The direct SDK build compiled **42 application Java files plus generated `R.java`**, linked resources, ran D8, aligned and signed the APK. It retains the existing preview signing certificate. The GitHub debug artifact uses its own debug signing identity; it is not interchangeable as an update to this preview without Android accepting that identity.

## Automated results

| Check | Result | Scope |
| --- | --- | --- |
| History/import/pity | 77 assertions passed | UID binding, history pagination/import/export, deduplication and incomplete-history rules |
| Reminder rules | 88 assertions passed | Fixed clocks, game resets, resin and notification bookkeeping |
| Planner logic | 67 assertions and all 371 recipes passed | Character, weapon, artifact and talent calculations |
| Eleven native protocol suites | 610 assertions passed | Includes 51 login-policy and 49 new automatic-wish policy assertions |
| Companion JavaScript logic | 88 assertions passed | Server recurrence, dates, safe URLs, materials and teams |
| Journal arithmetic | Passed | Manual wallet separation, account resin, unknown values and clock rules |
| Eight browser suites | 85 scenario groups passed | Existing 78 groups plus seven automatic-wish scenarios |
| Mock-provider AI relay | 15 groups passed | Request boundaries, quotas, tool context, cancellation and provider failures |
| Asset/license verifier | Passed | Image hashes, readable offline notices and APK/source byte equality |
| Source whitespace | Passed | `git diff --check` |

The counted arithmetic/protocol inventory is **930 assertions**. Browser groups, relay groups, unnumbered journal checks and recipe traversal are separate; none represents a real account or phone session. The [test guide](TESTING.md) gives the commands and suite inventory.

The new policy tests exercise first authorization, existing-link fallback, key reuse, renewal eligibility, rejected authorization, pause and explicit one-time refresh, short manual cooldowns, persisted automatic eligibility, clock rollback, invalid timestamps, unreadable metadata and the nine-field public state. These are pure policy checks; they do not execute Android JobScheduler, SQLite, CookieManager or Keystore.

The new interface checks cover account-first setup, native bridge routing, source/last-success/earliest-eligibility labels, importing/paused/waiting/error states, a pause during active importing, blocking re-enable until cancellation finishes, explicit fallback-link handling and Demo isolation. Setup layouts fit 320, 360, 393 and 430 px; the authorization control remains a usable touch target. The core 12-group interface suite was rerun after the active-pause correction. Portable results are in [auto-wish-ui.json](automatic-wishes-v1.3.1/auto-wish-ui.json) and [assets.json](automatic-wishes-v1.3.1/assets.json).

## Reliability changes reviewed

- Wish work owns its own client, worker, generation, deadline and completion, separate from Notes and optional account sources. A scheduled wish job remains active through authorization and the complete import.
- Automatic entry points preserve the player's pause. The dedicated explicit wish check permits one import without enabling future automatic checks. Cancelling a Notes check does not cancel wish work.
- Existing credentials are reused first. Expiry can trigger one authorization renewal in that run; a sign-in notification is issued only after renewal is unavailable or rejected.
- HTTP 403 remains retryable. HTTP 401 and the verified authentication/verification responses can require a new official sign-in. A rejected renewal credential does not disable a working saved history link.
- Account/source classification is bound to the actual encrypted credential fingerprint. It does not grant access by itself. Metadata sent to the interface excludes session cookies, history URLs and credential hashes.
- UI state reads use cached archive metadata. Archive/network locks are not acquired while holding the account state lock; immediate preference updates do not overwrite a newly completed archive snapshot.
- A verified reconnect atomically detaches an old-session wish operation. Its cancellation and completion run outside the account lock, preventing an operation from remaining permanently busy after its session changes.
- The additional visible Genshin sign-in origin uses the same exact-host/TLS rules. Same-account basic credentials survive a wish-first login, and mismatched third-origin sessions are rejected.

An independent final source review found no remaining release-blocking issue in those corrections. This review is not a substitute for runtime concurrency testing on Android.

## GitHub build gate

The [Android workflow](../.github/workflows/android.yml) runs the same core, reminder, protocol, logic, relay and eight browser suites, followed by Gradle assembly, Android lint and packaged-asset verification. Inspect the [Actions run for the exact commit](https://github.com/manula961/wishkeep/actions) before treating CI as passed. This report records the local results available when the release source was prepared; an earlier release's CI or lint result is not evidence for this revision.

## Device acceptance still required

The [phone guide](PHONE_TEST.md) includes first sign-in, supported wish-cookie acquisition, game-role validation, initial import, repeat import/deduplication, automatic expiry renewal, sign-in-required fallback, Notes independence, pause persistence, cancellation and screen-off/reboot scheduling. These checks were not performed on a real device here.

Automatic import is conditional on valid authorized access. A UID or basic HoYoLAB session alone may be insufficient, official verification may need the player's input, and Android controls background execution. New wishes must be published by the service before any tracker can import them. The protocol and platform evidence is recorded in [SOURCES.md](SOURCES.md).
