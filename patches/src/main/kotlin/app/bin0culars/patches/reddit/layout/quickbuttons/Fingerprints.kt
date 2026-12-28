package app.bin0culars.patches.reddit.layout.quickbuttons

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.methodCall
import app.morphe.patcher.resource.ResourceType
import app.morphe.patcher.resourceLiteral
import app.morphe.patcher.string
import com.android.tools.smali.dexlib2.AccessFlags

internal const val EXTENSION_CLASS = "Lapp/bin0culars/extension/reddit/QuickButtonsPatch;"

object ActionBarActionToStringFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    parameters = emptyList(),
    filters = listOf(string("ActionBarAction(contentDescription=")),
)

object ActionBarSlotsFingerprint : Fingerprint(
    name = "<clinit>",
    returnType = "V",
    filters = listOf(string("actionBar_repost_button")),
)

object ActionItemClickedToStringFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    parameters = emptyList(),
    filters = listOf(string("OnActionItemClicked(actionItem=")),
)

object CopyLinkSheetItemFingerprint : Fingerprint(
    definingClass = "Lcom/reddit/sharing/actions/handler/a;",
    filters = listOf(resourceLiteral(ResourceType.STRING, "label_copy_link_v2")),
)

object FeedRepostClickFingerprint : Fingerprint(
    name = "invoke",
    parameters = emptyList(),
    filters = listOf(
        methodCall(
            definingClass = "Lcom/reddit/feeds/impl/ui/events/OnClickRepost;",
            name = "<init>",
        ),
    ),
)

object ShowActionSheetFingerprint : Fingerprint(
    definingClass = "Lcom/reddit/feeds/impl/ui/actions/OnOverflowMenuOpenedEventHandler\$showActionSheet\$2;",
    name = "invokeSuspend",
    returnType = "Ljava/lang/Object;",
    parameters = listOf("Ljava/lang/Object;"),
)

object CloseBottomSheetFingerprint : Fingerprint(
    definingClass = "Lcom/reddit/screen/ComposeBottomSheetScreen;",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "V",
    parameters = emptyList(),
)

object BottomSheetContentFingerprint : Fingerprint(
    definingClass = "Lcom/reddit/screen/ComposeBottomSheetScreen;",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "V",
    parameters = listOf("L", "I"),
)

object ActionSheetViewModelFingerprint : Fingerprint(
    definingClass = "Lcom/reddit/sharing/actions/ActionSheet;",
    returnType = "Lcom/reddit/sharing/actions/ActionsViewModel;",
    parameters = emptyList(),
)

object CompositionViewModelStateFingerprint : Fingerprint(
    definingClass = "Lcom/reddit/screen/presentation/CompositionViewModel;",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "L",
    parameters = emptyList(),
)
