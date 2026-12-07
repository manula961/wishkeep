# Running the Wishkeep 1.3.2 checks

These instructions cover host regressions, eight browser suites, Android packaging, and the separate tests required on a real phone. **Synthetic fixtures and a successful build do not verify a live HoYoLAB login or account import.** Recorded local results and their limits are in [VERIFICATION.md](VERIFICATION.md).

## History/backend regressions

Install JDK 17 or newer and Android SDK Platform 35, then run:

```sh
python3 tools/run_core_tests.py --sdk /path/to/android-sdk
```

The runner downloads a checksum-pinned desktop `org.json` JAR into a temporary directory. This is a test-only dependency; Android supplies JSON support and the JAR is not bundled in the APK. Use `--json-jar /path/to/json-20250107.jar` to supply the same verified dependency. Fixtures use synthetic account IDs and fake credentials. No player login is required.

The core runner has **78 assertions**. Coverage includes strict history-link validation and secret encoding, large record IDs, pity grouping, incomplete/imported history confidence, UIGF import/export, legacy timezone validation, empty game item IDs, UID mismatch rejection, deduplication, pagination, incremental checkpoints, and cancellation. `--export-fixture /path/to/test-export.json` writes a synthetic archive for independent schema checking.

## Calculator, companion, reminders, and the eleven protocol suites

```sh
npm run test:logic
python3 tools/run_reminder_tests.py
python3 tools/run_protocol_tests.py --sdk /path/to/android-sdk
```

Calculator/wallet logic uses Node.js without Android runtime dependencies. Reminder tests use fixed clocks for server calendars, 04:00 resets, Sunday availability, resin intervals, clock changes, delayed alarms, replacement readings, and duplicate suppression.

The protocol runner compiles eleven suites against the same checksum-pinned desktop JSON dependency and the SDK’s `android.jar`. Pass `--json-jar` to reuse a verified copy. Its 1.3.2 assertion inventory is:

| Suite | Assertions | Scope |
| --- | ---: | --- |
| AI protocol | 25 | Explicit context boundaries, credential filtering, request validation, and safe responses |
| Saved plans | 26 | Plan schema, persisted local inputs, and malformed/bounded state |
| Wallet | 24 | Explicit manual wallet state and numeric/schema boundaries |
| Diagnostics | 47 | Safe report filtering, resource-owner names, status meanings, and notification token validation |
| Account protocol | 82 | Cookie identity, roles, notes/roster, calculator capability/quantities, rollback-safe refresh intervals, talent detail, and conditional wish authorization |
| Chronicle sources | 107 | Exploration/endgame/diary/calendar/news/check-in shapes, unknown values, identity/month validation, retained failures, bounded UTF-8 and optional-source status isolation |
| Companion workspace and widget | 111 | Schema/size/nesting/Unicode validation, safe URLs, revision conflicts, backup round trips, calendar bounds, resin provenance and widget privacy |
| Account resin | 60 | Partial eight-minute intervals, cap and over-cap counts, rollback, invalid/missing recovery data, overflow boundaries, and alert acknowledgment across refreshed readings |
| Login policy | 51 | Exact HTTPS main-frame boundaries and coherent allowlisted cookie selection, including alternate valid identity fields and invalid/mixed sessions |
| Wish identity | 28 | Authenticated/stored/returned UID agreement; generated role-authorized empty history; pasted links must prove their own returned UID |
| Automatic wish policy | 49 | Independent eligibility, saved-credential reuse, conditional renewal, pause/manual semantics, request cooldowns, rejection, clock changes, metadata errors and public-state privacy |
| **Total** | **610** | Pure protocol and deterministic fixture assertions |

The combined counted inventory is **931 assertions**: core 78, planner 67, reminders 88, protocol 610 and companion JavaScript logic 88. Wallet/Today arithmetic and all 128 character plus 243 weapon recipes have additional checks. Browser groups and mock relay groups are counted separately; actual outcomes are recorded in [VERIFICATION.md](VERIFICATION.md).

These suites do not execute an official sign-in, real network account request, Android CookieManager, SQLite archive transaction, SharedPreferences persistence, hardware Keystore, AlarmManager, or JobScheduler. Pure UID rules do not replace a real test of account binding during cold start or concurrent operations. The installed phone diagnostics exercise separate temporary Android resources; they do not inspect the player’s credentials.

