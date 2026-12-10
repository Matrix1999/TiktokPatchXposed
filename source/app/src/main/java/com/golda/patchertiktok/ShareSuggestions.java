package com.golda.patchertiktok;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Customize only the suggested recipient display; never change contact or conversation data. */
final class ShareSuggestions {
    private static final String CELL = "com.ss.android.ugc.aweme.internalshare.impl.refactor.cell.SharePanelHeadPowerCell";
    private static final String VM = "com.ss.android.ugc.aweme.internalshare.impl.refactor.vm.ShareContactListViewModel";
    private static final String CONTACT = "com.ss.android.ugc.aweme.im.contacts.api.model.IMContact";
    private static final String USER = "com.ss.android.ugc.aweme.im.contacts.api.model.IMUser";
    private static final String BINDING = "tpx.share.suggestion.binding";
    private static final String OUR_LISTENER = "tpx.share.suggestion.listener";
    private static final String HIDDEN = "tpx.share.suggestion.hidden";
    private static Class<?> contactType, userType;
    private static volatile boolean available;

    private ShareSuggestions() { }

    static int hiddenCount() { return ShareSuggestionPolicy.read(Prefs.text(Prefs.HIDDEN_SHARE_CONTACTS)).size(); }
    static void restore() { Prefs.setText(Prefs.HIDDEN_SHARE_CONTACTS, ""); }

    static void install(ClassLoader loader) {
        Class<?> cell = Hooks.findClass(CELL, loader), vm = Hooks.findClass(VM, loader);
        contactType = Hooks.findClass(CONTACT, loader); userType = Hooks.findClass(USER, loader);
        if (cell == null || vm == null || contactType == null || userType == null) {
            RuntimeLog.log("share suggestions unavailable: display classes missing"); return;
        }
        List<Method> lists = new ArrayList<>();
        for (Method m : Reflect.methods(vm)) {
            Class<?>[] p = m.getParameterTypes();
            if (!Modifier.isStatic(m.getModifiers()) && !Modifier.isAbstract(m.getModifiers())
                    && p.length == 2 && p[0] == List.class && p[1] == Set.class && m.getReturnType() == List.class) lists.add(m);
        }
        List<Method> binds = new ArrayList<>();
        for (Method m : Reflect.methods(cell)) {
            if (!Modifier.isStatic(m.getModifiers()) && !m.isBridge() && !Modifier.isAbstract(m.getModifiers())
                    && m.getName().equals("onBindItemView") && m.getParameterCount() == 1 && m.getReturnType() == void.class) binds.add(m);
        }
        if (lists.size() != 1 || binds.size() != 1 || Reflect.field(cell, "itemView") == null) {
            RuntimeLog.log("share suggestions unavailable: display bindings ambiguous"); return;
        }
        // The list is a result for this share sheet, not the original contacts or selected set.
        boolean list = Hooks.tryHook(lists.get(0), new Hooks.Hook() {
            @Override protected void after(Hooks.Call call) {
                if (!available || !Prefs.on(Prefs.SHARE_SUGGESTIONS) || call.hasThrowable() || !(call.getResult() instanceof List)) return;
                Set<String> hidden = ShareSuggestionPolicy.read(Prefs.text(Prefs.HIDDEN_SHARE_CONTACTS));
                List<?> original = (List<?>) call.getResult();
                List<?> filtered = ShareSuggestionPolicy.filter(original, hidden, ShareSuggestions::rowKey);
                if (filtered != original) call.setResult(filtered);
            }
        });
        boolean bind = Hooks.tryHook(binds.get(0), new Hooks.Hook() {
            @Override protected void after(Hooks.Call call) {
                if (!available || call.hasThrowable()) return;
                Object view = Reflect.get(call.thisObject, "itemView");
                if (view instanceof View) bind((View) view, rowKey(call.args[0]));
            }
        });
        available = list && bind;
        RuntimeLog.log("share suggestions: display list=" + list + " gesture=" + bind);
    }

    /** The actual recipient row has one typed contact; special buttons and groups stay untouched. */
    private static String rowKey(Object row) {
        if (row == null) return "";
        Object contact = null;
        int fields = 0;
        for (Field field : Reflect.fields(row.getClass())) {
            if (Modifier.isStatic(field.getModifiers()) || !contactType.isAssignableFrom(field.getType())) continue;
            fields++;
            try { field.setAccessible(true); contact = field.get(row); }
            catch (Throwable ignored) { return ""; }
        }
        if (fields != 1 || !userType.isInstance(contact)) return "";
        Object uid = Reflect.call(contact, "getUid");
        return uid instanceof String ? ShareSuggestionPolicy.key((String) uid) : "";
    }

    private static void bind(View root, String key) {
        Hooks.setExtra(root, BINDING, key);
        boolean on = Prefs.on(Prefs.SHARE_SUGGESTIONS);
        boolean hidden = on && !key.isEmpty() && ShareSuggestionPolicy.read(Prefs.text(Prefs.HIDDEN_SHARE_CONTACTS)).contains(key);
        if (hidden) hide(root);
        else if (Boolean.TRUE.equals(Hooks.getExtra(root, HIDDEN))) {
            root.setVisibility(View.VISIBLE);
            Hooks.setExtra(root, HIDDEN, null);
        }
        if (on && !key.isEmpty()) attach(root, root);
    }

    private static void attach(View view, View root) {
        // Never replace TikTok's own long-press actions. Ordinary taps are untouched.
        if ((view == root || view.isClickable() || view instanceof TextView)
                && !view.isLongClickable() && !Boolean.TRUE.equals(Hooks.getExtra(view, OUR_LISTENER))) {
            view.setOnLongClickListener(v -> {
                if (!Prefs.on(Prefs.SHARE_SUGGESTIONS) || !root.isShown()) return false;
                Object bound = Hooks.getExtra(root, BINDING);
                if (!(bound instanceof String) || ((String) bound).isEmpty()) return false;
                Activity activity = Views.activity(v.getContext());
                if (activity == null || activity.isFinishing()) return false;
                String key = (String) bound;
                new AlertDialog.Builder(activity).setTitle(I18n.get(I18n.S.SHARE_REMOVE))
                        .setMessage(I18n.get(I18n.S.SHARE_REMOVE_DESC))
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(I18n.get(I18n.S.SHARE_REMOVE), (dialog, which) -> {
                            if (!Prefs.on(Prefs.SHARE_SUGGESTIONS)) return;
                            Prefs.setText(Prefs.HIDDEN_SHARE_CONTACTS, ShareSuggestionPolicy.add(Prefs.text(Prefs.HIDDEN_SHARE_CONTACTS), key));
                            if (key.equals(Hooks.getExtra(root, BINDING))) hide(root);
                            Toast.makeText(activity, I18n.get(I18n.S.SHARE_REOPEN), Toast.LENGTH_SHORT).show();
                        }).show();
                return true;
            });
            Hooks.setExtra(view, OUR_LISTENER, Boolean.TRUE);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) attach(group.getChildAt(i), root);
        }
    }

    private static void hide(View root) {
        if (root.getVisibility() == View.VISIBLE) {
            Hooks.setExtra(root, HIDDEN, Boolean.TRUE);
            root.setVisibility(View.GONE);
        }
    }
}
