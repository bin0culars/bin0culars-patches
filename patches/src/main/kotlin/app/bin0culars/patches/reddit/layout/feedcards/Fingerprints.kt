package app.bin0culars.patches.reddit.layout.feedcards

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.InstructionLocation.MatchAfterImmediately
import app.morphe.patcher.InstructionLocation.MatchBeforeAnywhere
import app.morphe.patcher.anyInstruction
import app.morphe.patcher.methodCall
import app.morphe.patcher.opcode
import app.morphe.patcher.string
import com.android.tools.smali.dexlib2.Opcode

internal const val EXTENSION_CLASS = "Lapp/bin0culars/extension/reddit/FeedCardsPatch;"

internal fun unitModifierType(): String =
    FeedPostUnitFingerprint.instructionMatches[1].methodReference.parameterTypes[0].toString()

// Match backwards from "_unit" so earlier interface or background calls in the composable are skipped.
object FeedPostUnitFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf(
        "L",
        "L",
        "L",
        "Lkotlin/jvm/functions/Function0;",
        "L",
        "L",
        "L",
        "L",
        "I",
    ),
    filters = listOf(
        string("_unit"),
        anyInstruction(
            methodCall(
                opcode = Opcode.INVOKE_STATIC,
                parameters = listOf("L", "J", "L"),
                returnType = "L",
            ),
            methodCall(
                opcode = Opcode.INVOKE_STATIC_RANGE,
                parameters = listOf("L", "J", "L"),
                returnType = "L",
            ),
            location = MatchBeforeAnywhere(),
        ),
        anyInstruction(
            methodCall(
                opcode = Opcode.INVOKE_INTERFACE,
                parameters = listOf("L", "L"),
                returnType = "L",
            ),
            methodCall(
                opcode = Opcode.INVOKE_INTERFACE_RANGE,
                parameters = listOf("L", "L"),
                returnType = "L",
            ),
            location = MatchBeforeAnywhere(),
        ),
    ),
)

object FeedDividerFingerprint : Fingerprint(
    isStatic = true,
    returnType = "V",
    parameters = listOf(
        "L",
        "Lcom/reddit/feeds/ui/composables/PostDividerStyle;",
        "L",
        "I",
        "I",
    ),
)

object FeedItemLambdaFingerprint : Fingerprint(
    name = "invoke",
    returnType = "Ljava/lang/Object;",
    parameters = listOf(
        "Ljava/lang/Object;",
        "Ljava/lang/Object;",
        "Ljava/lang/Object;",
        "Ljava/lang/Object;",
    ),
    filters = listOf(
        anyInstruction(
            methodCall(
                opcode = Opcode.INVOKE_STATIC,
                parameters = listOf("F", "F", "F", "F", "I"),
                returnType = "L",
            ),
            methodCall(
                opcode = Opcode.INVOKE_STATIC_RANGE,
                parameters = listOf("F", "F", "F", "F", "I"),
                returnType = "L",
            ),
        ),
        opcode(Opcode.MOVE_RESULT_OBJECT, MatchAfterImmediately()),
        methodCall(
            opcode = Opcode.INVOKE_STATIC,
            parameters = listOf("L", "L"),
            returnType = "L",
            location = MatchAfterImmediately(),
        ),
        anyInstruction(
            methodCall(
                opcode = Opcode.INVOKE_INTERFACE,
                parameters = listOf("L", "L", "I"),
                returnType = "V",
            ),
            methodCall(
                opcode = Opcode.INVOKE_INTERFACE_RANGE,
                parameters = listOf("L", "L", "I"),
                returnType = "V",
            ),
        ),
    ),
)

object PaddingHelperFingerprint : Fingerprint(
    isStatic = true,
    returnType = "L",
    parameters = listOf("L", "F", "F"),
    filters = listOf(
        methodCall(
            name = "<init>",
            parameters = listOf("F", "F", "F", "F", "Lkotlin/jvm/functions/Function1;"),
        ),
    ),
    custom = { method, _ ->
        val modifierType = unitModifierType()
        method.parameterTypes.firstOrNull()?.toString() == modifierType &&
            method.returnType == modifierType
    },
)
