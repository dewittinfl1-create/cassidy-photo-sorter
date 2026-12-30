package com.dewitt.cassidyphotosorter;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Plain-language formatting: sizes, dates, counts. */
final class Fmt {

    private Fmt() {
    }

    private static final SimpleDateFormat DAY =
            new SimpleDateFormat("MMM d, yyyy", Locale.US);
    private static final SimpleDateFormat MONTH =
            new SimpleDateFormat("MMMM yyyy", Locale.US);
    private static final SimpleDateFormat MONTH_KEY =
            new SimpleDateFormat("yyyy-MM", Locale.US);

    static String size(long bytes) {
        if (bytes < 1024) return bytes + " B";
        double kb = bytes / 1024.0;
        if (kb < 1024) return String.format(Locale.US, "%.0f KB", kb);
        double mb = kb / 1024.0;
        if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb);
        double gb = mb / 1024.0;
        return String.format(Locale.US, "%.2f GB", gb);
    }

    static String day(long millis) {
        return millis > 0 ? DAY.format(new Date(millis)) : "date unknown";
    }

    static String monthLabel(long millis) {
        return MONTH.format(new Date(millis));
    }

    static String monthKey(long millis) {
        return MONTH_KEY.format(new Date(millis));
    }

    static String photos(int n) {
        return n + (n == 1 ? " photo" : " photos");
    }

    static String countSize(int n, long bytes) {
        return photos(n) + " · " + size(bytes);
    }
}
