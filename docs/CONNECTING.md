# Connecting Wishkeep 1.3.0 to Genshin

Start with **Sync → Connect HoYoLAB**. The new account route can supply supported readings and, when the session includes the additional wish credential, generate wish authorization. A complete game-generated history URL remains a supported fallback. A UID or public profile alone is not authorization.

## Connect on the phone

1. Install and open `Wishkeep-v1.3.0-preview.apk` on Android 8.0 or newer.
2. Open **Sync → Connect HoYoLAB**. Check the official HTTPS hostname displayed above the page.
3. Sign in on HoYoLAB’s page using the account that owns the desired Global Genshin role. Complete its verification there. No password, cookie, or one-time code needs to be sent to ChatGPT.
4. Tap **Connect signed-in account**. The page closes and the main screen shows the actual verification result. Closing the page is not itself proof of a successful connection.
5. If several game roles are returned, choose the server. Wishkeep automatically favors the role matching an existing archive and rejects a different archive UID.
6. Review each source under **What is available from the account**. A source can be synced, not synced, unavailable, blocked, expired, or in error independently of the others.
7. Leave **Auto-refresh HoYoLAB readings** enabled to request periodic readings. History has a separate refresh switch. Set alert preferences and Android notification permission in Reminders.

The login page is a first-party embedded web page, not OAuth. Native code reads its allowlisted session only after the explicit Connect action. Password fields are not read, and the remote page has no Wishkeep JavaScript bridge. [Privacy](../PRIVACY.md)

## If a source is unavailable

| Result | Next step |
| --- | --- |
| No supported session found | Finish the official sign-in and verification, then tap Connect. Reopen the page if the session is incomplete. |
| No Global game role | Check that the same HoYoLAB account owns the desired Genshin Global server. This release does not support the Chinese service. |
| Notes or calculator access needs permission | Open the official HoYoLAB tools, enable the relevant owner-data access there if desired, then refresh. Wishkeep does not change those settings automatically. |
| Account materials unavailable despite a calculator response | The service must confirm that account material data was included. Check inventory access in the official calculator; a generic cost result is not treated as an account shortage or **Enough**. |
| Wish access missing | Reopen Connect, visit **HoYoverse account**, sign in with the same account, and connect again. The page may supply the additional session but this is not guaranteed. Use the history-link fallback if needed. |
| Sign in again / expired | Reconnect on the official page. Cached data keeps its source timestamp; saved wishes remain. |
| Verification or rate limit | Complete the official check or wait before retrying. The app does not bypass CAPTCHA or rate limits. |
| Different UID | Export the existing archive. A linked HoYoLAB UID binds even an empty or cleared archive. Disconnect the account before accepting another UID, erase an incompatible archive deliberately, then connect the other account. |
| Network/server error | Check connectivity and retry later. Do not erase history to repair a network error. |

Basic HoYoLAB cookies can authorize notes and roster reads. Wish authorization additionally depends on a valid `cookie_token_v2`, `account_id_v2`, and `account_mid_v2` session. With it, the app requests a temporary authkey; without it, the history URL supplies that authorization. Neither path promises an unlimited credential lifetime. [Maintainer authentication reference](https://seria.is-a.dev/genshin.py/authentication/) · [Pinned source](SOURCES.md#account-integration-in-120)

## History-link fallback

Open **Sync** and use the existing history-link connection field. Paste the entire HTTPS wish-history URL, including its query after `?`. It contains a secret; keep it out of chat, screenshots, and public reports. A UID, login-page URL, feedback link, or capture script address is not a substitute.

### Obtain a link on Android

[Ascent](https://github.com/4o3F/Ascent) is an optional independent companion with an Android wireless-debugging capture workflow. Wishkeep does not bundle its code, pairing, or capture mechanism. Its [maintainer-linked guide](https://gist.github.com/Mirai0009/8615e52e09083de9c0ea2dc00dc62ea8) explains pairing, connecting, opening Genshin’s **Wish → History**, and copying the resulting URL. The workflow requires Android 11+ wireless debugging and can vary by manufacturer.

After capturing your own URL, paste it in Wishkeep and connect. Android text sharing can also deliver it to Wishkeep’s connection screen. Keep the app open during the first import. Wireless debugging is not required for subsequent saved-URL requests and can be turned off after capture. A fresh link may be needed when that temporary credential expires.

### Obtain a link on PC

Open **Wish → History** in Genshin on the same account and server. Follow the current [Paimon.moe import instructions](https://paimon.moe/wish/import), reviewing the linked capture-script source as appropriate. Transfer the resulting complete URL to your own phone and paste it in Wishkeep. Copy the URL, not the script command. Importing it into another tracker is not required to use it here.

The account sign-in route does not require wireless debugging, root, a VPN, a certificate, or access to another app’s private directory.

## Freshness and older records

Account checks are requested about every 15 minutes, with less frequent roster/wish work; the separate history scheduler requests hourly opportunities. Android, connectivity, battery policy, game publication delays, session expiry, and service limits determine actual freshness. This is not live observation of individual pulls.

If the latest pulls are absent, first check whether the game’s own History page shows them. An expired manual URL needs replacement unless the linked account can generate usable authorization. Reconnection preserves saved records. [History behavior](https://snaphutaorp.org/en/features/wish-export)

Use **Import JSON** for an older supported single-account UIGF archive. Accepted rows are merged and duplicate IDs skipped. A linked account’s UID remains binding when the archive is empty/cleared and is restored before mutations on cold start. Disconnect that account before importing a different UID. An independently pasted link with no returned UID cannot use the linked account as proof of its identity.

Nonempty backup imports are conservatively marked as potentially incomplete, even if the file contains a rarity reset. A later live refresh does not certify missing older entries, so this uncertainty remains visible and prevents an exact pity-based budget. Keep original exports when comparing or recovering history.

**Disconnect history** and **Erase wish history** pause wish auto-refresh, while account readings have their own switch. They do not disconnect HoYoLAB. Explicit manual account refresh may retrieve supported wishes again; disabling automatic refresh does not disable a deliberately requested refresh. The screen shows the latest 1,000 wishes, while **Export JSON** includes the entire saved archive and no credential. `≥` means the available history has no known reset for that pity count; `≈` means gaps may affect it.

## Testing this installation

**Sync → Test this phone** runs local checks and can create a safe report. The separate test notification needs an explicit request and confirmation. These checks do not log in to HoYoLAB or prove a live import succeeded. Installing the APK and running the flow on the actual phone are still necessary; this chat has no established remote access to that phone. [Phone test guide](PHONE_TEST.md) · [Release verification](VERIFICATION.md)

See [ACCOUNT_SYNC.md](ACCOUNT_SYNC.md) for the exact automatic capability table, unsupported data, and timer behavior.
