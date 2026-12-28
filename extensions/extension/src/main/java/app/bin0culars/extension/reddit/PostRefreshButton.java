package app.bin0culars.extension.reddit;

import android.util.Log;
import java.util.concurrent.atomic.AtomicBoolean;
import kotlin.Unit;
import kotlin.jvm.functions.Function0;
import kotlin.jvm.functions.Function1;
import kotlin.jvm.functions.Function2;

@SuppressWarnings("unused")
public final class PostRefreshButton {

    private static final String TAG = "bin0culars";
    private static final AtomicBoolean loggedError = new AtomicBoolean(false);

    private PostRefreshButton() {}

    public static void draw(Object composer, long color, Function1<Object, Object> onEvent) {
        try {
            if (composer == null || onEvent == null || !PostSidePanelPatch.isPostSheetOpen()) {
                return;
            }
            Function0<Object> onClick = new Function0<Object>() {
                @Override
                public Object invoke() {
                    try {
                        Object event = refreshEvent();
                        if (event != null) {
                            onEvent.invoke(event);
                        }
                    } catch (Throwable ex) {
                        logOnce("onRefreshClicked failure", ex);
                    }
                    return Unit.INSTANCE;
                }
            };
            Function2<Object, Object, Object> iconFn = new Function2<Object, Object, Object>() {
                @Override
                public Object invoke(Object composer2, Object changed) {
                    try {
                        Object icon = QuickButtonsPatch.getIconFromEnum("Refresh", composer2, null);
                        if (icon != null) {
                            drawIcon(icon, QuickButtonsPatch.getRedditString("action_refresh"), color, composer2);
                        }
                    } catch (Throwable ex) {
                        logOnce("drawIcon failure", ex);
                    }
                    return Unit.INSTANCE;
                }
            };
            drawButton(onClick, iconFn, composer);
        } catch (Throwable ex) {
            logOnce("draw failure", ex);
        }
    }

    private static void logOnce(String message, Throwable ex) {
        if (loggedError.compareAndSet(false, true)) {
            Log.e(TAG, message, ex);
        }
    }

    private static void drawIcon(Object icon, String description, long color, Object composer) {}

    private static void drawButton(Object onClick, Object icon, Object composer) {}

    private static Object refreshEvent() {
        return null;
    }
}
