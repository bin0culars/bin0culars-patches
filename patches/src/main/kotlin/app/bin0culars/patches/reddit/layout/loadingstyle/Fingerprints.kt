package app.bin0culars.patches.reddit.layout.loadingstyle

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.methodCall
import com.android.tools.smali.dexlib2.AccessFlags

internal object LottieRawResourceFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC),
    parameters = listOf("Landroid/content/Context;", "I", "Ljava/lang/String;"),
    filters = listOf(
        methodCall(
            smali = "Landroid/content/res/Resources;->openRawResource(I)Ljava/io/InputStream;",
        ),
    ),
)
