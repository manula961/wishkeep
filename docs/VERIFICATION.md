> **1.3.4 update:** The verified successor is documented in [WISHKEEP-1.3.4-AUDIT-FOLLOWUP.md](WISHKEEP-1.3.4-AUDIT-FOLLOWUP.md), including the successful current CI run and eight remaining lint warnings. The 1.3.3 evidence below is retained for audit traceability.

# Wishkeep 1.3.3 — Full-audit release verification

**Date:** 7 December 2026, Asia/Colombo.
**Baseline:** `35e9665a138f48962d54c2bb3df8be6bd333a07d` (1.3.2).
**Audited application/test/workflow commit:** [0d7d955ec785d7fba085bd3859c2b46a21753052](https://github.com/manula961/wishkeep/commit/0d7d955ec785d7fba085bd3859c2b46a21753052). A documentation-only follow-up records its completed CI.
**Findings:** [Full audit](AUDIT-2026-12-07.md). Previous release evidence is preserved in [VERIFICATION-v1.3.2.md](VERIFICATION-v1.3.2.md).

## Release artifact

| Property | Observed value |
| --- | --- |
| APK | `Wishkeep-v1.3.3-preview.apk` |
| Application ID | `com.wishkeep.app` |
| Compiled manifest | Version 1.3.3, version code 9 |
| Minimum / target SDK | 26 / 35 |
| Size | 9,814,693 bytes |
| SHA-256 | `81ea7f6778e4ca2c100003dc0601dbf0c851cf636012a57c81a701e1f51abd07` |
| Certificate SHA-256 | `d7825a3370782ef895fa427e68af693b3a678a6ecda304f4906725c1c1d78565` |
| Signing / alignment | APK v2 and v3 signatures verified; ZIP alignment passed |
| Compilation | 43 application Java files plus generated R and BuildConfig, SDK 35 / Build Tools 35.0.0, Java 8 bytecode |
| Packaged assets | All 395 match the final source bytes |
| Artwork / notices | 128 character and 243 weapon images verified against pinned Git blob identities; 3 offline notices verified |

This is the locally packaged SDK preview signed with the retained preview certificate. The GitHub workflow also creates a separately signed Gradle debug artifact; it is not byte-identical to this preview. A successful signature or build check does not establish installation or operation on the user's phone.

## Completed host checks

| Check | Result |
| --- | --- |
| Core archive/history | 93 assertions passed |
| Twelve native protocol/boundary suites | 653 assertions passed |
| Reminder calendar/resin rules | 88 assertions passed |
| Reminder controller with injected platform/storage doubles | 52 assertions across 5 scenarios passed |
| Planner arithmetic | 67 assertions and all 371 character/weapon recipes passed |
| Companion JavaScript logic | 88 assertions passed |
| Counted host inventory | **1,041 assertions** |
| Journal/wallet arithmetic | Additional unnumbered checks passed |
| Mock relay | **20 groups passed** |
| Eight browser suites | **90 functional scenario groups passed** |
| Optional accessibility summaries | 2 additional reported groups; 92 including these summaries |

Browser group counts are core 12, features 21, journey 5, diagnostics 10, account 17, privacy/timing 8, companion 10 and automatic wishes 7. The complete eight-suite run passed on 1.3.3; features and privacy/timing were rerun after the final shared-number-parser and draft-preservation changes. The portable reports contain the latest passing results and the final changed UI asset hashes.

The new reminder harness compiles the actual controller against explicit Context, Handler, scheduler and widget doubles. It exercises persistence failure, recovery, acknowledgment rollback, duplicate/stale alarm behavior and retained validation errors. Three negative controls removing the corresponding rollback paths were detected. This is not an emulator or real Android scheduling test.

## Accessibility

axe-core 4.14.1 ran **28 scans** at **393 px and 320 px**, covering seven core screens and seven Toolbox panels at both widths. There were **zero confirmed violation nodes**. Manual-review results remain: 51 core contrast occurrences, 83 Toolbox contrast occurrences and 2 Toolbox label-match occurrences. These repeated scan occurrences are not 136 distinct defects.

Design color-pair spot checks returned minimum ratios of 5.07:1 for primary-button text, 11.31:1 for select text and 4.58:1 for the invitation's muted text. They do not resolve every automated incomplete or replace TalkBack, font scaling, Switch Access or physical touch testing. See the [UI summary](audit-2026-12-07/ui-audit-summary.json) and full scan JSON files.

## GitHub verification

The matching [GitHub Actions run](https://github.com/manula961/wishkeep/actions/runs/47837500708) completed with **success** for commit `0d7d955ec785d7fba085bd3859c2b46a21753052`. All host/relay/browser gates passed, followed by Gradle debug assembly, Android lint and compiled-manifest/asset validation. The downloaded test-report ZIP was verified against GitHub's SHA-256 digest before inspecting the lint XML and all eight UI result files. CI independently reports 90 functional browser groups with empty failure/error arrays.

**Lint: 0 errors, 19 warnings.** The warnings remain visible and were reviewed rather than suppressed:

| Warning | Count | Review and remaining scope |
| --- | ---: | --- |
| `ApplySharedPref` | 1 | The compensating preference write deliberately waits for completion. The original failed write still reports failure; this is not a durability guarantee under permanent storage failure. |
| `OldTargetApi` | 1 | Target SDK remains 35. Testing and a target-SDK review are still required before a production/store release. |
| `SetJavaScriptEnabled` | 2 | JavaScript is required by the bundled offline UI and official sign-in. The main WebView is network-blocked with a local asset allowlist/CSP; the official login WebView has no native bridge. |
| `StaticFieldLeak` | 4 | Reviewed controller singleton entry points receive application context, not Activity context. Actual long-running memory/lifecycle profiling remains untested. |
| `SetTextI18n` | 11 | Native sign-in text remains hardcoded English or concatenated. Localization work remains. |

Portable evidence: [CI result](audit-2026-12-07/ci-result.json) and [lint warning review](audit-2026-12-07/lint-warning-review.json). The report artifact digest is `d78ae794bfe089c647b544c0cef57a0ea3dd06df370dc92b6547660ea88e38ec`. No earlier release's run or warning count was substituted for this result.

## Evidence and limits

Portable results are in [audit-2026-12-07](audit-2026-12-07/). [TESTING.md](TESTING.md) gives reproducible commands and [PHONE_TEST.md](PHONE_TEST.md) lists the separate installed-device acceptance steps.

No physical phone, emulator, ADB/USB device connection, live HoYoLAB account, live model provider, scheduled Android notification, phone-calendar insertion or deployed relay was tested. Tests use synthetic account/bridge/provider data. Actual filesystem/Keystore durability and process interruption between the encrypted credential and SQLite archive commits remain outside these host checks. Full automatic access to the wallet/backpack and native replication of every HoYoLAB service are not implemented.
