# Wishkeep 1.3.2 — Phone diagnostic release correction

Date: **7 December 2026**. This patch corrects a real version mismatch found while preparing the requested phone test. The prior automatic-import work and evidence remain in [VERIFICATION-v1.3.1.md](VERIFICATION-v1.3.1.md).

**No physical phone, emulator or live HoYoLAB session was connected.** The available environment had no Android control connector, ADB binary or USB passthrough. User authorization was already present, but it did not supply a device connection. Installation, official sign-in and real phone results remain unperformed.

## Finding and correction

The old frontend diagnostic compared Android's installed package version against a hardcoded `1.2.1`, while the released APK was `1.3.1`. Its browser fixture also used `1.2.1`, so that host test passed despite the real package mismatch. This would incorrectly fail the bridge probe on the newer installed app.

The interface now reads one validated `wishkeep-version` HTML metadata value and compares it with Android's actual package version. Missing, malformed, duplicate or genuinely mismatched versions cannot pass. The focused browser test uses current packaged metadata, retains a different-native-version case, and checks missing/malformed metadata plus restoration.

An independent release gate compares `app/build.gradle` with the bundled metadata, footer and Node package manifests. The preview builder reads its APK name/version/code from that gate instead of maintaining another hardcoded release. The packaged-asset verifier also reads the actual APK manifest with SDK `aapt2`, requiring the correct application ID, version name and version code before release artifacts are accepted.

Android Gradle Plugin now generates `BuildConfig`; the direct preview builder and desktop Java runner generate the same required release constants from the verified Android configuration. Wish-history exports and Wishkeep User-Agent headers use `BuildConfig.VERSION_NAME`. The upstream account protocol's separate `x-rpc-app_version` is unchanged.

## Verified preview package

| Item | Observed value |
| --- | --- |
| APK | `Wishkeep-v1.3.2-preview.apk` |
| Application ID | `com.wishkeep.app` |
| Manifest release | 1.3.2, version code 8 |
| Minimum Android | Android 8.0 / API 26 |
| Compile / target SDK | 35 |
| Size | 9,810,597 bytes |
| APK SHA-256 | `f867698fa1f1ab0846efa8a30884bfe215a7b5553d4d7d18a27b43fdd54d5fae` |
| Signing certificate SHA-256 | `d7825a3370782ef895fa427e68af693b3a678a6ecda304f4906725c1c1d78565` |
| Signature and alignment | v2/v3 signatures and ZIP alignment passed |
| Source/package identity | All 395 assets matched; compiled package version matched the independently checked frontend/build configuration |

The preview keeps the previous signing certificate. The direct SDK path compiled 42 application Java files plus generated `R.java` and `BuildConfig.java`. Compilation/signature verification does not establish installation or runtime behavior on a phone.

## Focused local checks

| Check | Result |
| --- | --- |
| History/core regressions | 78 assertions passed, including exported release provenance |
| Phone diagnostic browser suite | 10 scenario groups passed; zero JavaScript errors and zero overflow reports |
| Release-gate negative checks | Correct metadata accepted; stale, missing, duplicate and inconsistent release metadata rejected in temporary fixture copies |
| APK manifest and assets | Passed, including 128 character images, 243 weapon images and three offline notices |
| SDK compilation/signing | Passed |
| Whitespace checks | `git diff --check` passed |

Portable results: [diagnostic scenarios](phone-fix-v1.3.2/diagnostics-ui.json) and [manifest/assets](phone-fix-v1.3.2/assets.json). The diagnostic still distinguishes local probes from live account access, live AI and delayed background execution; those network/device outcomes are not converted into passes.

## GitHub gate and phone handoff

The complete [Android workflow](../.github/workflows/android.yml) runs an inventory of **931 arithmetic/protocol assertions, 86 browser scenario groups and 15 mock-relay groups**, plus recipe/journal checks, Gradle assembly, lint and packaged-manifest/asset verification. These totals describe the configured complete gate; the focused local results are above. Check the [Actions run for the exact source commit](https://github.com/manula961/wishkeep/actions) for its observed outcome rather than relying on an earlier release's build.

On the installed app, use **Sync → Test this phone → Run phone checks**, then **Copy report** or **Save report** to share the result. For actual wishes, use **Sync → Automatic Wish History → Connect account for automatic import**, complete the official sign-in, and choose **Connect signed-in account**. The [phone acceptance guide](PHONE_TEST.md) covers the remaining checks. No report is uploaded automatically, and a diagnostic report contains no account cookies or history authorization link.
