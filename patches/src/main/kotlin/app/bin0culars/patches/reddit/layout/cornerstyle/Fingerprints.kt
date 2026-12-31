package app.bin0culars.patches.reddit.layout.cornerstyle

import app.morphe.patcher.Fingerprint
import com.android.tools.smali.dexlib2.AccessFlags

internal object RoundedCornerShapeToStringFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    strings = listOf("RoundedCornerShape(topStart = "),
)

internal class RoundedCornerShapeSingleFingerprint(shapeType: String) :
    Fingerprint(
        accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC, AccessFlags.FINAL),
        returnType = shapeType,
        parameters = listOf("F"),
    )

internal class RoundedCornerShapeFourFingerprint(shapeType: String) :
    Fingerprint(
        accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC, AccessFlags.FINAL),
        returnType = shapeType,
        parameters = listOf("F", "F", "F", "F"),
    )
