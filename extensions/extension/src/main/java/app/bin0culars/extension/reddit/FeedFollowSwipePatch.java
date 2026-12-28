package app.bin0culars.extension.reddit;

import android.os.Bundle;
import app.bin0culars.extension.reddit.settings.BinocularsMods;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;

public final class FeedFollowSwipePatch {

    private static final String SETTING_KEY = "feed_follows_swipe";
    private static final String ARG_SELECTED_LINK_ID = "selectedLinkId";

    private static final Map<Object, PagerEntry> ENTRIES = new WeakHashMap<>();

    private static OpenedPost lastOpened;
    private static boolean updating;

    private FeedFollowSwipePatch() {
    }

    private static void rememberPost(Object provider, String id) {
    }

    private static void applyRememberedPost(Object provider) {
    }

    private static boolean isPromoted(Object page) {
        return false;
    }

    public static synchronized void onPostRemembered(Object provider, String id) {
        try {
            if (updating) {
                return;
            }
            String normalized = normalizePostId(id);
            if (provider == null || normalized == null) {
                return;
            }
            lastOpened = new OpenedPost(provider, normalized);
        } catch (Throwable ignored) {
        }
    }

    public static synchronized void onPagerCreated(Object screen, Bundle args) {
        try {
            OpenedPost opened = lastOpened;
            lastOpened = null;
            if (screen == null || args == null || opened == null) {
                return;
            }
            Object provider = opened.providerRef.get();
            if (provider == null) {
                return;
            }
            String selectedId = normalizePostId(args.getString(ARG_SELECTED_LINK_ID));
            if (selectedId == null || !selectedId.equals(opened.postId)) {
                return;
            }
            ENTRIES.put(screen, new PagerEntry(provider, selectedId));
        } catch (Throwable ignored) {
        }
    }

    public static synchronized void onPageSelected(Object screen, Object page, String id) {
        try {
            if (screen == null || !BinocularsMods.isEnabled(SETTING_KEY)) {
                return;
            }
            PagerEntry entry = ENTRIES.get(screen);
            if (entry == null) {
                return;
            }
            if (isPromoted(page)) {
                return;
            }
            Object provider = entry.providerRef.get();
            if (provider == null) {
                ENTRIES.remove(screen);
                return;
            }
            String normalized = normalizePostId(id);
            if (normalized == null) {
                return;
            }
            if (!entry.swiped && normalized.equals(entry.startId)) {
                return;
            }
            entry.swiped = true;
            updating = true;
            try {
                rememberPost(provider, id);
                if (PostSidePanelPatch.isOpenOverFeed(screen)) {
                    applyRememberedPost(provider);
                }
            } finally {
                updating = false;
            }
        } catch (Throwable ignored) {
        }
    }

    private static String normalizePostId(String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        String normalized = id.startsWith("t3_") ? id.substring(3) : id;
        return normalized.isEmpty() ? null : normalized;
    }

    private static final class OpenedPost {
        final WeakReference<Object> providerRef;
        final String postId;

        OpenedPost(Object provider, String postId) {
            this.providerRef = new WeakReference<>(provider);
            this.postId = postId;
        }
    }

    private static final class PagerEntry {
        final WeakReference<Object> providerRef;
        final String startId;
        boolean swiped;

        PagerEntry(Object provider, String startId) {
            this.providerRef = new WeakReference<>(provider);
            this.startId = startId;
        }
    }
}
