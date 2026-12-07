# Wishkeep privacy notes

Version 1.3.1 · 7 December 2026

Wishkeep keeps its wish archive and planning data on the Android device. It has no Wishkeep service account, advertising, analytics backend, or automatic cloud archive backup. Optional HoYoLAB linking reads the owner’s supported account data directly from the service. Optional Ask AI sends a request to a separately configured private HTTPS relay only when the player sends a question.

## Official sign-in and the account session

**Sync → Connect account for automatic import** opens the official Genshin HTTPS page at `https://genshin.hoyoverse.com/en/gift` in a dedicated WebView. **Connect HoYoLAB** remains available for account readings. The player enters account information and completes verification on the visible official page. No redemption code is needed or submitted by Wishkeep. Wishkeep has no custom game-password form, does not read password fields, and exposes **no native JavaScript bridge to the remote sign-in pages**. This is first-party web sign-in followed by native session use; it is not OAuth or an official third-party authorization grant.

After the player taps **Connect signed-in account**, native code reads only the allowlisted session cookies from this app’s WebView cookie jar. It checks identity consistency and verifies the game roles returned by the session before replacing the linked account. It does not inspect another app’s private directory or the system browser’s cookies. The Genshin, HoYoLAB and optional HoYoverse account routes must use the same account. Account-generated wish authorization requires valid `cookie_token_v2`, `account_id_v2`, and `account_mid_v2` cookies; a basic account session or visit to one of these pages does not guarantee them. [Connection scope](docs/ACCOUNT_SYNC.md)

With **Automatic wish import** enabled, supported authorization can start the first import and later due foreground/background checks. Wishkeep reuses a valid saved history credential and may request a replacement when it expires and the linked session supports renewal. Requests go directly to the listed official service endpoints; there is no Wishkeep cloud importer. Wish work has its own requested 15-minute periodic eligibility and does not require successful Notes access. Android controls execution. A paused preference remains paused across account refresh, reconnecting, app reopening and background opportunities; sign-in and later verification are never performed unattended by Wishkeep.

