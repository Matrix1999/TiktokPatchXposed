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

    private static final java.util.regex.Pattern COMPACT = java.util.regex.Pattern.compile(
            "^([0-9]{1,5})\\s*(s|sec|m|min|h|hr|d|w|wk|mo|y|yr)(?:s)?$",
            java.util.regex.Pattern.CASE_INSENSITIVE);

    private FeedDateText() { }

    /** Compact English feed ages. Match against the real epoch, never use the age as a date. */
    static boolean compactRelative(String shown, long millis, long now) {
        if (shown == null || millis < EARLIEST || millis > now) return false;
        java.util.regex.Matcher match = COMPACT.matcher(shown.trim());
        if (!match.matches()) return false;
        long count = Long.parseLong(match.group(1));
        long unit;
        switch (match.group(2).toLowerCase(Locale.ROOT)) {
            case "s": case "sec": unit = 1000L; break;
            case "m": case "min": unit = 60_000L; break;
            case "h": case "hr": unit = 3_600_000L; break;
            case "d": unit = 86_400_000L; break;
            case "w": case "wk": unit = 604_800_000L; break;
            case "mo": unit = 2_629_746_000L; break;
            case "y": case "yr": unit = 31_556_952_000L; break;
            default: return false;
        }
        long elapsed = now - millis;
        // Accept floor/round/ceil and a small boundary allowance for cached display strings.
        long tolerance = Math.min(unit / 10, 60_000L);
        return elapsed >= Math.max(0, (count - 1) * unit - tolerance)
                && elapsed <= (count + 1) * unit + tolerance;
    }

    static String combine(String original, String full, boolean relative) {
        return relative ? original + " · " + full : full;
    }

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
