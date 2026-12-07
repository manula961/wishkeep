# Connecting Wishkeep 1.3.1 to Genshin

Start with **Sync → Connect account for automatic import**. A verified account session with supported wish credentials lets Wishkeep import automatically without repeatedly copying a history link. The first sign-in and any later verification still happen on the visible official page. A complete game-generated history URL remains a secondary fallback. A UID or public profile alone is not authorization.

## Connect on the phone

1. Install and open `Wishkeep-v1.3.1-preview.apk` on Android 8.0 or newer.
2. Open **Sync → Connect account for automatic import**. Check the official HTTPS hostname displayed above the page. This wish-access route starts at `https://genshin.hoyoverse.com/en/gift`.
3. Sign in on that official Genshin page using the account that owns the desired Global role. Complete its verification there. No redemption code is needed, and Wishkeep does not redeem one. No password, cookie, or one-time code needs to be sent to ChatGPT.
4. Tap **Connect signed-in account**. The page closes and the main screen shows the actual verification result. Closing the page is not itself proof of a successful connection.
5. If several game roles are returned, choose the server. Wishkeep automatically favors the role matching an existing archive and rejects a different archive UID.
6. Keep **Automatic wish import** enabled. If the verified session supports wish authorization, importing starts automatically. If the preference was paused earlier, it stays paused until you choose **Resume automatic import**. The card shows the actual result and last successful import.
7. Review the separate source rows under **What is available from the account**. Notes, characters, calculator access, and wishes can succeed or fail independently. Choose **Auto-refresh HoYoLAB readings** for periodic resin and other readings; this setting and Notes permission do not control wish import. Set alert preferences and Android notification permission in Reminders.

For account readings, **Connect HoYoLAB** remains in the game-account section and opens `https://www.hoyolab.com/home`. The sign-in screen also offers **Genshin sign-in for automatic wishes** and **HoYoverse account**. Use the same account on each route. Opening any of these pages does not guarantee that it supplies the stronger wish session.

The login page is a first-party embedded web page, not OAuth. Native code reads its allowlisted session only after the explicit Connect action. Password fields are not read, and the remote page has no Wishkeep JavaScript bridge. [Privacy](../PRIVACY.md)

## If a source is unavailable

| Result | Next step |
| --- | --- |
| No supported session found | Finish the official sign-in and verification, then tap Connect. Reopen the page if the session is incomplete. |
| No Global game role | Check that the same HoYoLAB account owns the desired Genshin Global server. This release does not support the Chinese service. |
| Notes or calculator access needs permission | Open the official HoYoLAB tools, enable the relevant owner-data access there if desired, then refresh. Wishkeep does not change those settings automatically. |
| Account materials unavailable despite a calculator response | The service must confirm that account material data was included. Check inventory access in the official calculator; a generic cost result is not treated as an account shortage or **Enough**. |
| Wish access missing | Choose **Authorize wish access**. Use **Genshin sign-in for automatic wishes** or **HoYoverse account**, sign in with the same account, and connect again. Neither route guarantees the additional session; use **Use a history link instead** if needed. |
| Automatic import is paused | Choose **Resume automatic import** when you want initial and later automatic checks. Connecting or reopening the app does not undo a saved pause. |
| Sign in again / expired | Reconnect on the official page. Cached data keeps its source timestamp; saved wishes remain. |
| Verification or rate limit | Complete the official check or wait before retrying. The app does not bypass CAPTCHA or rate limits. |
| Different UID | Export the existing archive. A linked HoYoLAB UID binds even an empty or cleared archive. Disconnect the account before accepting another UID, erase an incompatible archive deliberately, then connect the other account. |
| Network/server error | Check connectivity and retry later. Do not erase history to repair a network error. |

