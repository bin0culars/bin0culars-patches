package app.bin0culars.extension.reddit;

import android.content.res.Resources;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import app.bin0culars.extension.reddit.settings.BinocularsMods;

@SuppressWarnings("unused")
public final class LoadingStylePatch {

    private static final String KEY_LOADING_STYLE = "loading_style";
    private static final String CHOICE_EXPRESSIVE = "expressive";
    private static final String PAGE_LOADER = "page_loader_animation";
    private static final String INLINE_LOADER = "inline_loader_animation";

    private LoadingStylePatch() {
    }

    public static InputStream openRawResource(Resources resources, int id) {
        if (CHOICE_EXPRESSIVE.equals(BinocularsMods.getChoice(KEY_LOADING_STYLE))) {
            try {
                String name = resources.getResourceEntryName(id);
                if (PAGE_LOADER.equals(name)) {
                    String json = LoadingAnimations.pageJson(ThemePatch.getLoadingColor());
                    return new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8));
                }
                if (INLINE_LOADER.equals(name)) {
                    String json = LoadingAnimations.inlineJson();
                    return new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8));
                }
            } catch (Exception ignored) {
                // Fall back to the bundled resource if lookup or JSON generation fails.
            }
        }
        return resources.openRawResource(id);
    }
}
