# Sources and protocol notes

The 1.3.1 automatic-wish authorization references were rechecked on 7 December 2026. Version 1.2.0 account integration, official sign-in, and comparison references were checked on 6 December 2026. Original history, enhancement, and calendar research was checked on 5 December; bundled artwork and diagnostic references were checked on 6 December. These links identify original project documentation, source implementations, standards, and Android platform documentation used to design this release. Reference research does not establish that a live account import or an on-device diagnostic has passed on a particular phone.

## Game-history integration

| Source | Relevant evidence |
| --- | --- |
| [Maintainer implementation: wish-log client](https://github.com/leafliber/astrbot_plugin_hoyo/blob/main/hoyo/models/gacha/log.py) | Current Global/CN endpoint hosts, supported pool queries, expiry/error handling, cursor pagination, and paced requests |
| [Original community API notes](https://github.com/jvergerolle/Genshin-Impact-Wish-history-API) | Example response fields, `end_id` pagination, and raw types `301`/`400`; its older endpoint should not be copied as the current host |
| [Snap Hutao wish-history documentation](https://snaphutaorp.org/en/features/wish-export) | Time-limited URLs, Global server connection methods, history publication delay, and archive import/export |
| [Paimon.moe import instructions](https://paimon.moe/wish/import) | PC capture workflow and links to original extraction scripts; its older page wording about history retention is not used as the current retention reference |

Wishkeep sends authenticated requests only to the Global endpoint:

`https://public-operation-hk4e-sg.hoyoverse.com/gacha_info/api/getGachaLog`

The request includes the temporary `authkey` and pagination/banner parameters. Fetching is sequential. The authorization can come from a player-supplied history URL or the account-cookie route below. A UID is never authorization. The app has no custom password form; sign-in is on an isolated official web page. It imports game-published records rather than observing individual pulls as they happen.

The history endpoint is community documented. Availability, response fields, credential behavior, and future game changes are outside this app's control.

## Account integration in 1.2.0

The maintained **genshin.py** implementation was inspected at commit [`d397d5194f8fe02d8ffe12472a702da359fd6fca`](https://github.com/seriaati/genshin.py/tree/d397d5194f8fe02d8ffe12472a702da359fd6fca). Its protocol details informed the independent native Java client; the Python package is not bundled as an Android runtime dependency. The exact upstream MIT notice, copyright (c) 2021 sadru, is retained in [`third-party/GENSHIN-PY-LICENSE.txt`](../third-party/GENSHIN-PY-LICENSE.txt), copied from that revision’s [LICENSE](https://github.com/seriaati/genshin.py/blob/d397d5194f8fe02d8ffe12472a702da359fd6fca/LICENSE).

| Primary source | Evidence used |
| --- | --- |
| [Authentication documentation](https://seria.is-a.dev/genshin.py/authentication/) and [wish client reference](https://seria.is-a.dev/genshin.py/reference/clients/gacha/) | A valid `cookie_token_v2`, `account_id_v2`, and `account_mid_v2` session can request wish authorization; ordinary notes access does not establish that capability |
| [Pinned gacha client](https://github.com/seriaati/genshin.py/blob/d397d5194f8fe02d8ffe12472a702da359fd6fca/genshin/client/components/gacha.py) and [auth web subclient](https://github.com/seriaati/genshin.py/blob/d397d5194f8fe02d8ffe12472a702da359fd6fca/genshin/client/components/auth/subclients/web.py) | Authkey generation, role UID/region binding, and returned key decoding |
| [Pinned routes](https://github.com/seriaati/genshin.py/blob/d397d5194f8fe02d8ffe12472a702da359fd6fca/genshin/client/routes.py), [DS helper](https://github.com/seriaati/genshin.py/blob/d397d5194f8fe02d8ffe12472a702da359fd6fca/genshin/utility/ds.py), and [constants](https://github.com/seriaati/genshin.py/blob/d397d5194f8fe02d8ffe12472a702da359fd6fca/genshin/constants.py) | Global endpoint families, DS request signature, and app/client headers |
| [Pinned Chronicle client](https://github.com/seriaati/genshin.py/blob/d397d5194f8fe02d8ffe12472a702da359fd6fca/genshin/client/components/chronicle/genshin.py), [notes model](https://github.com/seriaati/genshin.py/blob/d397d5194f8fe02d8ffe12472a702da359fd6fca/genshin/models/genshin/chronicle/notes.py), and [character model](https://github.com/seriaati/genshin.py/blob/d397d5194f8fe02d8ffe12472a702da359fd6fca/genshin/models/genshin/chronicle/characters.py) | Notes, owned roster and equipped gear; partial Archon progress is not complete quest state |
| [Pinned calculator client](https://github.com/seriaati/genshin.py/blob/d397d5194f8fe02d8ffe12472a702da359fd6fca/genshin/client/components/calculator/client.py), [builders](https://github.com/seriaati/genshin.py/blob/d397d5194f8fe02d8ffe12472a702da359fd6fca/genshin/client/components/calculator/calculator.py), and [models](https://github.com/seriaati/genshin.py/blob/d397d5194f8fe02d8ffe12472a702da359fd6fca/genshin/models/genshin/calculator.py) | Synced owned levels, selected-character details, invested talent levels/group IDs, and batch calculation |
| [Original SeelieEx source at `4e2d7da719e21a6af80cdad858cdac5418283d1e`](https://github.com/KeyPJ/seelieEx/tree/4e2d7da719e21a6af80cdad858cdac5418283d1e) | Corroborates the v3 batch item fields and `overall_consume` / `num` / `lack_num` relationship; its CN-specific headers and broad inventory probes are not copied into the Global app |
| [Original Genshin GOOD Exporter at `6ef0b920772308e5eaa12becea43bfa919a5f9a4`](https://github.com/LeiShi1313/genshin-good-exporter/tree/6ef0b920772308e5eaa12becea43bfa919a5f9a4) | Corroborates raw Chronicle artifact levels 0–20 and the need to distinguish displayed talent levels from invested levels |
| [Official HoYoLAB tool introduction](https://www.hoyolab.com/article/1680746), [4.6 update](https://www.hoyolab.com/article/27626979), and [5.1 update](https://www.hoyolab.com/article/34084039) | Official notes/owned-character tools, inventory-aware enhancement differences, and inventory synchronization in the official map |
| [Official calculator page](https://act.hoyolab.com/ys/event/calculator-sea/index.html?lang=en) and its linked first-party account SDK | Visible official account domains and first-party login integration; these do not prove that every sign-in issues the stronger cookie trio |

### Implemented request boundaries

| Operation | Fixed endpoint or family |
| --- | --- |
| Linked Global roles | `GET https://api-os-takumi.mihoyo.com/binding/api/getUserGameRolesByCookie` |
| Daily notes | `GET https://sg-public-api.hoyolab.com/event/game_record/genshin/api/dailyNote` with verified `role_id` and `server` |
| Owned characters/equipment | `POST .../event/game_record/genshin/api/character/list` and `character/detail` with bounded character IDs |
| Owned calculator levels | `POST https://sg-public-api.hoyolab.com/event/e20200928calculate/v1/sync/avatar/list` |
| Selected character details | `GET .../event/e20200928calculate/v1/sync/avatar/detail` |
| Selected-plan shortages | `POST .../event/e20200928calculate/v3/batch_compute` with the verified UID/region and selected upgrade |
| Conditional wish authkey | `POST https://api-account-os.hoyoverse.com/binding/api/genAuthKeyByCookieToken` with verified `game_uid`, `region`, `hk4e_global`, and `webview_gacha` |

The native implementation accepts no caller-supplied account endpoint and follows no authenticated redirects. It validates cookie identities across generations, verifies returned game roles, and uses a separate UID gate before changing a wish archive. The linked account binds even an empty/cleared archive and is restored before cold-start history mutations. A pasted link must establish its own returned UID; only an explicitly role-authorized generated request can bind an empty archive without a returned record UID. No implicit data-sharing-switch writes, check-in claims, reward claims, game upgrades, or paid actions are made. Upstream helper behavior that enables settings automatically is not adopted.

For a plan, `num` is the returned requirement and `lack_num` is the returned shortage. Their difference is credited toward that plan. When the shortage is zero, the full owned stack is unknown: only a lower bound is established. Missing shortage data is not read as zero. This connection does not expose a complete exact inventory, all unequipped gear, or current spendable Primogem/Fate balances. Monthly income is not a wallet balance. See [ACCOUNT_SYNC.md](ACCOUNT_SYNC.md) for the implemented field/UI scope.

The native login view starts on `https://www.hoyolab.com/home` for general account connection or `https://genshin.hoyoverse.com/en/gift` for wish access. It also offers `https://account.hoyoverse.com/` and exposes no native JavaScript bridge. The Genshin destination is a visible official sign-in route; Wishkeep does not redeem a code. It restricts main-frame HTTPS hosts, including in request interception, and cancels TLS errors. Android documents that [shouldOverrideUrlLoading is not called for POST requests](https://developer.android.com/reference/android/webkit/WebViewClient), so that callback is not the only boundary. Cookie and WebStorage cleanup is attempted on normal exit and before the next login; process death can leave app-private browser state. [CookieManager](https://developer.android.com/reference/android/webkit/CookieManager) · [WebStorage](https://developer.android.com/reference/android/webkit/WebStorage)

This is a first-party web login followed by native use of an explicitly connected session, not an established public OAuth grant. The required cookie set, account access, verification challenges, and actual device success must be evaluated at runtime. No live account authentication was completed during development. Source compatibility and synthetic fixtures do not prove production account access.

### Automatic wish imports in 1.3.1

The [maintainer's wish-client reference](https://seria.is-a.dev/genshin.py/reference/clients/gacha/) explicitly requires `cookie_token_v2`, `account_id_v2`, and `account_mid_v2` for `fetch_authkey`. Its [authentication guide](https://seria.is-a.dev/genshin.py/authentication/) identifies `genshin.hoyoverse.com` as a browser origin for cookie-token access. These references support offering that official sign-in page; they do **not** establish that every browser login supplies the required current cookie trio. Wishkeep checks the received session and role before attempting generation. A basic HoYoLAB `ltoken` session is not silently promoted to wish access, and the app does not implement an unverified token-exchange shortcut.

The independent native wish lifecycle reuses an existing saved credential first, requests a replacement after authoritative expiry when the account session supports renewal, and reports a sign-in requirement when renewal is unavailable or rejected. Session challenges remain on the official page. A UID is an identity check, never a substitute for a credential. Imported wishes and the last successful timestamp are retained when a refresh fails.

The 15-minute automatic eligibility and 30-second explicit-request cooldown are Wishkeep policies, separate from the Notes scheduler. Android's [periodic JobInfo contract](https://developer.android.com/reference/android/app/job/JobInfo.Builder#setPeriodic(long,%20long)) permits batching and delay; a next-eligible timestamp is not a promised execution time. The [official HoYoverse wish help article](https://support.hoyoverse.com/hc/en-us/articles/50333940684953-How-does-the-Wish-guarantee-system-work), updated 17 September 2025 and rechecked 7 December 2026, says records cover the past year and can take up to one hour to update. Automatic polling cannot import wishes before the service publishes them or recover records no longer returned by it.

## Android capture

| Source | Relevant evidence |
| --- | --- |
| [Ascent original repository](https://github.com/4o3F/Ascent) | A separate no-root Android companion using wireless ADB pairing to obtain a history URL from the Unity WebView log |
| [Ascent's maintainer-linked setup guide](https://gist.github.com/Mirai0009/8615e52e09083de9c0ea2dc00dc62ea8) | Pairing, connecting, opening the game's history page, and copying the captured URL |
| [Android 11 storage restrictions](https://developer.android.com/about/versions/11/privacy/storage) | An ordinary app cannot read another app's app-specific data directory |

Ascent is linked as an optional external companion. Its source, binaries, debugging code, and branding are not bundled with Wishkeep. This project does not claim to implement its capture mechanism.

## Archive format and banner mapping

The [UIGF v4.2 specification](https://uigf.org/en/standards/uigf.html) defines the `info` object and Genshin's `hk4e` account array. Wish IDs remain strings, server-local timestamp strings are preserved, and account timezone metadata is retained separately.

| API type | Pity group in Wishkeep |
| --- | --- |
| `100` | Beginner |
| `200` | Standard |
| `301`, `400` | Character Event, normalized to `301` |
| `302` | Weapon Event |
| `500` | Chronicled |

This release requires `rank_type` for statistics even though UIGF permits it to be omitted. It should not be described as accepting every possible valid UIGF document. Unknown imported banner types are retained separately without an invented five-star limit.

The [current official HoYoverse wish notice](https://sdk.hoyoverse.com/hk4e/announcement/index.html?announcement_version=2.48&auth_appid=announcement&bundle_id=hk4e_global&country=US&game=hk4e&game_biz=hk4e_global&lang=en&platform=cx&region=os_usa&sdk_presentation_style=fullscreen&sdk_screen_transparent=true) also lists Lightrace Wish and Miliastra Odes. No new raw Lightrace type is invented here. Odes are outside the release's scope. In-game details remain the reference for the rules of a particular wish event.

## Enhancement catalog and provenance

The bundled `app/src/main/assets/planner-data.js` contains 128 character entries, 243 weapons of rarities 3–5, and 122 ordinary talent recipes. Character/weapon EXP, named recipes, material names, and weekday calendars come from [Paimon.moe's original data directory at commit `f6b24bb174ddf1ae3a2db0539b4daf992beec529`](https://github.com/MadeBaruna/paimon-moe/tree/f6b24bb174ddf1ae3a2db0539b4daf992beec529/src/data), committed 24 November 2026 at 08:46:05 UTC and retrieved 5 December 2026. The source files are `characterExp.js`, `weaponExp.js`, `talent.js`, `characters.js`, `weaponList.js`, and `itemList.js`; their SHA256 hashes and pinned raw URLs are retained in the bundled `meta.sourceFiles`.

Paimon.moe is MIT licensed, copyright © 2021 Made Baruna. The required license is included at [`third-party/PAIMON-MOE-LICENSE.txt`](../third-party/PAIMON-MOE-LICENSE.txt). The normalized catalog contains the factual fields needed for calculations; the separately bundled character and weapon artwork is documented below. This is a dated community snapshot, not a live inventory or a promise of complete current-version coverage. Traveler character ascensions are included, but their special per-level talent recipes are unsupported. The [official HoYoLAB enhancement calculator](https://act.hoyolab.com/ys/event/calculator-sea/index.html#/) is the fallback for unsupported recipes.

| Primary source | Rules used |
| --- | --- |
| [KQM's original artifact mechanics research](https://keqingmains.com/misc/artifacts/) | Artifact EXP tables; maximum enhancement levels 12/16/20 for 3★/4★/5★ artifacts; random enhancement bonuses and enhanced-fodder transfer |
| [HoYoverse Luna I update details](https://genshin.hoyoverse.com/en/news/detail/159349) | Level 90→95 requires 1 Masterless Stella Fortuna; 95→100 requires 2 more, with no additional EXP materials or Mora |
| [HoYoverse Luna VI update details](https://genshin.hoyoverse.com/en/news/detail/163454) | Character EXP overflow remains relevant when feeding materials at a level cap |
| [HoYoverse version 1.1 update details](https://genshin.hoyoverse.com/en/news/detail/103763) | Excess weapon enhancement EXP can return smaller enhancement ore |

Selected exact cumulative EXP totals in the shipped tables are:

| Upgrade | EXP |
| --- | ---: |
| Character level 1→90 | 8,362,650 |
| Weapon 3★ / 4★ / 5★ level 1→90 | 3,988,200 / 6,042,650 / 9,064,450 |
| Artifact 3★ level 0→12 | 52,275 |
| Artifact 4★ level 0→16 | 122,675 |
| Artifact 5★ level 0→20 | 270,475 |

The planner subtracts entered progress within the current level and honors ascension status at caps. Consumable budgets are separate from exact EXP: with no inventory entered, the character level 1→90 plan uses 415 Hero's Wit, 11 Adventurer's Experience, and 12 Wanderer's Advice, budgeting each cap separately. This supplies 8,367,000 EXP and costs 1,673,400 leveling Mora plus 420,000 ascension Mora: **2,093,400 Mora total**. A different material mix can change overflow and Mora. Weapon budgets likewise use mixed ores at each cap; refunds, sacrificed weapons, and event discounts can change actual consumption. Artifact Mora equals EXP only as the planner's fresh-fodder baseline, excluding random 2×/5× bonuses and the different cost of already-enhanced fodder.

One ordinary base talent level 1→10 totals 1,652,500 Mora, 3/21/38 books across the three tiers, 6/22/31 enemy drops across their tiers, 6 weekly boss drops, and 1 Crown of Insight. Constellation-added talent levels are excluded. Local planner inventory deductions use explicitly entered amounts. The separate account panel requests service-calculated shortages for a selected supported upgrade; it does not convert those results into a complete exact inventory. Above ordinary character level 90, only the supported breakthrough milestones 95 and 100 are offered; no intermediate EXP curve is invented.

## Character and weapon artwork

The app bundles 128 character portraits and 243 weapon icons from the same pinned Paimon.moe commit, with exact matches to the catalog IDs. The original sources are the [character image directory](https://github.com/MadeBaruna/paimon-moe/tree/f6b24bb174ddf1ae3a2db0539b4daf992beec529/static/images/characters) and [weapon image directory](https://github.com/MadeBaruna/paimon-moe/tree/f6b24bb174ddf1ae3a2db0539b4daf992beec529/static/images/weapons). Source URLs, original byte sizes, and Git blob hashes are retained in `third-party/art-sources.json`; `tools/fetch_art.py` verifies the original bytes before bundling them.

The 371 images comprise **369 PNG files and 2 WebP files**. The upstream Alyosha and Odette files have `.png` names but WebP contents; their local filenames use `.webp` to match the encoding. The image bytes are unchanged. The app serves the bundled images locally, without contacting an image host at runtime.

The [pinned repository README](https://github.com/MadeBaruna/paimon-moe/blob/f6b24bb174ddf1ae3a2db0539b4daf992beec529/README.md) attributes Genshin Impact content and materials to HoYoverse. **The game artwork belongs to HoYoverse; the repository's MIT license does not establish a separate license for that artwork.** See [`third-party/ARTWORK.md`](../third-party/ARTWORK.md) for the complete attribution and scope. Wishkeep claims no ownership of the artwork or official affiliation.

## Farming calendars and resin reminders

| Primary source | Rules used |
| --- | --- |
| [HoYoverse: Effective Resin Management](https://support.hoyoverse.com/hc/en-us/articles/50333934832537-Effective-Resin-Management) | Natural Original Resin regeneration is 1 point every 8 minutes, capped at 200; help article updated 17 September 2025 |
| [HoYoverse version 2.1 update notice](https://genshin.hoyoverse.com/en/news/detail/104016) | Daily resets at 04:00 server time; America UTC−5, Europe UTC+1, Asia and TW/HK/MO UTC+8 |
| [HoYoverse version 1.2 update details](https://genshin.hoyoverse.com/en/news/detail/103809) | All three talent/weapon domain drop families are selectable on Sundays |

The app uses fixed server offsets rather than device or daylight-saving timezones. Before 04:00, the calendar still belongs to the preceding game day. The bundled domain material entries list their two rotating weekdays; the planner appends Sunday under the official domain rule. It does not assign a rotating calendar to arbitrary boss drops or local specialties.

Version 1.2 has two resin sources. The manual fallback adds `floor(elapsed milliseconds / 480000)` to an entered 0–200 count and caps at 200. It cannot know the first partial regeneration interval. The account route uses the returned count, capacity, observed time, and recovery timeline: below capacity it estimates `capacity - ceil((fullAt - now) / 480000)`, clamped between the observed count and capacity. Clock rollback retains the observed count. Over-cap readings are retained without natural growth; missing or invalid recovery data is not replaced with a guessed timer.

Account notification acknowledgment persists while refreshed readings remain at or above the threshold and resets after an actual reading below it. Account disconnection or a UID change clears its old reading. Farming notifications aggregate selected materials after an eligible reset, with at most 30 saved selections. These validation, scheduling, and deduplication rules are application behavior, not additional game mechanics. New readings are still needed to observe spending or refills.

## Android reminder references

- [Android: Schedule alarms](https://developer.android.com/develop/background-work/services/alarms) and [AlarmManager.setAndAllowWhileIdle](https://developer.android.com/reference/android/app/AlarmManager#setAndAllowWhileIdle(int,long,android.app.PendingIntent)): the app uses inexact alarms that Android may batch or delay; no exact-alarm permission is requested.
- [Android notification permission](https://developer.android.com/develop/ui/views/notifications/notification-permission) and [notification channels](https://developer.android.com/develop/ui/views/notifications/channels): runtime permission on Android 13+ and application/channel settings can prevent delivery. Selections remain saved for later resumption.
- [PendingIntent](https://developer.android.com/reference/android/app/PendingIntent): reminder intents are explicit and immutable. Notification taps open the reminders page without embedding history URLs or AI credentials.

The app restores scheduling after reboot, package replacement, clock/timezone changes, and reopening. Android force-stop or device power restrictions can suppress delivery until the app is reopened; notifications are not promised at an exact minute. Compilation and deterministic clock tests do not constitute a physical-device delivery test.

## On-device diagnostic references

| Official Android reference | Diagnostic use and interpretation |
| --- | --- |
| [KeyGenParameterSpec](https://developer.android.com/reference/android/security/keystore/KeyGenParameterSpec), [Cipher](https://developer.android.com/reference/javax/crypto/Cipher), and [KeyStore.deleteEntry](https://developer.android.com/reference/java/security/KeyStore#deleteEntry(java.lang.String)) | Generate a separately named temporary Android Keystore key, exercise AES-GCM encryption/decryption and modified-ciphertext rejection, then remove the test alias. This does not test existing saved credentials or establish hardware-backed security. |
| [Context private-storage APIs](https://developer.android.com/reference/android/content/Context) and [SharedPreferences.Editor](https://developer.android.com/reference/android/content/SharedPreferences.Editor) | Use independent temporary file, preferences, and SQLite names. The preferences probe checks `commit()` success and readback; cleanup closes resources and removes only test-owned data. The checks do not open or replace the player's archive or settings. |
| [NotificationManager](https://developer.android.com/reference/android/app/NotificationManager) and [PendingIntent](https://developer.android.com/reference/android/app/PendingIntent) | Check permission/channel state and request a separate immediate test notification. A returned `notify()` call does not prove visibility or sound. Posting, a valid token-bound interaction, and the user's explicit confirmation are recorded separately. |
| [PowerManager.isIgnoringBatteryOptimizations](https://developer.android.com/reference/android/os/PowerManager#isIgnoringBatteryOptimizations(java.lang.String)) | Read the app's power-allowlist status as information. The diagnostic does not change battery settings or prove that a manufacturer will deliver background work. |

The local interface checks use fixed fixtures and include loading a bundled character and weapon image in the installed WebView. The diagnostic report includes app/device versions and allowlisted results; it excludes game credentials, UID, wish records, entered inventory, and AI conversations. Live wish synchronization, AI responses, and scheduled background delivery remain explicitly untested. Temporary-resource cleanup is reported separately; abrupt process death and reboot durability are outside the round-trip tests' coverage.

These references, source review, host regressions, and APK compilation are not evidence that the checks passed on a physical phone. A phone result is produced only when the user runs the installed diagnostic and, separately, confirms the test notification.

## Android implementation references

### Companion expansion in 1.3.0

The [HoYoLAB feature matrix](HOYOLAB_COVERAGE.md) links official product descriptions and each included official destination. Additional fixed read contracts come from the same pinned primary implementation, `seriaati/genshin.py` commit `d397d5194f8fe02d8ffe12472a702da359fd6fca`: [Chronicle client](https://github.com/seriaati/genshin.py/blob/d397d5194f8fe02d8ffe12472a702da359fd6fca/genshin/client/components/chronicle/genshin.py), [Diary](https://github.com/seriaati/genshin.py/blob/d397d5194f8fe02d8ffe12472a702da359fd6fca/genshin/client/components/diary.py), [daily check-in](https://github.com/seriaati/genshin.py/blob/d397d5194f8fe02d8ffe12472a702da359fd6fca/genshin/client/components/daily.py), and [announcements/events](https://github.com/seriaati/genshin.py/blob/d397d5194f8fe02d8ffe12472a702da359fd6fca/genshin/client/components/hoyolab.py). This source establishes implemented request/model contracts, not an official API guarantee or proof of a live account response.

Calendar timestamp normalization is additionally corroborated by a [direct JavaScript consumer](https://github.com/jiuyixian/genshin/blob/9cffc66f79f6c948ee36aeae735738fa152711b4/model/calendar.js) and a [typed Dart API model](https://github.com/kome1208/Lumine/blob/92d52155fc1a5d42775595e9055870b52c1e4ac3/lib/core/api/model/act_calendar_model.dart). Timestamp/date validation still runs on every response.

Native widget and calendar flows follow [AppWidgetProvider](https://developer.android.com/reference/android/appwidget/AppWidgetProvider), [AppWidgetManager.requestPinAppWidget](https://developer.android.com/reference/android/appwidget/AppWidgetManager#requestPinAppWidget(android.content.ComponentName,%20android.os.Bundle,%20android.app.PendingIntent)), and [CalendarContract event insertion](https://developer.android.com/guide/topics/providers/calendar-provider#intents). Android owns scheduling and calendar confirmation; these references do not prove device-specific operation.

- [Android Gradle Plugin 8.9 compatibility](https://developer.android.com/build/releases/agp-8-9-0-release-notes): SDK 35, Gradle 8.11.1, JDK 17, and 8.9.2 patch notes.
- [JobInfo.Builder](https://developer.android.com/reference/android/app/job/JobInfo.Builder): periodic scheduling, constraints, persistence, and retry configuration.
- [Android Keystore](https://developer.android.com/privacy-and-security/keystore): key storage and device-dependent security properties.
- [APK signing tool](https://developer.android.com/tools/apksigner): signing schemes and verification; ZIP alignment precedes signing.

No guarantee, Fate Point, or won/lost featured result is inferred solely from an item name. A missing observed reset produces a lower-bound pity display. Those are deliberate application rules for incomplete history, not additional game mechanics.
