package com.wishkeep.app;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.net.ssl.HttpsURLConnection;

/** Read-only client for the game's wish-history service. No login/password or game control. */
final class WishClient {
    interface PageLoader { JSONObject load(String url) throws Exception; }
    private final PageLoader testLoader;
    WishClient() { this(null); }
    WishClient(PageLoader testLoader) { this.testLoader = testLoader; }
    static final class SafeException extends Exception {
        final boolean expired;
        SafeException(String message, boolean expired) { super(message); this.expired = expired; }
    }
    static final class Batch {
        final List<WishRecord> records = new ArrayList<>();
        final Map<String, String> checkpoints = new HashMap<>();
        String uid = "";
        Integer timezone;
        boolean sourceGap;
    }

    private static final String[] POOLS = {"301", "302", "200", "500", "100"};
    private static final String[] NAMES = {"Character Event", "Weapon Event", "Standard", "Chronicled", "Beginners' Wish"};
    private static final int MAX_PAGES_PER_BANNER = 500;
    private static final int MAX_RECORDS = 50000;
    private static final int RESPONSE_LIMIT = 2 * 1024 * 1024;
    private long deadline, lastRequest;

    Batch fetch(HistoryLink link, Map<String, String> previousCheckpoints,
                WishRepository.ProgressListener listener) throws Exception {
        deadline = System.nanoTime() + 8L * 60 * 1000000000L;
        Batch batch = new Batch();
        batch.timezone = link.timezone();
        Set<String> seenIds = new HashSet<>();
        for (int typeIndex = 0; typeIndex < POOLS.length; typeIndex++) {
            String type = POOLS[typeIndex];
            String checkpoint = previousCheckpoints.get(type);
            String cursor = "0", newest = "";
            boolean finished = false, overlapped = false;
            for (int page = 1; page <= MAX_PAGES_PER_BANNER; page++) {
                checkCancelled();
                if (listener != null) listener.onProgress("Checking " + NAMES[typeIndex] + " · page " + page);
                String requestUrl = link.requestUrl(type, page, cursor);
                JSONObject response = testLoader == null ? request(requestUrl) : testLoader.load(requestUrl);
                JSONObject data = response.optJSONObject("data");
                if (data == null || !(data.opt("list") instanceof JSONArray))
                    throw new SafeException("The wish-history service returned an unexpected response. Please try again later.", false);
                JSONArray list = data.getJSONArray("list");
                String responseRegion = data.optString("region", "");
                if (batch.timezone == null) batch.timezone = timezoneFor(responseRegion);
                if (list.length() == 0) { finished = true; break; }
                String nextCursor = "";
                for (int i = 0; i < list.length(); i++) {
                    JSONObject row = list.getJSONObject(i);
                    WishRecord record = parseRecord(row, "", link.lang);
                    if (!record.pool().equals(type))
                        throw new SafeException("The service returned an unexpected banner type. No data was changed.", false);
                    if (batch.uid.isEmpty()) batch.uid = record.uid;
                    else if (!batch.uid.equals(record.uid))
                        throw new SafeException("The service returned records for different accounts. No data was changed.", false);
                    if (newest.isEmpty()) newest = record.id;
                    if (!"0".equals(cursor) && WishRecord.compareIds(record.id, cursor) >= 0)
                        throw new SafeException("Wish-history pagination did not advance. Please retry; no partial data was saved.", false);
                    if (!nextCursor.isEmpty() && WishRecord.compareIds(record.id, nextCursor) >= 0)
                        throw new SafeException("Wish-history records arrived out of order. Please retry later.", false);
                    nextCursor = record.id;
                    if (!seenIds.add(record.id))
                        throw new SafeException("The service returned the same wish ID in different banner pools. No data was changed; please try again later.", false);
                    if (checkpoint != null && checkpoint.equals(record.id)) {
                        overlapped = true; finished = true; break;
                    }
                    batch.records.add(record);
                    if (batch.records.size() > MAX_RECORDS)
                        throw new SafeException("This history is too large for one refresh. Import a UIGF backup first, then try again.", false);
                }
                if (finished) break;
                if (nextCursor.isEmpty() || nextCursor.equals(cursor))
                    throw new SafeException("Wish-history pagination stalled. Please try again later.", false);
                cursor = nextCursor;
                // Always follow end_id until an empty page; the service may return fewer than 20 records.
            }
            if (!finished)
                throw new SafeException("This banner exceeded the import page limit. No partial data was saved.", false);
            if (!newest.isEmpty()) batch.checkpoints.put(type, newest);
            if (checkpoint != null && !overlapped) batch.sourceGap = true;
        }
        return batch;
    }

