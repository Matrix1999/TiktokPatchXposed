package com.golda.patchertiktok;

import android.content.Context;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Dates as a date and time instead of "2d ago": under feed videos and in story headers, on
 * comments and on reposts. TikTok formats each of these with small static helpers that take
 * milliseconds; while one of the named screens binds, those helpers answer with the absolute time
 * instead. Feed dates use the older prefix helper or the newer inline author-row state.
 * Only existing display dates are changed; model times are not touched.
 */
final class ExactTime {
    private static final String FEED_VM = "com.ss.android.ugc.aweme.feed.assem.videoauthorinfo.VideoAuthorInfoVM";
    private static final String ITEM = "com.ss.android.ugc.aweme.feed.model.VideoItemParams";
    private static final String CELL = "com.ss.android.ugc.aweme.commentv2.commentlist.powercell.BaseCommentCell";
    private static final String COMMENT = "com.ss.android.ugc.aweme.comment.model.Comment";
    /** Repost panels and the profile repost tab: their dates go through the same helpers. */
    private static final String[] REPOSTS = {
            "com.ss.android.ugc.aweme.upvote.detail.panel.UpvotePanelListCell",
            "com.ss.android.ugc.aweme.upvote.detail.replypanel.list.BaseRepostCell",
            "com.ss.android.ugc.aweme.upvote.detail.reposttab.RepostListCell"};
    /** Times TikTok can show: after 2014, before tomorrow. Anything else is a count, not a time. */
    private static final long EARLIEST = 1_400_000_000_000L;

    /** Nesting depth of the screens whose date helpers answer with absolute times. */
    private static final ThreadLocal<int[]> SCOPE = ThreadLocal.withInitial(() -> new int[1]);
    /** The feed post's time in seconds while its row state is built, else 0. */
    private static final ThreadLocal<java.util.ArrayDeque<Long>> POST = ThreadLocal.withInitial(java.util.ArrayDeque::new);

    private ExactTime() { }

    static void install(ClassLoader loader) {
        Set<Method> helpers = new LinkedHashSet<>();
        int scopes = 0;
        Class<?> cell = Hooks.findClass(CELL, loader);
        if (cell != null) {
            for (Method method : Reflect.methods(cell)) {
                Class<?>[] p = method.getParameterTypes();
                if (p.length != 2 || p[0] != int.class || p[1] != boolean.class || method.getReturnType() != void.class) continue;
                List<String> calls = Discovery.invokedBy(cell.getName(), method.getName());
                if (!calls.contains(COMMENT + "#getCreateTime")) continue;
                scopes += scope(method);
                helpers.addAll(dateHelpers(loader, calls));
            }
        }
        for (String name : REPOSTS) {
            Class<?> owner = Hooks.findClass(name, loader);
            if (owner == null) continue;
            for (Method method : Reflect.methods(owner)) {
                if (Modifier.isAbstract(method.getModifiers())) continue;
                Set<Method> found = dateHelpers(loader, Discovery.invokedBy(owner.getName(), method.getName()));
                if (found.isEmpty()) continue;
                scopes += scope(method);
                helpers.addAll(found);
            }
        }
        for (Method helper : helpers) {
            Hooks.tryHook(helper, new Hooks.Hook() {
                @Override protected void after(Hooks.Call param) {
                    if (SCOPE.get()[0] == 0 || !Prefs.on(Prefs.EXACT_TIME) || !(param.args[0] instanceof Long)) return;
                    long millis = (Long) param.args[0];
                    if (millis >= EARLIEST && millis < System.currentTimeMillis() + 86_400_000L) param.setResult(format(millis));
                }
            });
        }
        int feed = installFeed(loader);
        RuntimeLog.log("exact time: scopes=" + scopes + " helpers=" + helpers.size() + " feed=" + feed);
    }

    /** Static (long) or (long, Context) -> String methods a screen calls: TikTok's date helpers. */
    private static Set<Method> dateHelpers(ClassLoader loader, List<String> calls) {
        Set<Method> found = new LinkedHashSet<>();
        for (String call : calls) {
            String[] parts = call.split("#", 2);
            if (parts.length != 2 || parts[1].startsWith("<")) continue;
            Class<?> type = Hooks.findClass(parts[0], loader);
            if (type == null || type.getName().startsWith("java.") || type.getName().startsWith("android.")) continue;
            for (Method method : Reflect.methods(type)) {
                Class<?>[] p = method.getParameterTypes();
                if (!method.getName().equals(parts[1]) || !Modifier.isStatic(method.getModifiers())
                        || method.getReturnType() != String.class || p.length == 0 || p[0] != long.class) continue;
                if (p.length == 1 || (p.length == 2 && p[1] == Context.class)) found.add(method);
            }
        }
        return found;
    }

