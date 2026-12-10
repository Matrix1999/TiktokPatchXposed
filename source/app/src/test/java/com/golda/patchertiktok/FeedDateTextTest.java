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
    @Test public void validatesEpoch() {
        assertEquals(DATE, FeedDateText.millis(DATE / 1000L, DATE));
        assertEquals(0, FeedDateText.millis(0, DATE));
        assertEquals(0, FeedDateText.millis(Long.MAX_VALUE, DATE));
        assertEquals(0, FeedDateText.millis(DATE / 1000L + 172800, DATE));
    }
}
