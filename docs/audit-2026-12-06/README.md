# Portable audit evidence — 6 December 2026

The audited application/test/workflow commit `ff45ac03c5ba51b3393a19ffa9398667b97d008c` passed [GitHub Actions run 47630672322](https://github.com/manula961/wishkeep/actions/runs/47630672322). [ci-result.json](ci-result.json) records the completed run, verified report artifact, and triaged 0-error/18-warning lint result.

These reports record the local Wishkeep 1.2.1 audit. They contain synthetic fixture outcomes and build metadata, with no account secrets, raw axe HTML or workspace screenshot paths. Read [VERIFICATION.md](../VERIFICATION.md) for scope and limits and [TESTING.md](../TESTING.md) for runner commands.

| Evidence | Contents |
| --- | --- |
| [automated-checks.json](automated-checks.json) | 562 numbered assertions, 68 browser groups, 15 mock relay groups and additional catalog/arithmetic coverage |
| [build-verification.json](build-verification.json) | Exact SDK preview identity, signatures, asset inventory and explicit untested phone/account boundaries |
| [ui-results.json](ui-results.json) | 12 core UI groups |
| [feature-results.json](feature-results.json) | 20 planner, reminder and AI UI groups |
| [journey-results.json](journey-results.json) | 5 Today/wallet UI groups |
| [diagnostics-ui-results.json](diagnostics-ui-results.json) | 9 diagnostic/artwork UI groups |
| [account-ui-results.json](account-ui-results.json) | 17 account UI groups using synthetic native fixtures |
| [privacy-timing-results.json](privacy-timing-results.json) | Final 5 privacy, clock, offline-notice and keyboard groups |
| [privacy-timing-before-after.json](privacy-timing-before-after.json) | The same 3 privacy/clock scenarios failing before their fixes and passing afterward |
| [account-before-after.json](account-before-after.json) | Two compiled native fixture comparisons |
| [accessibility-summary.json](accessibility-summary.json) | Compact final 13-state axe scan, keyboard probes, verified contrast values and manual-review limits |

Browser reports exercise the bundled frontend with a mock bridge. Native protocol fixtures do not execute Android services or live HoYoLAB requests. Mock relay tests make no model-provider call. No physical phone or emulator was exercised. Same-commit GitHub Actions status is separate from these local results.

The older JSON reports in the parent `docs` directory and [VERIFICATION-v1.2.0.md](../VERIFICATION-v1.2.0.md) are preserved historical evidence.