    private static int scope(Method method) {
        return Hooks.tryHook(method, new Hooks.Hook() {
            @Override protected void before(Hooks.Call param) { SCOPE.get()[0]++; }
            @Override protected void after(Hooks.Call param) { SCOPE.get()[0]--; }
        }) ? 1 : 0;
    }

    /** Feed and story header: preserve the legacy prefix path, then try inline display state. */
    private static int installFeed(ClassLoader loader) {
        Class<?> vm = Hooks.findClass(FEED_VM, loader);
        Class<?> item = Hooks.findClass(ITEM, loader);
        if (vm == null || item == null) return 0;
        Set<Method> builders = new LinkedHashSet<>();
        Set<Method> prefixes = new LinkedHashSet<>();
        for (Method method : Reflect.methods(vm)) {
            Class<?>[] p = method.getParameterTypes();
            if (Modifier.isStatic(method.getModifiers()) && method.getReturnType() == String.class
                    && p.length == 1 && p[0] == String.class) prefixes.add(method);
            if (!Modifier.isStatic(method.getModifiers()) && method.getName().equals("paramSync2StateAccept")
                    && p.length == 2 && p[1] == item) builders.add(method);
        }
        if (builders.isEmpty()) return 0;
        boolean display = false;
        if (prefixes.size() == 1) {
            display = Hooks.tryHook(prefixes.iterator().next(), new Hooks.Hook() {
                @Override protected void after(Hooks.Call param) {
                    long millis = currentPost();
                    Object shown = param.getResult();
                    if (millis == 0 || !Prefs.on(Prefs.EXACT_TIME) || !(shown instanceof String) || ((String) shown).isEmpty()) return;
                    String text = (String) shown;
                    String date = (String) param.args[0];
                    int at = date == null || date.isEmpty() ? -1 : text.lastIndexOf(date);
                    boolean relative = isRelativeFeedDate(date, millis, System.currentTimeMillis());
                    param.setResult((at >= 0 ? text.substring(0, at) : "· ")
                            + FeedDateText.combine(date, formatFull(millis), relative));
                }
            });
        }
        if (!display) display = installInlineFeed(loader, builders);
        if (!display) {
            RuntimeLog.log("exact time feed unavailable: date display not recognised");
            return 0;
        }
        int hooks = 0;
        for (Method method : builders) {
            if (Hooks.tryHook(method, new Hooks.Hook() {
                @Override protected void before(Hooks.Call param) {
                    long millis = 0;
                    Object seconds = Reflect.call(Reflect.call(param.args[1], "getAweme"), "getCreateTime");
                    if (seconds instanceof Number) millis = FeedDateText.millis(((Number) seconds).longValue(), System.currentTimeMillis());
                    POST.get().push(millis);
                }
                @Override protected void after(Hooks.Call param) {
                    java.util.ArrayDeque<Long> stack = POST.get();
                    if (!stack.isEmpty()) stack.pop();
                    if (stack.isEmpty()) POST.remove();
                }
            })) hooks++;
        }
        return hooks == 0 ? 0 : hooks + 1;
    }

    private static long currentPost() {
        Long value = POST.get().peek();
        return value == null ? 0 : value;
    }

    /** Find the author-row state constructed by the builder, not an obfuscated class name.
     * Its display-only final String is a date or a play-count label; validate the date before editing.
     */
    private static boolean installInlineFeed(ClassLoader loader, Set<Method> builders) {
        Set<Constructor<?>> candidates = new LinkedHashSet<>();
        for (Method builder : builders) {
            for (String call : Discovery.invokedBy(builder.getDeclaringClass().getName(), builder.getName())) {
                if (!call.endsWith("#<init>")) continue;
                Class<?> state = Hooks.findClass(call.substring(0, call.length() - 7), loader);
                if (state == null || !builder.getReturnType().isAssignableFrom(state)) continue;
                for (Constructor<?> constructor : Reflect.constructors(state)) {
                    Class<?>[] p = constructor.getParameterTypes();
                    if (p.length == 5 && p[0] == String.class && p[1] == int.class && p[2] == int.class
                            && (p[3] == android.util.Pair.class || p[3].getName().equals("kotlin.Pair"))
                            && p[4] == String.class) candidates.add(constructor);
                }
            }
        }
        if (candidates.size() != 1) return false;
        boolean installed = Hooks.tryHook(candidates.iterator().next(), new Hooks.Hook() {
            @Override protected void before(Hooks.Call param) {
                long millis = currentPost();
                if (millis == 0 || !Prefs.on(Prefs.EXACT_TIME) || !(param.args[4] instanceof String)) return;
                String shown = (String) param.args[4];
                if (!shown.startsWith("· ")) return;
                String date = shown.substring(2).trim();
                long now = System.currentTimeMillis();
                boolean absolute = FeedDateText.matches(date, millis, Locale.getDefault(), java.util.TimeZone.getDefault());
                boolean relative = !absolute && isRelativeFeedDate(date, millis, now);
                if (absolute || relative) param.args[4] = "· " + FeedDateText.combine(date, formatFull(millis), relative);
            }
        });
        if (installed) RuntimeLog.log("exact time feed: inline date state recognised");
        return installed;
    }

