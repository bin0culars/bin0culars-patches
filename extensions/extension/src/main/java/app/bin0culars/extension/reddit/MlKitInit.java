package app.bin0culars.extension.reddit;

import android.content.Context;
import com.google.mlkit.common.internal.CommonComponentRegistrar;
import com.google.mlkit.common.sdkinternal.MlKitContext;
import com.google.mlkit.vision.common.internal.VisionCommonRegistrar;
import com.google.mlkit.vision.text.internal.TextRegistrar;
import java.util.Arrays;

public final class MlKitInit {

    private MlKitInit() {}

    public static void ensure(Context context) {
        // MlKitContext only honours the first registrar list in a process.
        MlKitContext.initializeIfNeeded(
                context.getApplicationContext(),
                Arrays.asList(
                        new CommonComponentRegistrar(),
                        new VisionCommonRegistrar(),
                        new TextRegistrar()));
    }
}
