# Using Wishkeep 1.3.1

**Traveler’s Journal** is the B redesign: a light paper surface, green controls, clear source labels, character/weapon art, and short animations that respect reduced-motion preferences. The main navigation is **Today**, **Wishes**, **Enhance**, **Ask AI**, and **Sync**; the header bell opens Reminders. Bundled pictures and the local planner work offline. [Artwork attribution](../third-party/ARTWORK.md)

## The companion toolbox

Open **Today → More of your adventure**. The five main navigation buttons stay in place; the toolbox has seven secondary tabs:

| Tab | What you can do |
| --- | --- |
| My account | Switch among exploration/progress, current/previous Abyss, Theater, Stygian, TCG, Diary, announcements, web events and check-in status. Refresh a view separately; status and last successful time remain visible. |
| Teams | Save up to 20 lineups of one to four unique characters, filter matched owned characters, add notes, edit/delete, open a member's upgrade plan or prepare an unsent team question. |
| Catalog | Search 128 characters and 243 weapons, filter rarity/element, inspect material families, open a planner and add supported rotating-domain reminders. The catalog date is visible. |
| Calendar | Combine account banner/event dates with up to 40 personal dates. Filter current/all/personal entries. Hand a date to an installed calendar app for review and reminder selection. |
| Checklist | Keep up to 60 daily, weekly or one-time tasks. Daily/weekly completion follows the selected server's 04:00 reset, with Monday as week start. Add a starter set and request the Android widget. |
| Map & guides | Open the official map/wiki and save up to 40 public guide/route links with offline notes. |
| HoYoLAB | Open 12 clearly labeled official services and export/import the separate companion workspace. Import requires replacement confirmation and rejects stale or malformed files. |

Local teams are plans, not active parties imported from the game. Personal task checkboxes do not claim rewards or overwrite game progress. Diary totals are earned income, not current wallet balance. Check-in and daily-income values describe the timestamped reading. News/web-event times with an unknown offset stay as publisher text rather than invented countdowns.

The status widget shows estimated resin, reading age, selected available domain materials and next reset. Android may delay updates. Refresh opens Wishkeep and uses its normal account refresh controls. The widget omits profile identifiers and is not a continuously live game monitor.

Companion data is stored in a separate encrypted native workspace. Demo hides saved entries and unfinished drafts; its edits are temporary, and account/file/widget/calendar/external actions are disabled. Exit Demo to restore the personal drafts. The companion backup includes user-written notes and links but does not automatically include credentials, account snapshots or wish records.

[Full HoYoLAB coverage and remaining gaps](HOYOLAB_COVERAGE.md)

## Connect the account first

Open **Sync → Connect account for automatic import**, sign in on the visible official Genshin page, then tap **Connect signed-in account**. The native app verifies the returned Global game roles. Choose the appropriate server if prompted. An existing wish archive must match the UID. The page starts at `https://genshin.hoyoverse.com/en/gift`; no redemption code is needed or redeemed by Wishkeep. **Connect HoYoLAB** remains available for account readings. [Step-by-step connection guide](CONNECTING.md)

Read the source rows under **What is available from the account**. Notes, owned characters, calculator access, and wishes can succeed or fail independently. A saved or expired reading keeps its timestamp. “Not shared” is not zero. The complete account scope and limitations are in [ACCOUNT_SYNC.md](ACCOUNT_SYNC.md).

Leave **Auto-refresh HoYoLAB readings** on for best-effort scheduled resin and other account reads. **Automatic wish import** is separate: unavailable Notes or disabled account-reading refresh must not prevent authorized wish imports.

## Let wish history import automatically

With **Automatic wish import** enabled, a supported verified session starts the first import after connection. Wishkeep then checks when the app opens and work is due, plus requested **15-minute** background opportunities. It reuses valid saved history authorization and can renew an expired key through an adequate linked session. The native schedule controls actual requests; the interface does not invent progress, timestamps, or imported records.