Basic HoYoLAB cookies can authorize Notes and roster reads. Account-generated wish authorization additionally depends on a valid `cookie_token_v2`, `account_id_v2`, and `account_mid_v2` session. With it, the app requests a temporary authkey; without it, a history URL can supply that authorization. Later checks reuse a valid saved credential. When it expires, a supported linked session can generate a replacement; otherwise the app asks for sign-in or a new fallback link. Neither path promises an unlimited credential lifetime. [Maintainer authentication reference](https://seria.is-a.dev/genshin.py/authentication/) · [Pinned source](SOURCES.md#account-integration-in-120)

## History-link fallback

Open **Sync → Use a history link instead** when account sign-in cannot provide wish access. Paste the entire HTTPS wish-history URL, including its query after `?`, and choose **Connect & import wishes**. With automatic import enabled, Wishkeep can reuse that saved link for later checks until it expires. It contains a secret; keep it out of chat, screenshots, and public reports. A UID, login-page URL, feedback link, or capture script address is not a substitute.

### Obtain a link on Android

[Ascent](https://github.com/4o3F/Ascent) is an optional independent companion with an Android wireless-debugging capture workflow. Wishkeep does not bundle its code, pairing, or capture mechanism. Its [maintainer-linked guide](https://gist.github.com/Mirai0009/8615e52e09083de9c0ea2dc00dc62ea8) explains pairing, connecting, opening Genshin’s **Wish → History**, and copying the resulting URL. The workflow requires Android 11+ wireless debugging and can vary by manufacturer.

After capturing your own URL, paste it in Wishkeep and connect. Android text sharing can also deliver it to Wishkeep’s connection screen. Keep the app open during the first import. Wireless debugging is not required for subsequent saved-URL requests and can be turned off after capture. A fresh link may be needed when that temporary credential expires.

### Obtain a link on PC

Open **Wish → History** in Genshin on the same account and server. Follow the current [Paimon.moe import instructions](https://paimon.moe/wish/import), reviewing the linked capture-script source as appropriate. Transfer the resulting complete URL to your own phone and paste it in Wishkeep. Copy the URL, not the script command. Importing it into another tracker is not required to use it here.

The account sign-in route does not require wireless debugging, root, a VPN, a certificate, or access to another app’s private directory.

## Freshness and older records

Authorized wishes have their own automatic lifecycle: the first import after connection, a due check when the app opens, and requested **15-minute** background opportunities. The displayed next eligibility is the earliest another automatic check can start, not a promised execution time. Notes can be disabled or unavailable while authorized wishes continue importing. Android, connectivity, battery policy, game publication delays, session expiry, and service limits determine actual freshness. This is not live observation of individual pulls.

If the latest pulls are absent, first check whether the game’s own History page shows them. An expired manual URL needs replacement unless the linked account can generate usable authorization. Reconnection preserves saved records. [History behavior](https://snaphutaorp.org/en/features/wish-export)

Use **Import JSON** for an older supported single-account UIGF archive. Accepted rows are merged and duplicate IDs skipped. A linked account’s UID remains binding when the archive is empty/cleared and is restored before mutations on cold start. Disconnect that account before importing a different UID. An independently pasted link with no returned UID cannot use the linked account as proof of its identity.

Nonempty backup imports are conservatively marked as potentially incomplete, even if the file contains a rarity reset. A later live refresh does not certify missing older entries, so this uncertainty remains visible and prevents an exact pity-based budget. Keep original exports when comparing or recovering history.

**Disconnect history** and **Erase wish history** pause automatic wish import, while account readings have their own switch. They do not disconnect HoYoLAB. Refreshing account readings, reconnecting, reopening the app, and scheduled jobs leave that pause intact. **Check for new wishes** deliberately requests one wish refresh when access is available without changing the automatic preference; **Resume automatic import** enables ongoing checks. The screen shows the latest 1,000 wishes, while **Export JSON** includes the entire saved archive and no credential. `≥` means the available history has no known reset for that pity count; `≈` means gaps may affect it.

## Testing this installation

**Sync → Test this phone** runs local checks and can create a safe report. The separate test notification needs an explicit request and confirmation. These checks do not log in to HoYoLAB or prove a live import succeeded. Installing the APK and running the flow on the actual phone are still necessary; this chat has no established remote access to that phone. [Phone test guide](PHONE_TEST.md) · [Release verification](VERIFICATION.md)

See [ACCOUNT_SYNC.md](ACCOUNT_SYNC.md) for the exact automatic capability table, unsupported data, and timer behavior.
