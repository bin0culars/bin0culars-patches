package app.bin0culars.extension.reddit;

import app.bin0culars.extension.reddit.settings.BinocularsMods;
import java.util.ArrayList;
import java.util.List;

public final class HideAdsPatch {

    private static final boolean HIDE = readHide();

    private static boolean readHide() {
        try {
            return BinocularsMods.isEnabled("hide_ads");
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isAdElement(Object element, int scratch) {
        // Modified during patching.
        return false;
    }

    private static boolean isPromotedLink(Object item, int scratch) {
        // Modified during patching.
        return false;
    }

    public static List<?> filterElements(List<?> list) {
        return filter(list, false);
    }

    public static List<?> filterLinks(List<?> list) {
        return filter(list, true);
    }

    public static boolean skipCommentAds(boolean original) {
        return HIDE || original;
    }

    private static List<?> filter(List<?> list, boolean links) {
        if (!HIDE || list == null) {
            return list;
        }
        try {
            int size = list.size();
            ArrayList<Object> kept = null;
            for (int i = 0; i < size; i++) {
                Object item = list.get(i);
                boolean drop = links ? isPromotedLink(item, 0) : isAdElement(item, 0);
                if (drop) {
                    if (kept == null) {
                        kept = new ArrayList<>(size - 1);
                        for (int j = 0; j < i; j++) {
                            kept.add(list.get(j));
                        }
                    }
                } else if (kept != null) {
                    kept.add(item);
                }
            }
            return kept != null ? kept : list;
        } catch (Throwable ignored) {
            return list;
        }
    }
}
