# Wishkeep 1.3.4 no-paste update

Automatic Wish History now uses **official account sign-in** as its visible connection flow. The old manual history-link input is hidden; users cannot paste a URL in normal navigation. A previously saved connection can still refresh while valid. If the signed-in session supplies `cookie_token_v2`, `account_mid_v2`, and `account_id_v2` for the same verified role, Wishkeep can request a temporary read-only game-history key and import wishes without copying a URL. If the official session lacks that authorization, it must show **Sign-in required**; there is no supported way to manufacture those credentials from a UID alone. UIGF JSON backups remain available for historical recovery. Full verification is in [the 1.3.4 addendum](WISHKEEP-1.3.4-AUDIT-FOLLOWUP.md).

# Automatic account data in Wishkeep 1.3.1

Wishkeep’s account connection reads the owner’s **Genshin Impact Global** data through the same service families used by HoYoLAB’s tools. After a successful connection, supported readings and current levels update without repeated manual entry. The app also calculates shortages for the upgrade the player selects.

**Implementation is not live-account verification.** No personal account was signed in during development, and no successful account sync on the user’s phone is claimed. The release’s actual host checks and package validation are recorded in [VERIFICATION.md](VERIFICATION.md). Missing access remains visible in the app; fixture values are not substituted for account data.

## Connect through the official page

1. In **Sync**, tap **Connect account for automatic import** in the Automatic Wish History card.
2. Sign in on the visible official Genshin page at `https://genshin.hoyoverse.com/en/gift`. Complete any password, verification, or CAPTCHA step directly on that first-party page. No code redemption is needed or performed by Wishkeep. The screen also provides **HoYoLAB** and **HoYoverse account** routes for the same account.
3. Tap **Connect signed-in account**. Native code reads only allowlisted session fields from this app’s WebView, checks identity consistency, and requests the session’s linked game roles.
4. Select the Global role if several are available. A saved wish UID must match. Ownership is rechecked when a pending role is selected.
5. With **Automatic wish import** enabled, supported authorization starts the first import without a separate import command. A previously paused preference remains paused; choose **Resume automatic import** when ready. Inspect the wish card and the separate Notes, character, and calculator results. An account may have only some capabilities.
6. If wish authorization is missing, use **Authorize wish access** and the **Genshin sign-in for automatic wishes** or **HoYoverse account** route with the same account, then connect again. Neither route is guaranteed to supply the stronger session for every account. No URL-paste fallback is shown in 1.3.4. Retry the official sign-in and complete verification if the account session lacks wish credentials.

**Connect HoYoLAB** remains available in the game-account section for account readings and starts at `https://www.hoyolab.com/home`. Successful Notes access is not a prerequisite for wish import, and successful Notes access does not itself establish wish access.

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
| Wishes and derived pity | Imports automatically after supported authorization when enabled; reuses valid saved access and renews an expired key through an adequate linked session; checks independently of Notes | Basic Notes access alone is insufficient; a history URL is the secondary fallback; retained-history gaps, publication delays, and Android scheduling still apply |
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

The app cannot guarantee that the Genshin gift page, HoYoverse account page, or another supported official sign-in flow issues all those cookies, that the service accepts them indefinitely, or that the account requires no later verification. The gift-page route is used for visible sign-in; Wishkeep does not submit a redemption code. An adequate session can request fresh wish authorization while it remains valid. A UID alone cannot authenticate an account, and old records no longer returned by the service cannot be reconstructed.

The first authorized import is automatic when its preference is enabled. Subsequent checks reuse the saved history credential before requesting another one. An expired history key is regenerated only when the linked session supports that request; otherwise the card asks for official sign-in or a replacement fallback link. A basic or unavailable Notes session does not block a valid saved history credential. There is no unattended password entry, CAPTCHA bypass, or guaranteed permanent session.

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

Account readings request a roughly **15-minute** opportunity and normally refresh deep roster data about hourly. Wish imports have an independent lifecycle: supported connection can start the first import, app opening requests a due wish check, and a separate job requests **15-minute** periodic opportunities. The same wish preference controls account-generated and saved-link imports. A denied, disabled, or failed Notes source does not prevent authorized wish work. Character detail and selected-plan requests occur when the user selects the relevant upgrade.

