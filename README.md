# Wishkeep for Android

**Version 1.3.4 · versionCode 10 · Android 8.0 or newer · Genshin Impact Global servers**

Wishkeep brings wish tracking, enhancement planning, account readings, farming reminders, and optional AI help into **Traveler’s Journal**, the selected B interface: warm paper colors, green accents, character and weapon artwork, and restrained motion. Today’s account readings and farming tasks sit beside the player’s saved upgrade goals.

**1.3.4 no-paste update:** The visible wish-history connection uses official account sign-in, not a manually copied history URL. A verified session with the additional wish credentials can mint a temporary read-only key and start imports automatically. Previously saved credentials remain compatible; UIGF JSON backup import/export is available. Account verification can still be necessary. See [no-paste verification and remaining limits](docs/WISHKEEP-1.3.4-AUDIT-FOLLOWUP.md).

**1.3.3 full audit:** fixes sign-in handoff races, failed-save consistency, wish credential/archive recovery, durable pause before erasure, planner validation and late saves, reminder retries, AI reply limits and search budgets, Demo privacy, and accessibility. See the [current audit](docs/AUDIT-2026-12-07.md) and [verification](docs/VERIFICATION.md).

**Automatic wish import, added in 1.3.1:** Complete the visible official sign-in once; when the verified session supports wish access and **Automatic wish import** is enabled, Wishkeep imports available records, reuses valid saved authorization, and renews an expired key when the supported account session permits it. Wish checks have their own foreground and background lifecycle, independent of Notes access. A paused preference stays paused. The Sync card shows authorization needs, progress, last successful import, and earliest next eligibility; Android controls actual background timing.

**New in 1.3:** a seven-tab companion toolbox with exploration and endgame records, Traveler's Diary, TCG summary, account calendar, announcements, check-in status, saved teams, catalog search, server-reset checklists, personal dates, guide/route notes, workspace backups and a real Android status widget. Official map, wiki, check-in claims, redemption, shared decks and community services have labeled access points. See the [complete HoYoLAB coverage matrix](docs/HOYOLAB_COVERAGE.md), which separates native features, official-service access and remaining gaps.

**New in 1.2:** connect through HoYoLAB’s own sign-in page on the phone. Wishkeep verifies the game account, reads supported data, and schedules subsequent refreshes. Resin, the game server, owned character levels, equipped gear, and supported upgrade-material shortages can come from the account. Wish authorization can also be generated when the sign-in supplies the required additional cookies. The normal interface no longer requests or autofills a history URL; existing saved credentials remain compatible while valid.

**1.2.1 audit fixes:** account material results require confirmed inventory access; imported backups retain uncertain-history labeling; clock corrections no longer trap refresh cooldowns; and Demo hides personal AI chat, drafts, and connection settings. See the [audit findings and verification limits](docs/AUDIT-2026-12-06.md).

The account flow is implemented and covered by source review and synthetic checks. **A successful live HoYoLAB sign-in, account import, or notification on your physical phone has not been verified.** See [completed verification](docs/VERIFICATION.md) and [Test this phone](docs/PHONE_TEST.md). Permission given in ChatGPT does not create a remote connection to an Android phone.

## What is included

| Area | Version 1.3.4 behavior |
| --- | --- |
| Traveler’s Journal | Redesigned Today, Wishes, Enhance, Ask AI, Sync, and reminder screens; saved-goal artwork; responsive layouts and reduced-motion support |
| Account connection | Visible first-party sign-in, verified Global game roles, encrypted native session storage, and separate source statuses and timestamps |
| Daily readings | Resin and recovery time, commissions, expeditions, realm currency, and other supported notes when returned by HoYoLAB |
| Owned characters | Account roster and equipped items; supported current levels fill the planner, with missing fields kept unavailable |
| Account enhancement checks | Material shortages for a selected supported character, equipped weapon, or named verified ordinary talent upgrade |
| Wish tracking | Automatic initial and due imports after supported authorization, independent scheduling, temporary-key renewal, local archive, banner pity, duplicate protection, and UIGF JSON backup restoration. There is no visible URL-paste form |
| Reminders | Server-aware domain farming dates; resin estimates from the latest account reading or a manual fallback; native notifications |
| Offline planning | Named recipes, character/weapon/artifact/talent calculations, up to 20 saved goals, and combined requirements |
| Artwork | 128 character portraits and 243 weapon icons bundled for offline use, with attribution and icon fallbacks |
| Ask AI | Configurable private HTTPS model relay; explicit wish-summary or plan attachments |
| Phone checks | Isolated local interface, image, storage, database, and encryption checks; a separate test notification and credential-free report |
| My account toolbox | Exploration, achievements, chests, oculi, teapot, current/previous Abyss, Theater, Stygian, TCG, Diary and check-in readings |
| Adventure calendar | Account banners/events, bounded news/web-event feed, personal dates and explicit phone-calendar handoff |
| Personal workspace | 20 saved teams, 60 recurring/one-time tasks, 40 bookmarks and 40 dates; encrypted native storage and revision-safe backups |
| Catalog and team flow | Search bundled characters/weapons, inspect materials, open upgrade plans, add farming reminders and prepare an unsent AI question |
| Home-screen widget | Latest resin estimate with reading age, selected materials available today and the next game-server reset |
| Official services | Labeled map, wiki, reward, lineup/deck, creative and community links; not a claim of native service replication |

