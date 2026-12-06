# Test Wishkeep 1.3.0 on your Android phone

## Companion checks added in 1.3

After the existing install, account and notification checks below, open **Today → More of your adventure**:

1. Refresh My account and compare exploration/endgame/Diary results with the official account. Test an unavailable/private source and verify it stays unknown or retains its visibly timestamped previous reading. Diary income must not be mistaken for wallet balance.
2. Save a team, personal task, date and guide note. Close/reopen the app and confirm encrypted persistence. Enter unfinished form text, switch into Demo, verify it is hidden, then exit Demo and check restoration.
3. Export the companion backup. Change a saved entry, start import, then confirm the intended replacement. An invalid backup must retain the previous workspace. The companion file is separate from wish-history export.
4. Add the home-screen widget through Checklist. Compare resin reading age, estimated count, selected domain materials and server reset. Check after launcher resize, app restart, reboot and a later successful account refresh. Android's periodic redraw does not guarantee minute-by-minute changes.
5. Save a personal date, choose **Add to phone calendar**, and inspect the title, start/end times and notes before saving in the calendar app. Choose its alert there. A phone without a calendar app should show an availability message.
6. Open an official map/check-in/community page. Any sign-in or reward claim is performed on that official service. Return and refresh the corresponding native status; opening the page alone must not mark a reward claimed.

These are device acceptance steps, not claims that the tests have already run. Host fixtures cannot establish launcher behavior, real document-provider persistence, account permissions, or delivery under the phone manufacturer's battery restrictions.

The phone must run the installed app for a real device result. **Giving permission in ChatGPT does not create a remote connection**, and host tests or a screenshot preview do not establish that this phone, official sign-in, or live account sync has passed.

## Install and run the local checks

1. Download and open **`Wishkeep-v1.3.0-preview.apk`** on Android 8.0 or newer. Allow the chosen browser/file manager to install that APK if Android asks. Update over an older preview only when its package and signing certificate are compatible; export wish history before replacing an installation.
2. Open Wishkeep, exit Demo, and choose **Sync → Test this phone**.
3. Tap **Run phone checks** and keep the app open until the operation finishes.
4. Review every result. **Information**, **Not tested**, and errors are not passes.
5. Tap **Copy report** to copy the safe JSON, or **Save report** to choose a file destination. Attach the report yourself if support is needed.

The report is not uploaded automatically. These checks use temporary resources and do not sign in to HoYoLAB or import a real account. Enabled account/history refresh is a separate operation.

## Test an immediate notification

If Android blocks notifications, use the notification-permission control first. Tap **Send test notification**, open the notification shade, and either tap the Wishkeep phone-test notification, use its **I saw it** action, or return and press **I saw the notification**.

The test notification has its own channel and identity. It does not change the saved resin reading, selected farming materials, or reminder schedules. It disappears after acknowledgment or a short timeout. Send a new one to retry.

| Report outcome | What it establishes |
| --- | --- |
| Requested | The call to Android’s notification API returned successfully |
| Manually confirmed | The player pressed the confirmation button in Wishkeep |
| Notification interaction | Android returned through the current test notification’s bound tap/action |
| Not tested / blocked | No successful observation was recorded, or settings prevented the request |

An immediate observed notification does not prove an overnight reminder, background job, sound, or reboot behavior. Battery policy and manufacturer restrictions require separate checks.

## What the diagnostic checks

| Area | Actual local probe |
| --- | --- |
| Interface | Required modules/controls, viewport fit, and a JavaScript-to-Android state round trip |
| Pictures | A bundled character portrait and weapon picture load and decode in the installed WebView |
| Calculations | Fixed character, artifact, wallet, resin, calendar, plan-schema, and wallet-schema fixtures |
| Private files/preferences | Write, read/commit, and remove separately named temporary resources |
| SQLite | Commit/query and transaction rollback in a separate temporary database |
| Encryption | A separate temporary Android Keystore AES-GCM key; encryption/decryption and altered-ciphertext rejection |
| Cleanup | Whether diagnostic-owned resources were removed |
| Device settings | Android/WebView versions, notification settings/channels, and battery-optimization state |

The probes do not read the real wish archive, account/history credentials, plans, wallet, or reminder configuration. The temporary Keystore result does not prove an existing credential can be unlocked or that the device provides hardware-backed keys. A same-process storage round trip does not establish reboot persistence.

The native operation has a 40-second deadline; image probes have shorter local timeouts. A late result cannot turn a timed-out check into a pass. Cleanup is attempted when the operation returns. Abrupt Android process death can leave isolated temporary resources; rerun and inspect the actual result.

## Separately test the real account connection

