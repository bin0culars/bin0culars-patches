package app.bin0culars.patches.reddit.layout.titlestyle

import app.morphe.patcher.Fingerprint

internal object TypographyToStringFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    strings = listOf("Typography(display=", ", headingBold32="),
)

internal class TypographyConstructorFingerprint(typographyClass: String) :
    Fingerprint(
        definingClass = typographyClass,
        name = "<init>",
    )

internal class TextStyleCopyFingerprint(styleClass: String) :
    Fingerprint(
        definingClass = styleClass,
        isStatic = true,
        returnType = styleClass,
        parameters = listOf(
            styleClass, "J", "J", "L", "L", "J", "L", "L", "I", "I", "J", "L", "L", "I", "I",
        ),
    )