    private static boolean isRelativeFeedDate(String date, long millis, long now) {
        if (date == null || date.isEmpty() || millis > now) return false;
        if (FeedDateText.compactRelative(date, millis, now)) return true;
        // Device-local relative phrases, with seconds/minutes/hour/day resolutions.
        for (long resolution : new long[]{1000L, 60_000L, 3_600_000L, 86_400_000L}) {
            for (int flags : new int[]{0, android.text.format.DateUtils.FORMAT_ABBREV_RELATIVE}) {
                CharSequence relative = android.text.format.DateUtils.getRelativeTimeSpanString(millis, now, resolution, flags);
                if (date.contentEquals(relative)) return true;
            }
        }
        // ICU handles localized short/narrow unit labels without English-only assumptions.
        if (now - millis < 604_800_000L) {
            long elapsed = now - millis;
            long[] units = {1000L, 60_000L, 3_600_000L, 86_400_000L};
            android.icu.text.RelativeDateTimeFormatter.RelativeUnit[] kinds = {
                    android.icu.text.RelativeDateTimeFormatter.RelativeUnit.SECONDS,
                    android.icu.text.RelativeDateTimeFormatter.RelativeUnit.MINUTES,
                    android.icu.text.RelativeDateTimeFormatter.RelativeUnit.HOURS,
                    android.icu.text.RelativeDateTimeFormatter.RelativeUnit.DAYS};
            for (android.icu.text.RelativeDateTimeFormatter.Style style : android.icu.text.RelativeDateTimeFormatter.Style.values()) {
                android.icu.text.RelativeDateTimeFormatter formatter = android.icu.text.RelativeDateTimeFormatter.getInstance(
                        android.icu.util.ULocale.forLocale(Locale.getDefault()), null, style,
                        android.icu.text.DisplayContext.CAPITALIZATION_NONE);
                for (int i = 0; i < units.length; i++) {
                    if (elapsed < units[i]) continue;
                    double count = elapsed / units[i];
                    if (date.equals(formatter.format(count, android.icu.text.RelativeDateTimeFormatter.Direction.LAST, kinds[i]))) return true;
                }
            }
        }
        return false;
    }

    private static final ThreadLocal<java.text.SimpleDateFormat[]> FORMATS = ThreadLocal.withInitial(() -> new java.text.SimpleDateFormat[4]);
    private static final ThreadLocal<Locale[]> FORMAT_LOCALE = ThreadLocal.withInitial(() -> new Locale[1]);

    /** "21 Oct, 14:05" this year, "21 Oct 2025, 14:05" before; seconds when chosen. In the phone's language and clock style. */
    static String format(long millis) { return format(millis, false); }

    private static String formatFull(long millis) { return format(millis, true); }

    private static String format(long millis, boolean fullYear) {
        Locale locale = Locale.getDefault();
        java.text.SimpleDateFormat[] cache = FORMATS.get();
        if (!locale.equals(FORMAT_LOCALE.get()[0])) {
            java.util.Arrays.fill(cache, null);
            FORMAT_LOCALE.get()[0] = locale;
        }
        java.util.Calendar then = java.util.Calendar.getInstance();
        then.setTimeInMillis(millis);
        boolean thisYear = !fullYear && then.get(java.util.Calendar.YEAR) == java.util.Calendar.getInstance().get(java.util.Calendar.YEAR);
        boolean seconds = Prefs.on(Prefs.EXACT_TIME_SECONDS);
        int slot = (thisYear ? 0 : 1) + (seconds ? 2 : 0);
        if (cache[slot] == null) {
            String skeleton = (thisYear ? "dMMM" : "dMMMy") + (seconds ? "jms" : "jm");
            cache[slot] = new java.text.SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton), locale);
        }
        cache[slot].setTimeZone(java.util.TimeZone.getDefault());
        return cache[slot].format(new java.util.Date(millis));
    }
}