1. Open **Sync → Connect HoYoLAB**. Sign in on the official HTTPS page and complete any verification there. Do not put a login code or password into chat.
2. Tap **Connect signed-in account**. Wait for native verification and choose a returned Global role if prompted. The page closing alone is not a successful-login result.
3. Review **What is available from the account**. Compare the displayed UID/server privately with the intended game account. Inspect each notes, characters, calculator, and wishes result and its timestamp.
4. Compare a resin reading, a character level, and an equipped weapon with the game or official tools. HoYoLAB readings can lag. Unknown fields must stay unavailable rather than looking like synced zeroes.
5. In Enhance, select an owned character or equipped weapon and a higher supported target. For Talent, select a named returned invested talent and count 1. Check that current levels fill and material requirements/shortages have a source timestamp. The service must confirm account material access; otherwise the result stays unavailable. **Enough** means the service credits enough for that plan, potentially including craftable items, without reporting an exact bag stack.
6. Check wishes separately. If the official session supplies the additional valid wish cookies, the app may request authorization and import. If it does not, verify the unavailable status and use the [history-link fallback](CONNECTING.md#history-link-fallback). Do not assume notes access grants wish access.
7. After a successful import, compare records with the game’s published history and export a backup. Missing newly made pulls can reflect publication delay; missing old records cannot be reconstructed without an older backup.

A session that expires, requires verification, or lacks notes/calculator permissions should show a clear source result and retain the previous successful timestamp. Reconnect or use official tool settings when instructed. No successful live sign-in or import has been established by this development session; this procedure is how to obtain that evidence on the phone.

## Check account switching and refresh controls

Use a controlled test installation or export the real archive before any erase/switch test.

| Action | Expected result |
| --- | --- |
| Import another UID while account A is linked | Reject it, including when the wish archive is empty |
| Import a nonempty matching-UID backup | Merge accepted records while retaining the possible-gap notice; a reset in the file must not turn uncertain pity into an exact budget |
| Paste a history link returning no UID | Do not treat the HoYoLAB account as proof of that independent link’s owner. Such a link cannot verify an existing/linked account; explicitly role-authorized generated empty history is a different case. |
| Erase wish history while account A stays linked | Archive/credential removed and wish auto-refresh paused; account A still binds history imports |
| Restart after clearing history | The native app restores the linked-account binding before allowing history mutations; another UID remains rejected |
| Disconnect history | Remove its credential and pause automatic wish refresh; retain the HoYoLAB account, its binding, and saved records |
| Manually refresh the linked account afterward | Supported wishes may be retrieved again by this explicit action |
| Turn off account readings | Stop that scheduled route; the separate history switch controls wish background work |
| Disconnect account | Remove its session/snapshot and resin reading, cancel owned account work, and remove a matching generated wish credential; saved history remains |
| Deliberately switch accounts | Export, Disconnect account, erase the old archive if needed, then connect the other account |

Clearing a wish archive alone is **not** an account switch. Both the linked account and the retained archive identity must allow the new UID. A separately supplied history connection is not blindly removed just because the account linker disconnects.

## Check real resin and background behavior

Set a resin threshold and notification preference after receiving an account reading. Account alerts should identify the HoYoLAB-derived estimate and use the returned capacity. Readings above the threshold should not repeatedly alert on each refresh; a new actual reading below it permits a later threshold alert. After spending/refilling, refresh the account and inspect the timestamp. Returned over-cap counts should not gain invented natural regeneration.

Test notification permission denied/allowed, channel blocking, and a later real reminder separately from the immediate test. Check screen-off operation and a reboot under the phone’s normal battery settings. Android can delay the requested account/history jobs and inexact alarms. Force-stop prevents normal background operation until the app is reopened. The app does not promise exact-minute notifications.

For Ask AI, connect a separately deployed relay and send a real question only after its configuration is complete. Account connection does not automatically share account data with AI. Mock browser answers do not activate that service.

If personal AI chat or an unsent draft exists, enter **Try demo** and visit Ask AI. Verify that messages, the draft, and connection settings are hidden and AI actions are disabled. Exit Demo and check the personal interface separately. This display check does not test a live AI request or erase saved data.

## Report contents and failures

The safe report includes app version, manufacturer/model, Android/API and WebView versions, viewport, timestamps, fixed test labels/results, and notification acknowledgment. It excludes UID, wishes, account cookies, history URLs, API keys, relay credentials/address, AI messages, Android ID/serial number, and raw exception text.

The diagnostic still marks live game synchronization, live AI, and delayed delivery as untested: it does not automatically convert the separate manual observations above into diagnostic passes. Record those outcomes in plain language without personal game data or secrets.

If the APK cannot install or the app closes before diagnostics opens, record the exact Android error or a screenshot of the failure. No in-app report exists before the app starts. Export history before uninstalling to resolve a signature mismatch. [Account scope](ACCOUNT_SYNC.md) · [Host testing](TESTING.md) · [Recorded release verification](VERIFICATION.md)