    private JSONObject request(String secretUrl) throws Exception {
        for (int attempt = 0; attempt < 4; attempt++) {
            checkCancelled();
            long gap = 1000 - (System.nanoTime() - lastRequest) / 1000000L;
            if (gap > 0) Thread.sleep(gap);
            HttpsURLConnection connection = null;
            try {
                lastRequest = System.nanoTime();
                connection = (HttpsURLConnection) new URL(secretUrl).openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(20000);
                connection.setInstanceFollowRedirects(false);
                connection.setUseCaches(false);
                connection.setRequestProperty("Accept", "application/json");
                connection.setRequestProperty("User-Agent", "Wishkeep/" + BuildConfig.VERSION_NAME + " Android");
                int code = connection.getResponseCode();
                if ((code == 429 || code == 502 || code == 503 || code == 504) && attempt < 3) {
                    Thread.sleep((attempt + 1L) * 2000); continue;
                }
                if (code >= 300 && code < 400)
                    throw new SafeException("The service tried to redirect the history request. Refresh was stopped to protect your link.", false);
                if (code != 200)
                    throw new SafeException("The wish-history service could not be reached (HTTP " + code + "). Try again later.", false);
                String body;
                try (InputStream input = connection.getInputStream(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                    byte[] bytes = new byte[8192]; int count;
                    while ((count = input.read(bytes)) != -1) {
                        checkCancelled();
                        if (output.size() + count > RESPONSE_LIMIT)
                            throw new SafeException("The wish-history response was too large. Refresh was stopped.", false);
                        output.write(bytes, 0, count);
                    }
                    body = new String(output.toByteArray(), StandardCharsets.UTF_8);
                }
                JSONObject response = new JSONObject(body);
                if (!response.has("retcode"))
                    throw new SafeException("The wish-history service returned an unrecognized response.", false);
                int retcode = response.getInt("retcode");
                if (retcode == 0) return response;
                if (retcode == -101 || retcode == -109)
                    throw new SafeException("Your wish-history link has expired or is no longer accepted. Open Wish History in the game and connect a fresh link. Your saved wishes are safe.", true);
                String message = response.optString("message", "").toLowerCase(Locale.ROOT);
                if ((message.contains("frequen") || message.contains("too many") || message.contains("rate limit")) && attempt < 3) {
                    Thread.sleep((attempt + 1L) * 2000); continue;
                }
                if (retcode == -100)
                    throw new SafeException("The game rejected this history link. Copy the complete link from Wish History and try again.", false);
                throw new SafeException("The game could not return wish history (code " + retcode + "). Try a fresh link or retry later.", false);
            } catch (SafeException | InterruptedException e) {
                throw e;
            } catch (SocketTimeoutException e) {
                if (attempt == 3) throw new SafeException("The wish-history service timed out. Your saved wishes are unchanged; try again on a stable connection.", false);
            } catch (org.json.JSONException | IllegalArgumentException e) {
                throw new SafeException("The game returned an unsupported wish-history format. No partial data was saved.", false);
            } catch (java.io.IOException e) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
                throw new SafeException("Unable to reach HoYoverse. Check your internet connection and try again.", false);
            } finally {
                if (connection != null) connection.disconnect();
            }
        }
        throw new SafeException("Refresh could not finish. Try again later.", false);
    }

    private void checkCancelled() throws InterruptedException, SafeException {
        if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
        if (System.nanoTime() > deadline)
            throw new SafeException("This refresh took too long. No partial data was saved. Try again on a faster connection.", false);
    }

    static WishRecord parseRecord(JSONObject row, String uid, String lang) throws Exception {
        return UigfCodec.parseRecord(row, uid, lang);
    }

    static Integer timezoneFor(String region) {
        switch (region) {
            case "os_usa": return -5;
            case "os_euro": return 1;
            case "os_asia": case "os_cht": return 8;
            default: return null;
        }
    }
}