The core archive, local calculations, and reminders need no Wishkeep service account. **Ask AI requires a separately configured relay and model service; no hosted AI service, provider key, or paid quota is included.** [AI setup](server/README.md)

## Install and connect

1. Open **`Wishkeep-v1.3.3-preview.apk`** on the phone. Allow the chosen browser or file manager to install it if Android asks. Export existing wish history before updating or replacing an installation.
2. Open **Sync → Connect account for automatic import**. The visible official Genshin sign-in starts at `https://genshin.hoyoverse.com/en/gift`. Sign in and complete any verification there. No redemption code is needed, and Wishkeep does not redeem one.
3. Tap **Connect signed-in account**. Wishkeep checks the Global game roles owned by that session. Select a server if prompted; an existing archive must match the selected UID.
4. Leave **Automatic wish import** enabled. The first import starts after supported authorization; if you previously paused it, choose **Resume automatic import**. Inspect the wish card's actual status and last successful import, plus the separate Notes, character, and calculator results under **What is available from the account**.
5. If the wish card asks for authorization, choose **Authorize wish access** and finish the visible official Genshin/HoYoverse sign-in with the same account. A basic HoYoLAB session or UID may not provide the required credentials, and Wishkeep cannot bypass HoYoVerse verification. The app no longer offers a history URL paste form.
6. Enable **Auto-refresh HoYoLAB readings** for resin and other account readings if wanted; this is separate from wish import. Choose farming materials and a resin threshold in Reminders, and allow Android notifications. Missing Notes access does not block authorized wishes.
7. Open **Today → More of your adventure** for the new toolbox. Export UIGF JSON for wish history and the separate companion backup for saved teams/tasks/dates/bookmarks.

This is an embedded first-party web sign-in, **not OAuth or an official third-party authorization grant**. Wishkeep has no custom game-password form and does not read password fields. Do not send passwords, login codes, cookies, or history URLs in chat or reports. [Account guide](docs/ACCOUNT_SYNC.md) · [Privacy](PRIVACY.md)

**Try demo** uses isolated sample data. Real account readings and actions stay hidden or disabled in demo; personal AI messages, the unsent question draft, and connection settings are also hidden. Sample wishes are never merged into the device archive. Demo keeps stored personal data, and enabled background refresh continues independently.

## What updates automatically

Supported facts are filled from the service after authentication. Goals, target levels, alert thresholds, and farming selections remain the player’s choices.

| Data | Automatic behavior and limits |
| --- | --- |
| UID, server, nickname, Adventure Rank | Verified linked-role data; the account server drives the reminder calendar |
| Resin | Returned count, capacity, and recovery time replace the account reading; the value between polls is an estimate |
| Characters and equipped gear | Battle Chronicle and calculator data; absent ascension, equipment, or invested talent fields remain unknown |
| Selected-plan materials | Required and still-needed quantities only when the service confirms account material data; credited resources may include craftable items, and “Enough” does not reveal a full inventory stack |
| Wishes | With automatic import enabled, a valid `cookie_token_v2` / `account_id_v2` / `account_mid_v2` session can request temporary game-history authorization and start importing. Later checks reuse valid saved access and can renew an expired key through that session. A complete history URL is the fallback. |
| Current Primogems/Fates and full inventory | **Unavailable through this integration.** Optional manual wallet and local inventory fields are separate from synced readings |

