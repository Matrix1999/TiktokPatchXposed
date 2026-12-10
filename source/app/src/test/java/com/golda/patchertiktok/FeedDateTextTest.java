package com.golda.patchertiktok;

import static org.junit.Assert.*;
import java.util.Locale;
import java.util.TimeZone;
import org.junit.Test;

public class FeedDateTextTest {
    private static final long DATE = 1795617168000L; // 25 November 2026, UTC
    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");
    @Test public void recognizesDateNotCounts() {
        assertTrue(FeedDateText.matches("11/25", DATE, Locale.US, UTC));
        assertTrue(FeedDateText.matches("25/11", DATE, Locale.US, UTC));
        assertTrue(FeedDateText.matches("25 Nov", DATE, Locale.US, UTC));
        assertFalse(FeedDateText.matches("11/24", DATE, Locale.US, UTC));
        assertFalse(FeedDateText.matches("15,330 views", DATE, Locale.US, UTC));
        assertFalse(FeedDateText.matches("15330", DATE, Locale.US, UTC));
        assertFalse(FeedDateText.matches(null, DATE, Locale.US, UTC));
    }
    @Test public void recognizesRecentCompactDatesAndRejectsCounts() {
        assertTrue(FeedDateText.compactRelative("8h", DATE, DATE + 8 * 3600000L + 120000L));
        assertTrue(FeedDateText.compactRelative("11h", DATE, DATE + 11 * 3600000L));
        assertTrue(FeedDateText.compactRelative("2d", DATE, DATE + 2 * 86400000L));
        assertTrue(FeedDateText.compactRelative("5m", DATE, DATE + 300000L));
        assertTrue(FeedDateText.compactRelative("30s", DATE, DATE + 30000L));
        assertTrue(FeedDateText.compactRelative("1w", DATE, DATE + 604800000L));
        assertFalse(FeedDateText.compactRelative("2d", DATE, DATE + 3600000L));
        assertFalse(FeedDateText.compactRelative("8h", DATE, DATE - 1));
        assertFalse(FeedDateText.compactRelative("15.3K", DATE, DATE + 3600000L));
        assertFalse(FeedDateText.compactRelative("8 views", DATE, DATE + 8 * 3600000L));
        assertFalse(FeedDateText.compactRelative("15330", DATE, DATE + 3600000L));
    }
    @Test public void preservesRelativeAgeOnly() {
        assertEquals("8h · full", FeedDateText.combine("8h", "full", true));
        assertEquals("full", FeedDateText.combine("11/25", "full", false));
    }
    @Test public void validatesEpoch() {
        assertEquals(DATE, FeedDateText.millis(DATE / 1000L, DATE));
        assertEquals(0, FeedDateText.millis(0, DATE));
        assertEquals(0, FeedDateText.millis(Long.MAX_VALUE, DATE));
        assertEquals(0, FeedDateText.millis(DATE / 1000L + 172800, DATE));
    }
}