Saved cooldown/cache timestamps that lie in the future after a device-clock correction are treated as expired, allowing a fresh check. Existing data timestamps remain visible; a clock correction does not make an old reading current.

**Automatic wish import** controls initial, foreground-due, and background automatic wish work. Turning **Auto-refresh HoYoLAB readings** off stops scheduled account readings while an enabled wish schedule continues. **Disconnect history** and **Erase wish history** also pause automatic wish import without disconnecting HoYoLAB or clearing its UID binding. Account refresh, reconnecting, app reopening, and background jobs do not override an explicit pause. **Resume automatic import** enables it deliberately. **Check for new wishes** performs an explicit wish-only refresh when authorized, subject to a short cooldown, and does not turn automatic import back on. Disable both switches to stop both scheduled routes.

The Automatic Wish History card distinguishes **waiting**, **importing**, **ready**, **paused**, **authorization required**, and **error**. Its last successful import is retained when a later check fails. An eligibility timestamp means a check can be attempted from that time; it is not an Android appointment or a promise that new wishes will be available.

### Wish state and bridge contract

`AccountController` publishes `wishImport` separately from Notes status. The interface consumes only safe metadata:

| Field | Meaning |
| --- | --- |
| `status` | `paused`, `waiting`, `importing`, `ready`, `sign_in_required`, or `error` |
| `message` | Native progress or recovery guidance, rendered as text |
| `source` | Verified credential provenance: `account`, `history_link`, or `none` |
| `automatic` | The existing history automatic-import preference |
| `canRenew` / `needsSignIn` | Whether the linked session can request wish authorization / whether player sign-in is required |
| `lastSync` / `nextCheckAt` | Last successful import / earliest next eligibility, in epoch milliseconds; zero when unavailable |
| `busy` | A wish import is running; other import controls are locked while an enabled automatic preference can still be switched off to cancel; no invented percentages |

`connectWishAccount()` opens the official wish-access sign-in route. `refreshWishHistory()` and the compatible `sync()` entry point request an explicit wish-only refresh. `setAutoSync(boolean)` remains the single automatic-wish preference. Native scheduling starts eligible work; rendering state in JavaScript does not trigger network work or expose cookies/history credentials. [Native eligibility policy](../app/src/main/java/com/wishkeep/app/WishAutoImportPolicy.java) · [Account controller](../app/src/main/java/com/wishkeep/app/AccountController.java) · [Android bridge](../app/src/main/java/com/wishkeep/app/MainActivity.java)

Android controls actual job timing. Offline periods, Doze/manufacturer restrictions, force-stop, app termination, service rate limits, permission errors, and session expiry affect delivery. HoYoLAB may itself return delayed readings. No fixed polling interval is a guarantee of exact freshness or an instant notification. [Android JobInfo](https://developer.android.com/reference/android/app/job/JobInfo.Builder) · [Android alarm behavior](https://developer.android.com/develop/background-work/services/alarms)

## Resin calculation and reminder behavior

The latest valid notes reading supplies current resin, capacity, observed time, and expected full time. For a below-cap reading, the estimate uses the remaining recovery duration at an eight-minute rate, preserves the first partial interval, and clamps between the observed count and capacity. A clock rollback retains the observed amount. Missing recovery information fails validation. Over-cap readings are retained without natural growth.

The alert deadline is derived from that recovery timeline. After a threshold alert is acknowledged, later readings at or above the same threshold preserve acknowledgment; a later count below it permits the next crossing to notify. Account disconnect or UID change clears the old account reading. Notifications identify the source and capacity. Between reads, the estimate cannot know about unobserved spending or refills.

Without a connected account reading, the manual 0–200 timer remains available. Its first partial interval is unknown and a new reading is needed after changes. Farming days use the selected account server and catalog schedule; target materials and thresholds remain explicit preferences.

## Verification and recovery

A fixture, browser preview, host test, or compiled APK does not prove the official sign-in succeeds on a phone. A real test requires installing the APK, completing the first-party login, inspecting every source result, comparing readings with the game, and separately checking notifications. **This chat has no established remote control of the phone.**

Use [PHONE_TEST.md](PHONE_TEST.md) for local checks and [CONNECTING.md](CONNECTING.md) for recovery steps. Never put account cookies or temporary history authorization in a report. Use official account controls to revoke wider sessions if needed; Wishkeep’s Disconnect removes its local connection rather than logging every device out.