## Optional AI relay

```sh
npm run test:relay
```

The **15** dependency-free mock-provider groups cover app authorization, model/tool flow, opt-in context, source links, quotas and daily reset, concurrency, malformed responses, bounded source normalization, cancellation, and timeouts. They make no live model call and need no provider key. A deployed relay and configured model require separate end-to-end verification.

## All eight browser suites

With Node.js installed:

```sh
npm ci --ignore-scripts --no-audit --no-fund
./node_modules/.bin/playwright-core install chromium
npm run test:ui
```

Release metadata is checked independently against `app/build.gradle`, the HTML metadata/footer, and package manifests. The APK verifier also reads the actual compiled Android manifest using SDK `aapt2`. The preview builder and desktop Java runner generate release constants from that same verified Android configuration.

The lockfile pins Playwright Core 1.57.0. `test:ui` runs all eight suites:

| Suite | Runner | Checks |
| --- | --- | ---: |
| Core interface | `tools/test_ui.cjs` | 12 |
| Features/planner/reminders/AI | `tools/test_features.cjs` | 20 |
| Journal goals and wallet | `tools/test_journey_ui.cjs` | 5 |
| Phone diagnostics interface | `tools/test_diagnostics.cjs` | 10 |
| Account interface | `tools/test_account_ui.cjs` | 17 |
| Privacy, clock and accessibility regressions | `tools/test_privacy_timing.cjs` | 5 |
| Companion toolbox | `tools/test_companion_ui.cjs` | 10 |
| Automatic wish import | `tools/test_auto_wish_ui.cjs` | 7 |
| **Total** | **Eight suites** | **86** |

Run only account or diagnostic UI checks when resolving a specific regression:

```sh
npm run test:account
npm run test:diagnostics
npm run test:privacy-timing
npm run test:companion
```

Set `WISHKEEP_BROWSER` to the absolute path of an existing compatible Chromium/Chrome headless-shell executable when needed. Runners serve the packaged assets locally, use mobile viewports and a **mock native bridge**, and save screenshots plus JSON reports to `app/build/ui-tests` by default. Set `WISHKEEP_TEST_OUTPUT` to change that destination.

The diagnostic suite compares native release metadata with the bundled HTML, rejects mismatched/missing/malformed versions, and confirms correct metadata restores the normal local probes.

The account suite covers disconnected and connected states, source availability, native connection/refresh actions, owned-character/weapon matching, current levels, named invested-talent selection, selected-plan shortages, unavailable wallet data, error/retry states, and demo isolation. The privacy/timing suite checks private AI state during demo, both real request cooldowns after a clock rollback, readable offline notices, and tab keyboard behavior. The other suites cover wish, planner, reminder, AI-consent, saved-goal and diagnostic behavior. Synthetic account fixtures do not establish what HoYoLAB returns for a real session.

The automatic-wish suite covers account-first setup, importing/ready/paused/error states, native bridge routing, legacy-link fallback, earliest eligibility labels, responsive layouts and Demo privacy. No callback or UI rendering itself starts an automatic import.

Browser checks cannot execute the real Android JavaScript bridge, official login WebView, vaults, background jobs, or alarms. Mock answers are not evidence of a deployed AI service. The artwork probes decode real bundled pictures; `python3 tools/fetch_art.py` validates cached files or retrieves pinned bytes against `third-party/art-sources.json`. Some upstream PNG filenames contained WebP bytes; the local extension matches the encoding.

## Android build and packaging

```sh
./gradlew :app:assembleDebug :app:lintDebug
```

The [Android workflow](../.github/workflows/android.yml) installs the pinned browser dependency and runs core, reminder, protocol, calculator, companion, relay and all eight browser suites, followed by Gradle build/lint and packaged-asset verification. Check the workflow result for the exact source commit being reviewed; a workflow definition or an earlier run is not proof that a new revision passed. The preview can also be packaged through the direct SDK path:

```sh
ANDROID_SDK_ROOT=/path/to/android-sdk python3 tools/build_preview.py
ANDROID_SDK_ROOT=/path/to/android-sdk python3 tools/verify_assets.py --apk app/build/preview/Wishkeep-v1.3.2-preview.apk
```

