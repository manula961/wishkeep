# Product comparison and Wishkeep 1.3.0

**Public sources checked: 6 December 2026.** This compares published capabilities and the implemented Wishkeep scope. It is not an independent security audit, a measured usability study, or proof that Wishkeep is better in every respect. No competitor account or live Wishkeep account was connected for this review.

The verified name is **ARCHON.MOE**, at [archon.moe](https://archon.moe/), likely the intended “Archone.moe.” “Gacha Log” is ambiguous: the identifiable publisher listing below is an iPhone app and may not be the product intended.

| Product | Published capabilities | What Wishkeep 1.2 offers and still lacks |
| --- | --- | --- |
| [ARCHON.MOE](https://archon.moe/) | Account-synced cross-device wish history, multiple regions/accounts, pity and featured-result statistics, and a banner timeline | Wishkeep combines a local Android archive with upgrade planning, account readings, and reminders. It has one local wish UID and no automatic cross-device archive sync, and does not infer featured results from names. |
| [Paimon.moe](https://paimon.moe/) | Wish tracking, calculators, task/calendar/reminder tools, and broad databases. Its [wish page](https://paimon.moe/wish) describes reimporting for updates and browser storage with optional Google Drive backup. Its [original repository](https://github.com/MadeBaruna/paimon-moe) is public and MIT licensed. | Wishkeep provides native Android scheduling, conditional account-generated wish authorization, and a connected journal workflow. Its local recipe/art catalog credits Paimon.moe; calculators and farming tools are established features, not unique inventions. |
| [HoYoLAB](https://www.hoyolab.com/) | Official [Real-Time Notes and character tools](https://www.hoyolab.com/article/1680746), [resin widgets](https://www.hoyolab.com/article/13576728), [inventory-aware calculations](https://www.hoyolab.com/article/27626979), and [map inventory synchronization](https://www.hoyolab.com/article/34084039) | Wishkeep now reads supported owner data from those service families, adds local history and its chosen journal interface, and combines plans with reminders. HoYoLAB remains the official source with broader maps/community/tools and account flows. Wishkeep is an independent limited integration. |
| [Gacha Log: Pull Counter — possible match](https://apps.apple.com/sg/app/gacha-log-pull-counter/id6825701642) | Publisher YUUKI MICHITA lists manual +1/+10 entry, configurable pity, chase goals, a gallery, Live Counter, file export, and optional paid cloud backup | Wishkeep targets Genshin Global’s published history and selected HoYoLAB account readings. The listing does not establish an Android version or that this is the intended competitor. |

Older retention wording on a tracker page is not used as proof of the game’s current record-retention policy. Published features and terms can change.

## What changed in 1.3

Wishkeep now includes a seven-tab companion toolbox, 11 separate account-read sources, exploration/endgame/Diary/TCG views, account calendar/news/check-in previews, local teams, reusable tasks, guide/route notes, personal dates, encrypted workspace backups and a native status widget. Team/catalog actions connect to the existing upgrade planner and farming reminders; the team AI action prepares a question without sending it.

The [HoYoLAB coverage matrix](HOYOLAB_COVERAGE.md) distinguishes native implementation from official links. Map datasets/pin sync, social posts/messages, deck sharing, character voices, campaign rewards and other games are not claimed as native features. Official service access is useful but is not feature parity. No measured claim that Wishkeep outperforms HoYoLAB is made.

## Foundations added in 1.2

| Addition | Practical benefit | Boundary |
| --- | --- | --- |
| **Traveler’s Journal B redesign** | A consistent paper-and-green interface, artwork, quiet animations, saved-goal card, and mobile layouts across the main screens | Visual quality is not proof of a measured usability advantage; real phone feedback is still needed |
| **Account-derived readings** | Supported resin, server, daily activity, character, and equipped-item data no longer need repeated manual entry | Service permissions, session expiry, response delays, and unavailable fields remain visible |
| **Conditional automatic wish authorization** | A valid stronger account session can generate temporary history authorization | A basic HoYoLAB login alone is insufficient; the history-link fallback and future sign-ins may still be needed |
| **Account material checks** | Selected upgrades show requirements and shortages against the account’s available materials | A sufficient balance is a lower bound, not a full bag export; multiple plans can credit the same inventory |
| **Verified talent input** | A named returned talent group supplies its invested level for a single-talent account check | Unsupported or unnamed groups are not guessed; Chronicle display bonuses are not treated as invested levels |
| **Account-aware resin alerts** | Recovery-time estimates preserve partial intervals and retain acknowledgment across polls above a threshold | Android can delay alerts; spending/refills are detected only on a later successful reading |

The intended advantage is the number of steps needed to move from **an owned character → an upgrade target → remaining materials → a farming reminder**, alongside a portable local wish archive. The local calculator, explicit manual fallback, saved goals, and optional contextual AI remain available. The AI still needs the configured relay and model service.

## Limits that remain

Wishkeep does not expose a complete exact inventory, all unequipped equipment, current spendable Primogem/Fate balances, complete quest state or active in-game teams. Returned exploration and achievement summaries are available in 1.3, but do not establish object-by-object map completion. Per-plan material results must not be represented as every owned stack. Optional wallet values are manual, and an unset wallet displays unavailable rather than a fabricated synced zero.

The account integration uses community-documented fixed service requests and first-party web sign-in; it is not a published OAuth integration or official endorsement. A UID is not authorization. A valid session is required, and the app cannot restore wishes that the service no longer returns.

The catalog and 371 bundled pictures are pinned data, not an automatically updated game database. Special Traveler talent recipes and account artifact-shortage planning remain outside scope. Account-derived current-level inputs do not reveal partially filled EXP. An external AI can be wrong, and current answers depend on retrieval being enabled.

**Successful live login and sync on the user’s phone have not been verified.** Source checks and APK validation establish narrower facts, recorded in [VERIFICATION.md](VERIFICATION.md). [ACCOUNT_SYNC.md](ACCOUNT_SYNC.md) is the exact automatic-capability contract; [FEATURES.md](FEATURES.md) describes the implemented controls.
