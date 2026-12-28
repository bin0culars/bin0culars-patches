package app.bin0culars.patches.reddit.layout.postcardstyle

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.StringComparisonType
import app.morphe.patcher.string
import com.android.tools.smali.dexlib2.AccessFlags

internal const val EXTENSION_CLASS = "Lapp/bin0culars/extension/reddit/PostCardStylePatch;"

object FeedPostSectionToStringFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    filters = listOf(
        string("FeedPostSection(linkId=", StringComparisonType.CONTAINS),
    ),
)

object FeedPostSectionUnitFingerprint : Fingerprint(
    returnType = "V",
    filters = listOf(
        string("_unit"),
    ),
    custom = { method, classDef ->
        classDef.type == FeedPostSectionToStringFingerprint.originalClassDef.type &&
            AccessFlags.PUBLIC.isSet(method.accessFlags) &&
            AccessFlags.FINAL.isSet(method.accessFlags) &&
            method.parameterTypes.size == 9 &&
            method.parameterTypes[7].toString().startsWith("L") &&
            method.parameterTypes[8].toString() == "I"
    },
)

object FbpHorizontalPagerFingerprint : Fingerprint(
    filters = listOf(
        string("fbp_horizontal_pager"),
    ),
    custom = { _, classDef ->
        classDef.type.startsWith("Lcom/reddit/fullbleedplayer/ui/composables/")
    },
)

object YoutubeVideoSectionFingerprint : Fingerprint(
    returnType = "V",
    filters = listOf(
        string("post_youtube_video"),
        string("post_youtube_play_icon"),
    ),
)