That path uses SDK Platform 35, Build Tools 35.0.0, the Java compiler, D8, ZIP alignment, and APK signing. Keep the preview key outside the project if future APKs should update the same installation. Version 1.3.2 has **versionCode 8**; the preview filename is **`Wishkeep-v1.3.2-preview.apk`**. The asset verifier checks pinned artwork, the three offline notice files, readable upstream license text and exact APK/source asset identity. A compile or signature check does not prove that Android installed or ran it on the user’s phone.

## Accessibility review

The 1.2.1 audit used axe-core 4.14.1 against six bundled screens at 393 px and 320 px, plus the destructive dialog. Its [portable summary](audit-2026-12-06/accessibility-summary.json) is retained. The 1.3.0 expansion adds [14 companion scans](companion-v1.3.0/companion-accessibility.json), covering all seven new panels at both widths, plus screenshot review and keyboard/checkbox regressions. Set `WISHKEEP_AXE_PATH` to a local axe-core `axe.min.js` file when running the companion suite to repeat the optional scan. Axe is a separate audit tool, not an app dependency or part of the default CI install. Check actual Android TalkBack, Switch Access, font scaling and touch behavior separately; a desktop scan is not an accessibility certification.

## Real-device account and history checks

Perform identity/destructive scenarios on a controlled test installation or after exporting the real archive. Never paste session cookies, history URLs, verification codes, or passwords into a test report. Record source status and whether each expectation passed; the safe diagnostic report excludes personal account data.

| Scenario | Expected behavior to verify on the installed app |
| --- | --- |
| Official sign-in | The visible official page loads, verification remains on that page, explicit Connect starts native verification, and only returned Global game roles are offered. Closing the page alone must not claim success. |
| Source availability | Compare notes/current levels with the game and official tools; check individual timestamps. Missing notes/calculator permission, optional fields, and unavailable wallet/full-inventory data remain explicit. |
| Conditional wishes | A valid stronger session may generate authorization and import available records. A notes-only session reports missing wish access and retains the history-link fallback. Neither route promises immediate newly made wishes. |
| Empty archive binding | While HoYoLAB UID A is linked, an archive/import/history response for UID B is rejected even when A has no saved wishes. |
| Empty pasted link | A manually pasted link that returns no UID cannot borrow the linked HoYoLAB identity to pass verification. A generated request explicitly authorized for a verified role may bind an empty archive without inventing records. |
| Cleared archive binding | Clear the wish archive on the controlled installation. UID A remains the linked account identity; importing UID B is still rejected until **Disconnect account**. Clearing history is not account switching. |
| Cold start | Restart the app with a linked account and an empty/cleared archive. Verify account identity is restored before imports or history mutations can accept another UID. This is a native initialization check, not just a pure identity assertion. |
| Disconnect history / erase history | The saved credential is removed and wish auto-refresh is paused. The HoYoLAB connection and UID binding remain. Account readings can continue independently. |
| Explicit refresh after pause | Only the dedicated **Check for new wishes** action may request one import while automatic wishes are paused, subject to a short cooldown. Refresh account and automatic Notes readings must retain the pause. |
| Disconnect account | Account session/snapshot and account-derived resin are removed; owned work is canceled. A matching account-generated history credential is removed, saved wishes remain, and an independent manual connection is not blindly deleted. |
| Expiry, challenge, or permission failure | With an actually expired/rejected session or controlled failure case, show a safe per-source result and sign-in/official-permission instructions; retain the previous successful timestamp and archive. No CAPTCHA bypass or fabricated successful zero data. |
| Interruption and restart | Interrupt a refresh or lose connectivity; check safe errors, cancellation, restart recovery, backup export/reimport, and absence of mixed UID data. |
| Resin and notifications | Compare returned resin/recovery with the game; check partial intervals, an over-cap reading when available, refreshed readings above/below the threshold, denial/blocked channels, and separately observed delivery. |
| Background execution | Check screen-off operation and reboot restoration under the phone’s battery policy. A requested 15-minute opportunity is not an exact delivery guarantee. Notes and wishes have independent switches and job lifetimes. |

Also save/reopen a plan after process restart, inspect manual wallet labeling, check artwork and reduced motion, and verify a separately deployed AI relay before treating it as activated. [PHONE_TEST.md](PHONE_TEST.md) gives the user-facing procedure; [ACCOUNT_SYNC.md](ACCOUNT_SYNC.md) defines the supported account scope.
