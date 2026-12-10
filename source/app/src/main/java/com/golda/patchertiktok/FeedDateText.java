package com.golda.patchertiktok;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Conservative display-date recognition: never turn arbitrary counts or labels into dates. */
final class FeedDateText {
    private static final long EARLIEST = 1_400_000_000_000L;
    private static final String[] PATTERNS = {
            "M/d", "MM/dd", "d/M", "dd/MM", "M/d/yy", "M/d/yyyy", "d/M/yy", "d/M/yyyy",
            "MM/dd/yy", "MM/dd/yyyy", "dd/MM/yy", "dd/MM/yyyy", "yyyy/M/d", "yyyy/MM/dd",
            "M-d", "MM-dd", "d-M", "dd-MM", "yyyy-M-d", "yyyy-MM-dd",
            "d.M", "dd.MM", "d.M.yy", "d.M.yyyy", "dd.MM.yyyy", "d MMM", "MMM d", "MMM d, yyyy", "d MMM yyyy",
            "d MMMM", "MMMM d", "d MMMM yyyy", "MMMM d, yyyy"};

    private FeedDateText() { }

    static long millis(long seconds, long now) {
        if (seconds < EARLIEST / 1000L || seconds > now / 1000L + 86_400L) return 0;
        return seconds * 1000L;
    }

    static boolean matches(String shown, long millis, Locale locale, TimeZone zone) {
        if (shown == null || shown.isEmpty() || millis < EARLIEST) return false;
        Date date = new Date(millis);
        for (String pattern : PATTERNS) {
            SimpleDateFormat format = new SimpleDateFormat(pattern, locale);
            format.setTimeZone(zone);
            if (shown.equals(format.format(date))) return true;
        }
        return false;
    }
}
