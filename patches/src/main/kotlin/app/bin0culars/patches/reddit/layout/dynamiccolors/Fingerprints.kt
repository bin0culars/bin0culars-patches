package app.bin0culars.patches.reddit.layout.dynamiccolors

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.literal
import app.morphe.patcher.string

internal const val EXTENSION_CLASS = "Lapp/bin0culars/extension/reddit/DynamicColorsPatch;"

object ColorPaletteFingerprint : Fingerprint(
    name = "<clinit>",
    returnType = "V",
    filters = listOf(
        literal(0xFFF7F8FDL),
        literal(0xFF1870F4L),
        literal(0xFFFF4500L),
    ),
)

object BrandColorsToStringFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    filters = listOf(
        string("Brand(background="),
    ),
)

object PrimaryColorsToStringFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    filters = listOf(
        string("Primary(background="),
    ),
)
