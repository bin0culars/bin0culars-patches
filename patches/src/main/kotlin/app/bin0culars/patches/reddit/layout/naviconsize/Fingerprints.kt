package app.bin0culars.patches.reddit.layout.naviconsize

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.fieldAccess
import app.morphe.patcher.literal
import app.morphe.patcher.string
import com.android.tools.smali.dexlib2.AccessFlags

internal const val ICON_STYLE_CLASS = "Lcom/reddit/ui/compose/icons/IconStyle;"
internal const val ICON_STYLE_FILLED = "Filled"
internal const val BOTTOM_NAV_BUTTON_TAG = "bottom_nav_button"

internal object NavButtonIconFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC, AccessFlags.FINAL),
    returnType = "V",
    filters = listOf(
        string(BOTTOM_NAV_BUTTON_TAG),
        fieldAccess(definingClass = ICON_STYLE_CLASS, name = ICON_STYLE_FILLED),
        literal(24f),
    ),
)
