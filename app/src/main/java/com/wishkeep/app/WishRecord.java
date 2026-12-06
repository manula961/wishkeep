package com.wishkeep.app;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.Comparator;

/** One immutable wish. IDs are decimal strings, never floating point numbers. */
public final class WishRecord {
    public final String uid, id, name, itemId, itemType, gachaType, time, lang;
    public final int rank;
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter
            .ofPattern("uuuu-MM-dd HH:mm:ss").withResolverStyle(ResolverStyle.STRICT);

    public WishRecord(String uid, String id, String name, String itemId, String itemType,
                      String gachaType, String time, int rank, String lang) {
        if (uid == null || !uid.matches("[0-9]{5,16}"))
            throw new IllegalArgumentException("A wish has an invalid account UID.");
        if (id == null || !id.matches("[1-9][0-9]{0,18}"))
            throw new IllegalArgumentException("A wish has a missing or invalid record ID.");
        if (gachaType == null || !gachaType.matches("[0-9]{1,6}"))
            throw new IllegalArgumentException("A wish has an invalid banner type.");
        if (rank < 3 || rank > 5)
            throw new IllegalArgumentException("Every wish must include rank_type (3, 4, or 5). Export an enriched wish-history file.");
        try {
            if (time == null || time.length() != 19) throw new IllegalArgumentException();
            LocalDateTime.parse(time, TIME_FORMAT);
        } catch (Exception e) {
            throw new IllegalArgumentException("A wish has an invalid date. Use YYYY-MM-DD HH:mm:ss.");
        }
        // HoYoverse commonly returns item_id:"". Preserve it; inventing an ID from
        // a translated name would be lossy. UIGF requires a string, not a nonempty one.
        if (itemId == null) itemId = "";
        if (!itemId.matches("[0-9]{0,20}"))
            throw new IllegalArgumentException("A wish has an invalid item_id.");
        if (name != null && name.length() > 240)
            throw new IllegalArgumentException("A wish name is too long.");
        if (itemType != null && itemType.length() > 80)
            throw new IllegalArgumentException("A wish item type is too long.");
        if (lang == null || !lang.matches("[A-Za-z_-]{2,12}")) lang = "en";
        this.uid = uid;
        this.id = id;
        this.name = name == null || name.trim().isEmpty()
                ? (itemId.isEmpty() ? "Unknown item" : "Item " + itemId) : name;
        this.itemId = itemId;
        this.itemType = itemType == null ? "" : itemType;
        this.gachaType = gachaType;
        this.time = time;
        this.rank = rank;
        this.lang = lang;
    }

    public String pool() { return poolFor(gachaType); }

    public static String poolFor(String type) { return "400".equals(type) ? "301" : type; }

    public static int compareIds(String left, String right) {
        int length = Integer.compare(left.length(), right.length());
        return length == 0 ? left.compareTo(right) : length;
    }

    public static final Comparator<WishRecord> NEWEST_FIRST =
            (a, b) -> compareIds(b.id, a.id);
}
