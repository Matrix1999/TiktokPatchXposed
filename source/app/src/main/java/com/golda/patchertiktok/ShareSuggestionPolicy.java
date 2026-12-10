package com.golda.patchertiktok;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/** Local-only display preferences. No contact operations or raw identifiers in preference storage. */
final class ShareSuggestionPolicy {
    private ShareSuggestionPolicy() { }

    static String key(String uid) {
        if (uid == null || uid.isEmpty()) return "";
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(uid.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(64);
            for (byte b : digest) hex.append(Character.forDigit((b & 255) >>> 4, 16)).append(Character.forDigit(b & 15, 16));
            return hex.toString();
        } catch (java.security.NoSuchAlgorithmException e) { return ""; }
    }

    static Set<String> read(String stored) {
        Set<String> keys = new LinkedHashSet<>();
        if (stored != null) for (String key : stored.split(",")) if (key.matches("[0-9a-f]{64}")) keys.add(key);
        return keys;
    }

    static String add(String stored, String key) {
        Set<String> keys = read(stored);
        if (key != null && key.matches("[0-9a-f]{64}")) keys.add(key);
        return String.join(",", keys);
    }

    static <T> List<T> filter(List<T> rows, Set<String> hidden, Function<T, String> key) {
        if (hidden.isEmpty()) return rows;
        List<T> copy = new ArrayList<>(rows.size());
        for (T row : rows) if (!hidden.contains(key.apply(row))) copy.add(row);
        return copy.size() == rows.size() ? rows : copy;
    }
}
