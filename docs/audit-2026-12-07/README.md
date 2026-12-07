# Wishkeep 1.3.3 audit evidence

This directory contains portable results for the 7 December 2026 audit of baseline `35e9665a138f48962d54c2bb3df8be6bd333a07d` and its 1.3.3 fixes.

- `ci-result.json` and `lint-warning-review.json`: successful exact-commit workflow, digest-verified artifact, all eight CI UI reports and the 19 retained warnings.
- `automated-checks.json`: counted host inventory, device-access limits and scoped credential-pattern review.
- `build-verification.json`: compiled-manifest release, pinned artwork/notices, exact APK/source asset equality and preview APK SHA-256.
- `ui-audit-summary.json`: final UI file hashes, eight-suite group inventory, verification sequence, fixes and scan qualifications.
- Eight UI result JSON files: latest successful functional checks on the bundled interface.
- `core-accessibility-results.json` and `companion-accessibility-results.json`: 28 scans, including retained manual-review incompletes.

Browser fixtures use a synthetic native bridge. Reminder runtime fixtures use explicit host platform/storage doubles. Relay fixtures use a mock provider. None proves that the app was installed on the user's phone or that a live account, AI service or Android background notification succeeded.

The [audit](../AUDIT-2026-12-07.md) explains each finding and how it was verified. The [release record](../VERIFICATION.md) identifies the final artifact and matching CI evidence. Historical release results were not substituted for this release's results. Screenshots and transient build output are not required to interpret these portable records.
