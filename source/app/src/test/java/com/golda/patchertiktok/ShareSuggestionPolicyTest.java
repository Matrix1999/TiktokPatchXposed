package com.golda.patchertiktok;

import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.List;
import java.util.Collections;
import org.junit.Test;

public class ShareSuggestionPolicyTest {
    @Test public void removesOnlyChosenDisplayRow() {
        List<String> original = Arrays.asList("alice", "bob", "special action", "alice");
        String key = ShareSuggestionPolicy.key("alice");
        List<String> result = ShareSuggestionPolicy.filter(original, ShareSuggestionPolicy.read(key), ShareSuggestionPolicy::key);
        assertEquals(Arrays.asList("bob", "special action"), result);
        assertEquals(4, original.size());
        assertSame(original, ShareSuggestionPolicy.filter(original, Collections.emptySet(), ShareSuggestionPolicy::key));
    }
    @Test public void hiddenKeysPersistWithoutRawNamesOrDuplicates() {
        String key = ShareSuggestionPolicy.key("12345");
        assertEquals(64, key.length());
        assertEquals(key, ShareSuggestionPolicy.add(ShareSuggestionPolicy.add("", key), key));
        assertEquals(1, ShareSuggestionPolicy.read("invalid," + key).size());
        assertEquals("", ShareSuggestionPolicy.key(null));
        assertEquals("", ShareSuggestionPolicy.add("", "invalid"));
    }
}
