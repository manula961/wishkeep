# HoYoLAB coverage in Wishkeep 1.3.1

Reviewed **6 December 2026** against the official [HoYoLAB tool overview](https://www.hoyolab.com/article/1680746), [Genshin toolbox](https://www.hoyolab.com/home/genshi), [calendar widget description](https://www.hoyolab.com/article/30023599), and [publisher's Android listing](https://play.google.com/store/apps/details?id=com.mihoyo.hoyolab).

Wishkeep 1.3.1 includes the Genshin companion and independent automatic wish imports. The distinction below is part of the shipped product: **native** means implemented inside Wishkeep; **official access** means a labeled button opens HoYoverse's service; **not implemented** means the capability is absent. Opening a page does not establish that an account is signed in or that a reward was claimed.

## Capability matrix

| HoYoLAB capability or related workflow | Wishkeep 1.3.1 | Exact boundary |
| --- | --- | --- |
| Official account sign-in and Global game-role selection | Native connection flow using visible first-party pages | Not OAuth or official third-party approval; live sign-in remains to be tested on a phone |
| Original Resin and recovery time | Native account reading, estimate, threshold notifications and widget | Spending/refills become visible after a successful reading; background delivery is controlled by Android |
| Daily commissions and reward state | Native account summary in Today and Checklist | Read only; does not claim rewards or provide complete encounter-point management |
| Expeditions | Native returned status and expected completion times | No expedition dispatch or claim action; no separate expedition notification |
| Realm currency | Native count/capacity reading | No collection action or dedicated realm-currency alarm |
| Weekly boss discounts and transformer | Native returned summary/ready-time estimate | No game mutation or dedicated transformer alarm |
| Achievements, active days, characters, waypoints and domains | Native My account overview | Missing fields stay unknown |
| Exploration regions, subareas and offerings | Native account progress | Not a complete per-pin map, chest checklist or universal quest log; percentages above 100 remain visible if returned |
| Chests and oculi totals | Native returned counters | No claim of every object's location or collected state |
| Serenitea Pot | Native trust/comfort/furnishing/realm summary when returned | No furnishing editor, placement action or full furniture inventory |
| Owned character and equipped-gear records | Native roster and planner integration | Unequipped gear and full artifact stat optimization remain unavailable |
| Spiral Abyss | Native current/previous periods, stars, floors, chambers and returned lineups | Available history is limited to what the selected endpoints return |
| Imaginarium Theater | Native periods, performance summaries and returned act lineups | Locked, no-data and no-detail cases stay distinct; not every official statistic is reproduced |
| Stygian Onslaught | Native valid-period solo/co-op summaries and challenges | No invented difficulty/stars; historical breadth depends on the response |
| Genius Invokation TCG account summary | Native card-count/level summary | Individual card collection browser, match replay/history and deck editor are not implemented |
| TCG Card Plaza and deck sharing | Official access | The official service handles deck codes, community strategies and publishing |
| Traveler's Diary | Native selectable-month income and category breakdown | Income is not wallet balance; no unsupported year selector or invented diary URL |
| Wish banner and game-event dates | Native account calendar with phone-local dates | Only returned dates; unknown timestamps remain unknown |
| Official announcements | Native bounded text snapshot and official news access | No raw HTML; no invented per-article URLs when the list does not supply them |
| Web/community event listings | Native first-page snapshot, at most 15 entries | Full participation, campaigns and rewards remain on HoYoLAB |
| Daily check-in | Native last-reading status and monthly reward preview; official claim page | Wishkeep does not claim rewards, solve challenges or infer success from page visits |
| Redemption codes | Official redemption page access | No promise of an exhaustive current code feed or automated redemption |
| Enhancement calculator | Native offline character/weapon/artifact/talent calculations plus supported account material checks | No complete inventory export; confirmed shortages are specific to each plan |
| Team planning | Native 20-team workspace, portraits, element counts and notes | Local ideas, not a read of active in-game parties or a damage/rotation simulator |
| Official lineup simulator/publishing | Official access | No copied social graph, lineup ranking or automatic publishing |
| Material farming reminders | Native selected-material schedules using server reset rules | Player selects desired goals/materials; catalog is a pinned snapshot |
| Reusable daily/weekly tasks | Native 60-task checklist and starter templates | Personal checkboxes never change official claim/completion flags |
| Personal event planning | Native 40-date calendar and phone-calendar handoff | Calendar app reviews/saves the event; Wishkeep requests no direct calendar-write permission |
| Home-screen status widget | Native resin estimate, reading age, selected available materials and next reset | Android refresh timing; no animated/voiced character widget or continuous live-game connection |
| Character birthdays and voice companionship | Official tools/community access | No native birthday catalog, voice assistant, character chat or rewards system |
| Teyvat Interactive Map, pins, routes, inventory synchronization | Official map access plus local route bookmarks/notes | No offline map dataset, cloud pin import or native map completion sync |
| HoYoWiki, builds and guides | Official wiki access plus offline catalog and personal guide notes | No mirrored full wiki or unverified generated guide presented as official content |
| HoYoSketch | Official access | No native drawing editor |
| Posts, comments, likes, followers, messages and fan art | Official community access | No native social client, community hosting, notification inbox or moderation system |
| Campaigns, creator programs, frames and platform rewards | Official events/community access | HoYoverse operates eligibility, participation, balances and reward distribution |
| Honkai: Star Rail, Zenless Zone Zero and other HoYoLAB games | Not implemented natively | This release targets Genshin Impact Global |
| Exact current Primogems/Fates, every bag stack, all quests | Not available through this implementation | Manual wallet and limited returned notes remain explicitly labeled |
| Wish archive and pity journal | Native automatic initial/due imports, independent background scheduling, supported temporary-key renewal, archive, pity and exports | Visible official sign-in must provide supported wish access; no guarantee of unattended login, exact background timing or complete old history; saved-link fallback remains available |
| Optional mini AI assistant | Existing private relay, explicit context controls; new team-question preparation | Requires configured relay/model; can be wrong; preparing a question does not send it |

## Improvements implemented for the Wishkeep workflow

The intended benefit is a connected personal workflow, not an unsupported claim of overall superiority:

1. Open **Today → More of your adventure** for seven tabs: My account, Teams, Catalog, Calendar, Checklist, Map & guides, and HoYoLAB.
2. Read account progress and its source timestamp alongside saved team ideas. A failed source refresh does not erase the last successful reading or silently substitute zero.
3. Move from a team member or catalog entry into an upgrade plan, then add supported domain materials to Android farming reminders. Replacing an unsaved plan requires confirmation.
4. Keep personal checklist recurrence aligned with 04:00 on the selected game server, including Monday's weekly reset. Once-only tasks work without a server choice.
5. Keep teams, route/guide notes, tasks and dates offline in a separate encrypted workspace. Export/import that workspace through Android's document picker.
6. Add a status widget and hand selected dates to an installed calendar app to choose its reminder behavior.
7. Prepare a team question for review in Ask AI. Nothing is sent automatically, and notes, UID, credentials and account records are not silently attached.
8. Connect wish access from the first card in Sync. With automatic import enabled and a supported session, available wishes import without repeated URL copying. Review the source, last successful import and earliest next eligibility; pause ongoing or future automatic imports with its own switch.

No usability study, performance benchmark against HoYoLAB, or successful live-account/device test has been performed for this release. See [verification](VERIFICATION.md) for the actual checks.

## Data and refresh contract

`AccountController` adds 11 named sources: `overview`, `abyss`, `abyssPrevious`, `theater`, `onslaught`, `tcg`, `diary`, `calendar`, `news`, `webEvents`, and `checkIn`. Each has a status, busy flag, last successful timestamp, safe message and normalized data. The automatic scheduler checks each source's own hourly refresh eligibility; the selected source can also be refreshed explicitly with a cooldown.

Wish import is independent of Notes and the companion sources. Its first supported authorization, due foreground checks and separate requested **15-minute** background opportunities all honor **Automatic wish import**. Disabling account-reading refresh or lacking Notes permission does not block valid wish access. A check reuses an existing valid history credential and can replace an expired key through a supported linked session. The wish card distinguishes missing authorization, pause, wait, import, success and failure. Its next time is earliest eligibility, subject to Android battery/network scheduling. Reconnecting, account refresh and app opening do not silently resume a paused wish preference. [Wish state contract](ACCOUNT_SYNC.md#wish-state-and-bridge-contract)

The request destinations are fixed in native code. JavaScript can choose a source and a diary month but cannot supply a UID, arbitrary endpoint, cookie header or account mutation. Diary responses must match the selected UID, server and requested month. Role change and disconnect clear all Chronicle sources. An expired or unavailable source preserves its previous data with the original timestamp and a visible error/status.

The integration contract is based on the project's pinned [genshin.py primary implementation](https://github.com/seriaati/genshin.py/tree/d397d5194f8fe02d8ffe12472a702da359fd6fca), including Chronicle, Diary, daily-check-in and announcements/events clients. It is community-documented behavior, not a public HoYoverse API guarantee. Server changes, verification challenges and account privacy settings can affect availability.

An optional-source authentication rejection marks that source expired and the overall account partial; it does not stop independent sources or automatically expire an otherwise valid core Notes/roster session. Public-feed success cannot clear a core authentication failure. One Diary month is cached at a time, Theater/Stygian periods are capped at 24, announcements at 200 deduplicated metadata items, and web events at 15 first-page items. Each source is limited to 160,000 UTF-8 bytes and the restored Chronicle cache to 1,800,000 bytes, inside the existing 4 MiB account-vault budget. A new source is committed only after the complete encrypted snapshot has been written successfully.

## Workspace and backup behavior

The native workspace permits 20 teams, 60 tasks, 40 bookmarks and 40 personal dates. It validates bounds, unique IDs, character selections, dates, recurrence and public HTTPS URLs, and stores the result with AES-GCM and an Android Keystore key. A revision check prevents an old save/import from overwriting newer changes. Invalid imports are rejected as a whole; the existing workspace is retained.

The `wishkeep-companion` version-1 backup contains only the workspace categories and export time. It does not automatically add account credentials, account snapshots, wish history, AI chat or reminder preferences. **User-written notes and URLs are included**, so users control the privacy of their own content and selected backup destination. This file is separate from the UIGF wish-history backup.

Demo has its own temporary workspace. Personal saved data, errors, selected account data and unfinished input drafts are hidden; returning from Demo restores personal drafts. Demo cannot call account refresh, external links, AI preparation, native saving, file import/export, calendar handoff or widget pinning. Previously enabled native background refresh is independent of the display mode.

## Official destinations included

The app includes verified HTTPS destinations for [check-in](https://act.hoyolab.com/ys/event/signin-sea-v3/index.html?act_id=e202102251931481&lang=en-us), [redemption](https://genshin.hoyoverse.com/en/gift), [Teyvat map](https://act.hoyolab.com/ys/app/interactive-map/index.html?lang=en-us), [HoYoWiki](https://wiki.hoyolab.com/pc/genshin/home), [Battle Chronicle](https://act.hoyolab.com/app/community-game-records-sea/index.html), [calculator](https://act.hoyolab.com/ys/event/calculator-sea/index.html), [lineups](https://act.hoyolab.com/ys/event/bbs-lineup-ys-sea/index.html), [Card Plaza](https://act.hoyolab.com/ys/event/bbs-lineup-qskp/index.html), [HoYoSketch](https://act.hoyolab.com/ys/event/hoyosketch/), [official news](https://genshin.hoyoverse.com/en/news), [events](https://www.hoyolab.com/home/events-on), and [community](https://www.hoyolab.com/home/genshi). Separate sign-in may be required in the system browser. No guessed standalone Diary URL is included.

The dedicated wish connection also opens the visible official `https://genshin.hoyoverse.com/en/gift` page in the sign-in screen. This route is used to request the account's supported session; no code redemption is required or performed by Wishkeep. It does not guarantee that every account or sign-in method supplies the additional wish cookies. The player completes login and verification on the official page. [Connection guide](CONNECTING.md)