Wish import checks when authorization becomes available, when the app opens and a check is due, and through its own requested **15-minute** background schedule. Fifteen minutes is the earliest periodic eligibility, not a guaranteed delivery time. Wish requests do not wait for a successful Notes refresh, and disabling account-reading refresh does not disable wish import. Notes have their own schedule; roster and companion sources are normally checked about hourly. Android controls execution, and connectivity, battery restrictions, force-stop, rate limits, and session expiry can delay or stop checks. Fresh wishes must first be published by the game. [Android scheduling](https://developer.android.com/reference/android/app/job/JobInfo.Builder)

A basic HoYoLAB session can provide account readings without wish access. When the additional valid cookies are available, Wishkeep can request fresh wish authorization; this is not a permanent-login promise. Expired or challenged sessions require official sign-in again. A UID alone cannot authenticate an account, and no connection reconstructs records the game no longer returns. [Pinned implementation evidence](docs/SOURCES.md#account-integration-in-120)

## Wishes, backups, and account separation

An exact pity count needs a known reset in available history. **≥ 42** means at least 42 recorded wishes without that reset. **≈** marks a count when the archive may have gaps. A known reset does not establish that a third-party backup is complete. “Since 4★+” counts from the latest four-star or five-star result; it is not a prediction of a particular four-star item.

Nonempty JSON imports are conservatively marked as potentially incomplete, even when a five-star reset is present. Later live refresh does not certify the continuity of older imported records, so the uncertainty flag remains. A pity-based wish budget stays unavailable while that history is uncertain.

Character Event types `301` and `400` share a pity group. Weapon Event, Standard, Chronicled, and Beginner are separate. Beginner and unknown groups get no guessed five-star cap. Wishkeep does not infer featured guarantees, won/lost 50:50, Capturing Radiance, Epitomized Path, or Fate Points solely from item names. Miliastra Wonderland Odes are outside this release. [Archive mapping](docs/SOURCES.md#archive-format-and-banner-mapping)

The screen displays the latest **1,000** accepted wishes; exports retain the full saved archive. Duplicate IDs do not count twice. **Import JSON** accepts one account in supported UIGF v4 or legacy v2-style `info`/`list` JSON, and **Export JSON** produces UIGF v4.2. A raw Paimon.moe application backup or spreadsheet requires conversion first. Rarity metadata is required; the import limits are 30 MB and 100,000 wishes. [UIGF specification](https://uigf.org/en/standards/uigf.html)

One linked game UID and one matching wish archive are supported per installation. The linked HoYoLAB UID binds history operations even when the wish archive is empty or has been cleared; cold start restores that binding before history mutations. Imports from another UID require **Disconnect account** first, as well as clearing an incompatible retained archive. To switch deliberately, export the archive, disconnect the linked account, erase existing wish history, then connect the other account. Disconnecting alone retains the archive and its UID. **Disconnect account** removes the account session and cached snapshot, cancels account work, clears its resin reading, and removes a history credential owned by that linker. An independently supplied history credential is preserved when it does not match the account-owned one.

Account readings and wish import have separate controls. **Disconnect history** and **Erase wish history** pause automatic wish import while leaving the HoYoLAB connection and its UID binding intact. Account readings, reconnecting, app reopening, and background jobs do not override that pause. Use **Resume automatic import** to restore automatic work, or deliberately request **Check for new wishes** for one check; a manual check does not enable the automatic preference. Disable both refresh switches to stop both scheduled routes.

**Uninstalling or clearing Android app storage deletes local state.** Android app backup is disabled. A UIGF export contains UID, wishes, and timestamps; it excludes session cookies, history credentials, AI chat, reminder settings, plans, and wallet readings. Keep exports outside the app.

## Planning, reminders, and AI

The bundled catalog contains 128 character entries, 243 weapons, and 122 ordinary talent recipes, pinned to 24 November 2026. It is not downloaded from the player’s account. Account-owned levels and service-calculated plan shortages are separate inputs. New recipes need an app/data update. Special Traveler talent recipes remain unsupported by the local catalog. Local budgets explain current-level EXP, ascension, artifact bonuses, weapon refunds, and other assumptions. [Calculation sources](docs/SOURCES.md#enhancement-catalog-and-provenance)

Account resin uses the returned recovery time to preserve the first partial eight-minute interval. Returned over-cap counts are retained without invented natural growth. A manual fallback accepts 0–200 and cannot know the first partial interval. Alert acknowledgment survives refreshed readings above the same threshold; spending below it allows a subsequent alert. Android inexact alarms can deliver later than the displayed time. [Feature guide](docs/FEATURES.md)

The AI receives questions only when Send is pressed. Optional attachments contain a wish summary or selected plan. Connecting HoYoLAB does not automatically share account snapshots, the roster, resin, quests, or cookies with AI. The provider key belongs on the relay server. [Relay setup](server/README.md)

## Build from source

The standard project uses Android Gradle Plugin **8.9.2**, Gradle **8.11.1**, Android SDK **35**, and Java 8 source compatibility. Use JDK 17 for the documented Gradle toolchain; the local SDK packaging path can also compile Java 8 bytecode with JDK 21. The [AGP compatibility table](https://developer.android.com/build/releases/agp-8-9-0-release-notes) specifies the Gradle, SDK, and JDK requirements.

### Android Studio

1. Extract this project and open its root folder in Android Studio.
2. Install Android SDK Platform 35 and Build Tools 35.0.0 when prompted.
3. Select JDK 17 as the Gradle JDK, then let Gradle sync.
4. Build the debug APK or run the app on an Android 8.0+ device.

### Command line

From the project root, with the SDK configured through `ANDROID_HOME` or a local `local.properties` file:

```sh
./gradlew :app:assembleDebug
```

On Windows:

```powershell
.\gradlew.bat :app:assembleDebug
```

Gradle writes the APK to `app/build/outputs/apk/debug/app-debug.apk`. The repository’s [GitHub Actions workflow](.github/workflows/android.yml) runs regression checks and the Android build/lint gate. Consult the [audit report](docs/AUDIT-2026-12-06.md) for the recorded result for this patch. This workflow does not publish an app to Google Play.

### Signing and updates

The locally packaged preview uses a development signing certificate and APK v2/v3 signatures. It is intended for installation and evaluation, not as an established production signing identity. Android requires a compatible signing identity for an in-place update. Export your history before replacing this preview with an independently signed build; uninstalling to resolve a signature conflict deletes the local archive.

For a production release, configure and retain your own release keystore. Apply ZIP alignment before signing, then verify the output with `apksigner verify --verbose`. [Android signing tool reference](https://developer.android.com/tools/apksigner)

## Implementation overview

| Area | Location |
| --- | --- |
| Journal and account interface | `app/src/main/assets/`, including `journal.css`, `journal.js`, `account.js` |
| Official sign-in boundary | `AccountLoginActivity.java`, `LoginPolicy.java` |
| Account requests, validation, private state | `AccountClient.java`, `AccountProtocol.java`, `AccountController.java`, `AccountVault.java` |
| Account background work | `AccountScheduler.java`, `AccountJobService.java`, `BootReceiver.java` |
| Wish identity and archive | `WishIdentity.java`, `HistoryLink.java`, `WishClient.java`, `WishRepository.java`, `WishStore.java`, `PityCalculator.java` |
| History encryption and scheduling | `TokenVault.java`, `SyncCoordinator.java`, `SyncScheduler.java`, `SyncJobService.java` |
| Planning and saved goals | `planner.js`, `planner-data.js`, `PlannerVault.java`, `JourneyVault.java` |
| Account readings and reminders | `AccountEffects.java`, `AccountResinRules.java`, `ReminderController.java`, `ReminderRules.java`, `ReminderScheduler.java` |
| Chronicle readings and companion workspace | `ChronicleProtocol.java`, `CompanionProtocol.java`, `CompanionVault.java`, `companion.js`, `companion-logic.js`, `companion.css` |
| Android widget | `CompanionWidgetProvider.java`, `CompanionWidgetModel.java`, native layout and provider metadata |
| Optional AI and relay | `AiController.java`, `AiProtocol.java`, `AiVault.java`, `server/` |
| Phone checks and safe reports | `DiagnosticsController.java`, `DiagnosticsProtocol.java`, `DiagnosticsReceiver.java`, `diagnostics.js` |

The Android app has no third-party runtime library, Wishkeep analytics backend, or hosted Wishkeep database. The interface and artwork are bundled. Official sign-in pages load their own web resources; enabled native account requests go directly to the fixed endpoints described in [Privacy](PRIVACY.md).

Wishkeep is an independent fan project. It does not spend currency, make wishes, claim rewards, or modify the game. Community-documented endpoints and sign-in behavior can change. Real account verification, manufacturer-specific background behavior, and phone notification delivery remain separate from host tests and APK compilation.

Further reading: [Account sync](docs/ACCOUNT_SYNC.md), [Connecting](docs/CONNECTING.md), [Features](docs/FEATURES.md), [Comparison](docs/COMPARISON.md), [Sources and licenses](docs/SOURCES.md), [Verification](docs/VERIFICATION.md), [Running checks](docs/TESTING.md).
