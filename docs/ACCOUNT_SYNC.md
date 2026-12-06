# Automatic account data in Wishkeep 1.3.0

Wishkeep’s account connection reads the owner’s **Genshin Impact Global** data through the same service families used by HoYoLAB’s tools. After a successful connection, supported readings and current levels update without repeated manual entry. The app also calculates shortages for the upgrade the player selects.

**Implementation is not live-account verification.** No personal account was signed in during development, and no successful account sync on the user’s phone is claimed. The release’s actual host checks and package validation are recorded in [VERIFICATION.md](VERIFICATION.md). Missing access remains visible in the app; fixture values are not substituted for account data.

## Connect through the official page

1. In **Sync**, tap **Connect HoYoLAB**.
2. Sign in at the visible `https://www.hoyolab.com/home` page. Complete any password, verification, or CAPTCHA step directly on that first-party page.
3. Tap **Connect signed-in account**. Native code reads only allowlisted session fields from this app’s WebView, checks identity consistency, and requests the session’s linked game roles.
4. Select the Global role if several are available. A saved wish UID must match. Ownership is rechecked when a pending role is selected.
5. Inspect the separate notes, character, calculator, and wish results. An account may have only some capabilities.
6. If wish authorization is missing, the optional **HoYoverse account** button opens `https://account.hoyoverse.com/`. Sign in with the same account, then connect again. This may provide the stronger session but cannot be promised. Use the [history-link fallback](CONNECTING.md#history-link-fallback) if needed.

This is an **on-device first-party web sign-in**, not OAuth, a published third-party consent grant, or access granted by this chat. The official page has no Wishkeep JavaScript bridge. No custom password form, external-browser cookie reader, game-private-directory access, TLS interception, root, or CAPTCHA bypass is implemented. Cookie cleanup and its process-kill limitation are described in [Privacy](../PRIVACY.md).

HoYoLAB settings may need to permit the relevant owner-data access. Wishkeep shows the missing permission and links to official tools; it does not silently enable Battle Chronicle or calculator switches. Some sign-in methods or service challenges may not complete in the restricted WebView.

## Automatic capability table

“Returned” below means the authenticated service supplies the field and Wishkeep validates it. Optional fields can be absent. A source’s success does not establish that all other sources worked.

| Data | Implemented account behavior | Boundary in this release |
| --- | --- | --- |
| UID, server, nickname, Adventure Rank | Reads the linked Global game roles, selects/verifies the role, and displays its identity | A HoYoLAB numeric account ID is not substituted for a game UID; one wish-archive UID per installation |
| Original Resin | Reads current count, natural capacity, and recovery duration; supplies the timer and notification calculation | Count between reads is an estimate; later reads detect spending/refills; unavailable recovery data is not invented |
| Realm currency | Reads count, capacity, and recovery information when returned; Today displays the count/capacity | No realm-currency alert or continuous collection detection |
| Daily commissions | Reads completed/total and reward-claimed state; displays the returned summary | No full encounter-point interface or automatic reward claiming |
| Expeditions | Reads returned status and remaining time; Today counts expeditions marked ready | No separate expedition notification or in-game dispatch/claim action |
| Weekly boss discounts, transformer, partial Archon progress | Normalizes returned fields into the private notes snapshot | No dedicated quest tracker, transformer alarm, or full quest-state interface; do not describe these as complete game progress |
| Owned characters | Reads IDs, names, levels, rarity, and available element/constellation/friendship/ascension fields | Roster UI emphasizes character level and equipped weapon; absent fields stay unknown |
| Equipped weapons | Reads the equipped item and available level/refinement/ascension fields; supported levels fill the planner | A weapon must be attached to a returned character; choose the equipped copy when several match |
| Equipped artifacts | Retains returned artifact identifiers, names, rarity, raw 0–20 level, slot, and set summary | No account artifact-shortage planner, full stat optimizer, or inventory of unequipped artifacts; main/substat detail is not imported into this app’s normalized view |
| Ordinary invested talent levels | On selecting a character in Talent planning, requests calculator detail and uses returned group IDs and base levels | Only named, identifiable, upgradeable max-level-10 groups appear; one talent per account check; no guessed names or universal constellation subtraction |
| Upgrade material shortages | Requests the selected supported character/weapon/talent plan and shows required and still-needed quantities only when account material data is confirmed | Results are per plan, not every bag stack; missing capability or quantities fail visibly rather than becoming zero |
| Wishes and derived pity | Generates temporary wish authorization when the stronger cookie session is valid, then imports game-published records | Basic notes access alone is insufficient; history URLs remain a fallback; retained-history gaps/publication delays still apply |
| Farming dates and server reset | Uses the verified account server with the bundled material calendar | Weekday rules come from the catalog; the player still chooses goals/materials to be reminded about |
| Current Primogems and Fates | Unavailable | Explicit manual wallet only; monthly earnings or wish records are not treated as a spendable balance |
| Complete exact inventory or all unequipped gear | Unavailable | No claim of a complete bag export, universal material counter, or equipment scan |
| Exploration and achievements | Returned counters, region/subarea percentages and offerings in the toolbox | No per-object map completion or complete quest state |
| Active teams and all quests | No comprehensive import | Saved teams and checklist entries are personal plans; partial Archon notes do not establish complete quest state |
| Endgame records | Current/previous Abyss, Theater and Stygian summaries/details when shared | Available periods and detail depend on the service response |
| TCG | Returned player level and card-count summary | No individual card collection or match-history browser |
| Traveler's Diary | Verified role/server/month income and category breakdown | Earnings are not spendable Primogem/Mora balances |
| Calendar, news and web events | Account banner/event dates, bounded announcement feed and first 15 event listings | Official participation/reward actions and complete feeds stay on their services |
| Check-in | Last-reading claim status, claimed-day count and monthly reward calendar | Claiming is performed on the official check-in page |
| Goal, target level, alert threshold, AI question | Chosen by the player | These preferences are not account facts |

The official tools support Real-Time Notes and owned-character/equipment views; the [4.6 tools update](https://www.hoyolab.com/article/27626979) established inventory-aware enhancement differences, and the [5.1 update](https://www.hoyolab.com/article/34084039) added inventory synchronization to the official map. Those official capabilities do not imply that this integration exposes every field or reproduces the full official tools. [Detailed protocol sources](SOURCES.md#account-integration-in-120)

## Companion source behavior

The toolbox's 11 read sources keep independent status, busy flag, safe message, normalized data and last successful timestamp. Missing values remain missing; explicit zero remains zero. Failed refreshes retain the prior successful reading with its timestamp. Disconnect and verified role changes clear Chronicle sources. Automatic refresh checks each source's hourly eligibility; manually refreshing a selected view uses a native cooldown. No arbitrary endpoint, UID or cookie can be supplied through that bridge.

Diary requests validate the response UID, region and month. The calendar endpoint uses POST for a read-only response. Check-in uses GET status/reward requests and never calls the claim operation. News bodies stay bounded text, and unverified timezone text is not turned into countdowns. [Full source and feature coverage](HOYOLAB_COVERAGE.md)

## Wish authorization has a separate requirement

The maintained client documents requesting a wish authkey from valid **`cookie_token_v2`, `account_id_v2`, and `account_mid_v2`** cookies. Wishkeep implements that fixed request for the verified role. Basic `ltoken`/`ltoken_v2` access may provide notes or roster data without the stronger trio. [Authentication documentation](https://seria.is-a.dev/genshin.py/authentication/) · [Wish client reference](https://seria.is-a.dev/genshin.py/reference/clients/gacha/)

The app cannot guarantee that a given official sign-in flow issues all those cookies, that the service accepts them indefinitely, or that the account requires no later verification. It can request fresh wish authorization while an adequate session remains valid. It cannot authenticate from UID alone or reconstruct old records no longer returned by the service.

The generated authorization stays native and is saved in the encrypted history vault. Before records change the archive, the authenticated role, stored UID, and returned record UID are checked. A generated history request explicitly authorized for the verified game role can bind an empty archive without inventing records. A manually pasted history link must prove its own returned UID; when it returns no UID, it cannot borrow the HoYoLAB identity to verify an existing or linked account. Disconnecting the linked account removes a matching account-owned history credential while retaining saved wishes.

The linked HoYoLAB UID binds all history mutations even if the archive has never had records or has been cleared. Native cold-start initialization restores that binding before history operations. A different UID remains rejected until **Disconnect account**, and an incompatible retained wish archive must also be cleared deliberately. Erasing only the wish archive does not switch the linked account.

## Interpret material counts correctly

The account calculator’s `overall_consume` rows supply a requirement `num` and shortage `lack_num`. Wishkeep accepts an account material result only when the service returns the literal capability flag `has_user_info: true`. A false, missing, or incorrectly typed flag produces **unavailable**, even if quantities were returned. Wishkeep uses verified results for the **specific selected upgrade**:

| Service result | Meaning |
| --- | --- |
| 20 required, 7 still needed | The result credits 13 toward this plan and says 7 remain |
| 20 required, 0 still needed | The service credits enough for this plan; the actual bag stacks are not disclosed |
| Required or shortage field missing | The account result is unavailable; missing data is not assumed to be zero |

The interface shows required/remaining or **Enough**. Service credit can include craftable lower-tier materials; subtracting the shortage from the requirement is not proof of an exact item stack. A plan result can become stale after crafting, upgrading, farming, or spending. Refresh the material check for an updated response. Several independent plans can each credit the same inventory, so summing their remaining quantities is not a shared-inventory optimizer. Combined local goals deliberately total requirements before deductions. The [audit report](AUDIT-2026-12-06.md) records the capability check and its source evidence.

Character/equipped-weapon account checks support ordinary levels through 90. Named ordinary talent checks require an actual returned group identifier, invested level, a target through 10, and talent count 1. The native calculator rejects missing ascension rather than guessing; additional target-cap ascension and higher breakthroughs remain local-planner cases. Partially filled current-level EXP is not returned, so the local budget states that it starts at the level boundary.

## Source freshness and scheduling

Each source has a status, last successful timestamp, and fixed user-facing message. Failed refreshes retain previous data with its original successful timestamp. A top-level recent check does not make an older character/notes source fresh. A cached snapshot can be read offline, but cannot reveal changes after its reading.

The account job requests a roughly **15-minute** opportunity and normally refreshes deep roster/wish data about hourly. Opening the app can request a due reading. Explicit refresh is throttled to avoid rapid repeat requests. Character detail and selected-plan requests occur when the user selects the relevant upgrade, rather than fetching every detail continuously.

Version 1.3.0 treats saved cooldown/cache timestamps that lie in the future after a device-clock correction as expired, allowing a fresh check. Existing data timestamps remain visible; a clock correction does not make an old reading current.

The separate saved-history scheduler has its own hourly schedule and switch. Turning account auto-refresh off stops its scheduled reads, not an independently enabled history schedule. Turning history auto-refresh off prevents scheduled wish work, including account-driven background wish retrieval; explicit refresh remains available. **Disconnect history** and **Erase wish history** also pause that automatic wish switch without disconnecting HoYoLAB or clearing its UID binding. An explicit manual account refresh can still retrieve supported wishes. Disconnect both routes if no further authenticated requests are wanted.

Android controls actual job timing. Offline periods, Doze/manufacturer restrictions, force-stop, app termination, service rate limits, permission errors, and session expiry affect delivery. HoYoLAB may itself return delayed readings. No fixed polling interval is a guarantee of exact freshness or an instant notification. [Android JobInfo](https://developer.android.com/reference/android/app/job/JobInfo.Builder) · [Android alarm behavior](https://developer.android.com/develop/background-work/services/alarms)

## Resin calculation and reminder behavior

The latest valid notes reading supplies current resin, capacity, observed time, and expected full time. For a below-cap reading, the estimate uses the remaining recovery duration at an eight-minute rate, preserves the first partial interval, and clamps between the observed count and capacity. A clock rollback retains the observed amount. Missing recovery information fails validation. Over-cap readings are retained without natural growth.

The alert deadline is derived from that recovery timeline. After a threshold alert is acknowledged, later readings at or above the same threshold preserve acknowledgment; a later count below it permits the next crossing to notify. Account disconnect or UID change clears the old account reading. Notifications identify the source and capacity. Between reads, the estimate cannot know about unobserved spending or refills.

Without a connected account reading, the manual 0–200 timer remains available. Its first partial interval is unknown and a new reading is needed after changes. Farming days use the selected account server and catalog schedule; target materials and thresholds remain explicit preferences.

## Verification and recovery

A fixture, browser preview, host test, or compiled APK does not prove the official sign-in succeeds on a phone. A real test requires installing the APK, completing the first-party login, inspecting every source result, comparing readings with the game, and separately checking notifications. **This chat has no established remote control of the phone.**

Use [PHONE_TEST.md](PHONE_TEST.md) for local checks and [CONNECTING.md](CONNECTING.md) for recovery steps. Never put account cookies or temporary history authorization in a report. Use official account controls to revoke wider sessions if needed; Wishkeep’s Disconnect removes its local connection rather than logging every device out.
