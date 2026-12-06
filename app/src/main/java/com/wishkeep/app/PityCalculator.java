package com.wishkeep.app;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Counts observed records, without inventing missing history or featured guarantees. */
public final class PityCalculator {
    private PityCalculator() {}

    /** A rarity anchor does not prove that a backup includes every intervening wish. */
    public static boolean historyMayHaveGaps(int recordCount, long lastSync, boolean recordedGap) {
        // Before import provenance was stored, an archive with records but no completed
        // game refresh can only have come from a file. Keep that legacy case uncertain.
        return recordedGap || (recordCount > 0 && lastSync <= 0);
    }

    public static final class Banner {
        public final String key, title;
        public final int cap5;
        public int total, fiveStars, fourStars, pity5, pity4;
        public boolean known5, known4;
        Banner(String key, String title, int cap5) {
            this.key = key; this.title = title; this.cap5 = cap5;
        }
    }

    public static List<Banner> calculate(List<WishRecord> records) {
        Map<String, Banner> banners = new LinkedHashMap<>();
        banners.put("301", new Banner("301", "Character Event", 90));
        banners.put("302", new Banner("302", "Weapon Event", 80));
        banners.put("200", new Banner("200", "Standard", 90));
        banners.put("500", new Banner("500", "Chronicled", 90));
        banners.put("100", new Banner("100", "Beginners' Wish", 0));
        List<WishRecord> sorted = new ArrayList<>(records);
        sorted.sort(WishRecord.NEWEST_FIRST);
        for (WishRecord record : sorted) {
            String key = record.pool();
            Banner banner = banners.get(key);
            if (banner == null) {
                banner = new Banner(key, "Banner " + key, 0);
                banners.put(key, banner);
            }
            banner.total++;
            if (record.rank == 5) banner.fiveStars++;
            if (record.rank == 4) banner.fourStars++;
            if (!banner.known5) {
                if (record.rank == 5) banner.known5 = true;
                else banner.pity5++;
            }
            if (!banner.known4) {
                if (record.rank >= 4) banner.known4 = true;
                else banner.pity4++;
            }
        }
        return new ArrayList<>(banners.values());
    }
}
