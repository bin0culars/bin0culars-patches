package app.bin0culars.patches.reddit.layout.avatarshape

import app.morphe.patcher.Fingerprint
import com.android.tools.smali.dexlib2.AccessFlags

internal object AvatarOutlineFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC, AccessFlags.FINAL),
    parameters = listOf(
        "Lcom/reddit/ui/compose/ds/AvatarShape;",
        "Lcom/reddit/ui/compose/ds/AvatarSize;",
        "F",
    ),
)

internal class RoundedCornerShapePercentFingerprint(shapeType: String) :
    Fingerprint(
        accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC, AccessFlags.FINAL),
        returnType = shapeType,
        parameters = listOf("I"),
    )