The verified session and the main normalized account snapshot are stored together with **AES-256-GCM encryption using an Android Keystore key**. The encrypted record includes the selected role, returned roles, cached notes, owned characters, calculator roster, timestamps, source statuses, and hashes used to identify account-owned wish connections. Credentials must be available in native app memory during authenticated requests. Hardware-backed key protection depends on the phone. [Android Keystore](https://developer.android.com/privacy-and-security/keystore)

WebView cookies and web storage are cleared on normal login-screen destruction and before a new login page opens. **An abrupt process kill can leave that app-private WebView session until the next login cleanup.** The browser cookie jar is separate from the encrypted native vault; its contents are not promised to exist only in encrypted application records. No password/token logging or raw server-error reporting is added by Wishkeep. Official pages can set their own cookies and load their own resources under their respective policies.

## Other data on the device

| Data | Storage and scope |
| --- | --- |
| Wish records | App-private SQLite: game UID, wish IDs, banner/item types, names, rarity, timestamps, and import/export metadata. The database is not separately encrypted. |
| Wish-history authorization | A separate AES-GCM Android Keystore vault. A supplied URL or account-generated authorization is sensitive. |
| Reminder state | Private preferences: server, selected materials, dates, threshold, notification bookkeeping, and the latest resin reading. Account-derived resin also copies its UID, capacity, observed time, recovery time, and source status here; this reminder copy is not separately encrypted. |
| Upgrade plans | Up to 20 explicitly saved local plans: names, entities, levels, ascension choices, EXP progress, and entered inventory. Unfinished edits remain drafts. |
| Account plan and selected talent details | In-memory results for the current account request. The selected plan’s shortages are not a persistent full inventory export. |
| Wish budget | Explicitly entered manual Primogem and Fate balances. The account connection does not obtain current wallet balances. |
| AI connection and chat | A separate encrypted vault for relay URL/token and up to 20 saved messages. The provider key belongs on the server. |
| Chronicle sources | Normalized progress, exploration, endgame, TCG, diary, calendar, announcement/event and check-in snapshots in the encrypted account vault; each retains its own timestamp/status. |
| Companion workspace | Separate AES-GCM/Keystore vault for saved teams, personal tasks, bookmarks, dates and notes. Revision checks prevent stale replacement. |

Connecting an account does not turn local plans or wallet values into verified account inventory. A per-plan result reports required and still-needed quantities only when the service explicitly confirms that account material data is included. Credited resources may include craftable lower-tier materials. An **Enough** result establishes sufficiency for that plan without exposing a complete or exact bag stack.

## Network destinations

Native account and wish requests use fixed HTTPS endpoints, bounded responses, and no authenticated redirects:

| Host | Purpose |
| --- | --- |
| `api-os-takumi.mihoyo.com` | Verify the game roles belonging to the linked session |
| `sg-public-api.hoyolab.com` | Read daily notes, roster, calculator data, exploration, endgame, TCG and account calendar |
| `sg-hk4e-api.hoyolab.com` | Read Traveler's Diary and official check-in status/reward calendar; no reward claim request |
| `sg-hk4e-api.hoyoverse.com` | Read the official Genshin announcement list with the verified game role |
| `bbs-api-os.hoyolab.com` | Read a bounded first page of official web/community event listings |
| `api-account-os.hoyoverse.com` | Request temporary wish authorization when the stronger session credential is available |
| `public-operation-hk4e-sg.hoyoverse.com` | Retrieve the game-published wish archive |

HoYoLAB/HoYoverse receive the credentials relevant to those requests, selected game-role parameters, and ordinary network information such as the IP address. A calculator request also contains the owned character or equipped weapon/talent being planned and the selected target. It calculates costs; it does not perform the upgrade.

The visible sign-in pages start at `https://genshin.hoyoverse.com/en/gift`, `https://www.hoyolab.com/home`, or the optional `https://account.hoyoverse.com/` and load their official authentication, CDN, and verification resources. The Genshin page is used for visible sign-in; Wishkeep does not call a redemption operation. Wishkeep does not add an analytics service to the bundled application interface, but does not control the official websites’ own data practices.

The journal interface, character pictures, weapon pictures, and recipe catalog are bundled locally. Opening an external guide, official tool, or AI citation uses that destination’s own policies. Paimon.moe, Ascent, and other linked projects are independently operated. [Sources and artwork attribution](docs/SOURCES.md)

## Optional AI requests

Pressing Send transmits the question and recent conversation to the configured HTTPS relay. **Share wish summary** optionally adds aggregate counts and pity, excluding UID, raw wishes, and history credentials. An explicit plan attachment includes the selected visible calculation and remaining materials. Earlier answers can repeat attached information and be included in later conversation context.

**Linking HoYoLAB does not automatically send its cookies, account snapshot, roster, resin, quest readings, or other account data to AI.** The two context tools receive only explicitly supplied attachments. They cannot spend currency, submit wishes, claim rewards, or change game state. Common secret patterns are rejected, but users should not rely on that filter to identify every sensitive string.

The included relay forwards requests to OpenAI’s Responses API. Optional web search is off by default. The relay is stateless and does not intentionally log prompts, credentials, or provider error bodies; the host and model provider have their own policies. `store:false` does not override every provider retention or abuse-monitoring policy. Wishkeep cannot verify an arbitrary relay entered by its owner. [Relay behavior and setup](server/README.md)

While Demo is active, personal AI messages, the unsent question draft, and connection settings are hidden, and AI actions are disabled. Demo keeps the saved conversation and settings; use **Clear chat** or **Disconnect** for their respective removal. Previously enabled account/history background work remains independent of this display mode.

## Phone diagnostics and exports

**Sync → Test this phone** runs only when started by the player. Checks use independently named temporary files, preferences, databases, and an encryption key. They do not open account/history vaults, replace the wish archive, edit plans or wallet values, or change real reminder settings. Normal completion attempts cleanup and reports its result; abrupt process death can leave an isolated test resource.

The report contains allowlisted device/app/WebView versions, viewport dimensions, check results, timestamps, notification and battery-setting status, and explicit test-notification acknowledgment. It excludes UID, wish records, account cookies, history URLs, AI tokens/messages, Android serial numbers, and raw exception text. It is stored locally. Copy and Save are explicit clipboard/file-picker actions, not uploads. Ordinary enabled account/history refresh can still occur independently of the local diagnostic. [Phone test guide](docs/PHONE_TEST.md)

A UIGF export contains personal game information—UID, wishes, and timestamps—but no account session or history credential. It does not back up chat, account snapshots, plans, wallet readings, or reminder settings. A destination selected through a cloud-drive file picker is managed by that provider. Android app backup/data transfer is disabled. **Uninstalling the app or clearing its Android storage removes local data and credentials.**

The separate **companion backup** includes saved teams, personal tasks, dates, bookmarks and all user-written notes. It does not automatically add account sessions, snapshots, wish history, AI conversation or reminder settings. Public-link validation rejects common credential/account query parameters, but users remain responsible for any private information they enter into notes. Import validates the entire bounded file and checks the revision captured before the picker opened; a newer saved workspace is not silently overwritten.

The home-screen widget reads local reminder data and displays resin estimates, reading age, selected available materials and the next reset. It omits UID, nickname and credentials. Android controls its periodic redraw; its explicit Refresh button opens Wishkeep and uses the normal account refresh path. A random per-install widget capability is kept in private preferences and checked before accepting this action, so an external Activity launch with only a refresh flag is insufficient. The capability contains no game credential or player identity and is not included in exported workspaces or diagnostics. **Add to phone calendar** passes the selected title, dates and notes to an installed calendar app for review. It does not silently save events or request calendar read/write permission. Opening a bookmarked URL passes that address to the system browser; no account headers or app vault session are forwarded.

Demo also hides personal companion entries, unfinished form drafts and account source errors. Demo edits stay in a temporary workspace, and native save/import/export, calendar, widget and external-service actions are blocked. A team AI button prepares only the chosen character names and a question; it does not send anything until the player presses Send.

## Permissions and controls

Internet access supports official sign-in, account/history reads, and explicit AI questions. Network-state access supports scheduled work. Boot-completed handling restores schedules. Android notification permission allows expiry, farming, resin, and explicit test notices. Imports/exports use Android’s document picker; Wishkeep does not request broad storage, contacts, location, microphone, camera, accessibility, root, a VPN, or an interception certificate.

| Control | Effect |
| --- | --- |
| Auto-refresh HoYoLAB readings | Toggles scheduled account readings. It does not control authorized wish imports or override their paused preference. |
| Automatic wish import | Controls automatic initial, due foreground and background wish checks for supported account sessions and saved history links. Turning it off can cancel ongoing automatic work; turning it on deliberately resumes eligible checks. |
| Check for new wishes | Requests one explicit wish-only refresh when authorized, subject to a short cooldown. It does not enable a paused automatic preference. |
| Disconnect account | Removes the native account record and cached snapshot, cancels account work, clears its resin reading, and removes a matching account-owned wish credential. Saved wishes remain. |
| Disconnect history | Removes that history credential, pauses automatic wish import, and retains the archive and linked-account identity. A deliberately requested wish check can generate usable authorization when supported; reconnecting alone does not resume a paused preference. |
| Erase wish history | Removes the archive and history credential after confirmation and pauses automatic wish import. The linked HoYoLAB identity remains; only a deliberately requested import/check or resuming the preference can retrieve available wishes again when authorized. Other feature settings remain. |
| AI: Clear chat / Disconnect | Clears conversation or removes relay credentials respectively; neither erases wishes or account data. |
| Reminders / Saved plans / Wallet | Disable alerts, remove material selections, replace/delete plans, or change explicit manual balances. |

A linked HoYoLAB UID binds imports and history changes even after the wish archive is cleared. The native app restores this binding on cold start before history mutations. Disconnect the account before importing another UID; a retained incompatible archive must also be cleared deliberately. A pasted history link must establish its own returned UID and cannot borrow this binding to authenticate an empty result.

Disconnecting in Wishkeep removes its local connection. It does not revoke all sessions on HoYoverse or sign out other devices. Use official account controls for account-wide session management. Exported files and clipboard copies remain where the player placed them.