The official sign-in must supply the supported additional wish credentials. Neither a UID nor a basic HoYoLAB session guarantees that access, and the Genshin or HoYoverse sign-in route may still leave it unavailable. If asked, choose **Authorize wish access** and finish the official verification. **Use a history link instead** contains the secondary game-generated URL fallback. Connecting that link once permits automatic reuse while it stays valid. [Authorization and renewal requirements](ACCOUNT_SYNC.md#wish-authorization-has-a-separate-requirement)

| Wish card result | What it means |
| --- | --- |
| Importing | Native wish work is running; wait for its actual result |
| Waiting / ready | Automatic import is enabled and access is available or a due check is pending; the last successful import identifies freshness |
| Paused | Automatic work is off; choose **Resume automatic import** deliberately |
| Authorization required | Complete official sign-in or provide a valid fallback link |
| Needs attention | Read the native error and retry when appropriate; a prior successful import keeps its timestamp |

An eligibility time is the earliest another check may start. Android battery/network policy and the game's publication delay can postpone visible changes. **Check for new wishes** requests a wish-only refresh, subject to a short cooldown. It does not enable a paused automatic preference. Disconnecting history or erasing the archive pauses automatic imports, and later account refreshes, sign-ins, app openings, and scheduled jobs preserve that pause. A fresh sign-in may be needed when the stored account session expires; automatic import does not mean unattended login.

## Start with Today

The journal groups the next server reset, estimated resin, selected farming materials, saved upgrade goal, and wish summary. A connected account also supplies commission progress, expeditions marked ready, realm currency, and owned-character count when those fields are returned. The screen identifies the latest read time; these values do not establish continuous live monitoring.

Account server selection sets the reminder calendar. Images come from the bundled catalog, so an account-owned character added after that snapshot can have data without a matching local picture or recipe.

The wish budget is explicitly **manual**. Current Primogem and Fate balances are not exposed by this integration; an unsaved wallet shows **Balance not available**. If you enter a wallet, Intertwined and Acquaint Fates stay separate and the budget uses 160 Primogems per Fate. A budget cannot be spent on two banners at once. A comparison with a five-star limit requires reliable pity and does not infer a featured guarantee or predict luck.

Nonempty JSON wish imports retain a possible-gap flag because a backup cannot establish complete continuity. A known rarity reset in an imported file does not make its pity exact; look for **≈** or **≥** and the history notice. Subsequent live refresh keeps that conservative flag, and the pity-based budget remains unavailable while it is set. Export still retains all accepted records.

## Calculate an upgrade from account data

1. Open **Enhance** and choose a named Character, Weapon, or Talent supported by the bundled catalog.
2. If the entity matches the owned roster, its known current level fills automatically. For a weapon equipped by several characters, choose which equipped copy to upgrade.
3. For Talent, wait for the account calculator’s invested levels, choose a **named verified talent**, and set talent count to **1**. Display levels from Battle Chronicle can contain constellation bonuses; those are not substituted for invested levels.
4. Choose the target. The **What you still need** panel automatically checks the supported upgrade against the account once the selection is ready.
5. Read the returned **required** and **still needed** quantities after the service confirms account material access. **Enough** means the service credits enough for this plan; that credit can include craftable items and does not reveal an exact bag stack.
6. Use **Remind me to farm** for a matching domain material you still need. This adds a reminder selection; it does not farm or spend resources.

The character and equipped-weapon account route supports ordinary levels through 90. Ordinary named talents use the actual calculator group identifier and invested level, through level 10. Missing ascension, missing talent identification, unsupported current levels, unavailable calculator permission, and invalid targets produce an explicit limitation rather than guessed requirements. An extra ascension at an exact target cap is not verified through this route; use an appropriate higher target or the local cap-aware planner.

Account sources do not supply partially filled EXP in the current level. The local calculation beneath the account panel therefore starts at the level boundary and labels that budget assumption. When an ascension state is absent, a local checkbox remains a manual assumption. The account material result is shown separately and is not overwritten by entered local inventory.

If a calculator response omits account material data, the account result is **unavailable** rather than **Enough**. Check inventory access in the official HoYoLAB calculator and refresh. Wishkeep does not enable that permission automatically.

## Use the local calculator

The local calculator remains available without an account and for unsupported account cases:

1. Choose Character, Weapon, Artifact, or Talent and an entity where applicable.
2. Enter current/target levels and ascension-cap choices. A supported connected account can lock known current fields to the returned reading.
3. Enter any local EXP progress and owned resources the selected mode permits. Material **Have** fields are manual planning inputs.
4. Select **Calculate enhancement** to see EXP, Mora, named materials, and assumptions.

The pinned catalog has 128 character entries, 243 weapons, and 122 ordinary talent recipes. Special Traveler talent recipes remain unsupported; Traveler character ascensions are supported. Character breakthrough steps above 90 are offered at 95 and 100. Weapon support covers rarities 3–5; artifact caps follow rarity. [Sources and formulas](SOURCES.md#enhancement-catalog-and-provenance)

Local talent plans can budget one, two, or three talents with identical current/target levels; differing talent levels should be separate plans. This aggregate mode is separate from the account check for one specific verified talent. Character ascension is also a separate calculation.

Feeding budgets include the stated consumable mix and ascension-cap overflow. Weapon refunds and events can change actual costs. Artifact results use baseline EXP, excluding random bonuses and enhanced-fodder discounts. A local inventory deduction is not proof that the game currently holds that quantity.

## Save goals

**Saved plans** stores up to 20 explicitly named upgrade goals on this installation. A plan retains its local selection, levels, ascension choices, progress, and entered inventory. Reopen, replace, copy, or delete a plan using those controls. Unfinished edits remain a draft, and demo cannot overwrite device plans.

The combined-goals panel sums selected plans’ requirements **before inventory deductions**, so the same entered stack is not credited repeatedly. Overlapping upgrades still count separately. Account material checks are tied to a particular selection and fresh service response; saved goals are not a synchronized shared-inventory optimizer.

## Choose farming reminders

1. Open the header bell or **Farming & resin reminders** from Enhance.
2. With an account connected, use its server-derived calendar. Without one, select America, Europe, Asia, or TW/HK/MO manually.
3. Search for a talent-book or weapon-domain material, or add one from a plan’s reminder action.
4. Enable farming notifications and allow Android notifications when requested.

The app shows each selected material’s days, today’s availability, and the next reminder. It groups eligible materials into one notification and supports up to 30 selections. Remove materials when finished or pause the master switch. Farm choices are goals you select; the app does not infer every farming priority from the account.

The game day changes at 04:00 in the server’s fixed timezone. Sunday is included for these domain materials. Displayed dates use the phone’s local time. Adding a material already available today updates the screen immediately; its next scheduled alert is an eligible future reset. Boss drops and local specialties are not assigned an invented rotating domain calendar. [Calendar sources](SOURCES.md#farming-calendars-and-resin-reminders)

## Resin readings and alerts

With available account notes, the latest count and recovery time fill automatically and the current-value input is protected from manual overwrite. Choose a threshold and enable the alert, then select **Save alert settings**. **Refresh account** obtains a new reading after spending or refilling; a later scheduled read can also update it.

Between reads, resin is estimated from the service’s recovery time, preserving the first partial eight-minute interval. The count stops naturally increasing at the returned capacity. Returned over-cap readings up to the app’s supported bound remain visible without invented growth. The timestamp and source status distinguish a current response from cached data.

A threshold alert is acknowledged once and stays acknowledged across fresh readings at or above that threshold. A later actual reading below it resets the acknowledgment. Changing the alert preference can establish a new alert. On account disconnection or UID change, the old account reading is cleared so it cannot become another account’s estimate.

Without an account reading, the manual fallback accepts a count from 0 to 200. Save a new manual reading after spending or refilling. It adds one resin per eight minutes up to 200, but cannot know the first partial interval. An already-reached threshold can alert immediately. Manual over-cap input is not supported. [Official resin reference](https://support.hoyoverse.com/hc/en-us/articles/50333934832537-Effective-Resin-Management)

### If notifications do not arrive

Use **Allow notifications** or Android’s app/channel settings. Choices stay saved if permission is denied. Schedules are restored on reopening, reboot, app update, and clock/timezone changes. Android inexact alarms and manufacturer battery policies can delay delivery; force-stopping the app prevents normal background work until it is reopened. No exact-alarm permission is requested. [Android alarms](https://developer.android.com/develop/background-work/services/alarms)

## Ask AI

The included relay uses OpenAI’s Responses API, two read-only context tools, and optional web search. No hosted service or provider quota is bundled. Follow [server/README.md](../server/README.md), deploy the relay behind HTTPS, and enter its URL and separate app token under **Ask AI → Connection**. Keep the provider key on the server.

Ask open-ended player questions. **Share wish summary** optionally attaches aggregate counts/pity without UID or history authorization. **Ask AI about this plan** explicitly attaches the local calculated plan. Account linking does not automatically attach the account snapshot, roster, resin, or material-shortage response. The assistant cannot act in the game.

Web search is disabled by default on the relay; enable it if current banners or new mechanics should be researched. Without current retrieval, fresh facts are not guaranteed. Answers and source links still need judgment. Clear chat removes the saved conversation and pending reply; AI Disconnect removes relay settings while retaining chat until cleared. Model requests may incur usage costs; local calculations and reminders do not require model calls.

Demo hides personal AI chat, the unsent question draft, and connection settings, and disables AI actions. Exit Demo to return to the personal interface. The stored conversation and settings are retained unless explicitly cleared or disconnected.

## Check the installed phone and protect data

Use **Sync → Test this phone → Run phone checks**, then the separate test-notification control. A report excludes credentials and personal account data. It does not test a real sign-in or prove scheduled delivery. [Phone guide](PHONE_TEST.md) · [Completed verification](VERIFICATION.md)

Version 1.3.1 uses versionCode 7. Android updates require a compatible package/signature. **Export JSON** backs up wishes only; it excludes sessions, account snapshots, chat, reminders, plans, and wallets. Uninstalling or clearing storage removes local data. Disconnect history and Erase wish history pause automatic wish import; only a deliberately requested wish check or resuming the preference can import again when access is available. The linked UID still binds an empty or cleared archive, including after restart. Disconnect the account before importing another UID, and clear an incompatible retained archive deliberately. [Privacy and controls](../PRIVACY.md)
