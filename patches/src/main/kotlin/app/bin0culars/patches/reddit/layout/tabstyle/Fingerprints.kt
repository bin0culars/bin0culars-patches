package app.bin0culars.patches.reddit.layout.tabstyle

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.literal
import app.morphe.patcher.methodCall
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode

internal object TabIndicatorFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC, AccessFlags.FINAL),
    returnType = "V",
    parameters = listOf("I", "L", "L", "Z"),
    filters = listOf(
        literal(0x3f800000),
        methodCall(opcode = Opcode.INVOKE_STATIC, parameters = listOf("L", "F")),
        literal(0x40000000),
        methodCall(opcode = Opcode.INVOKE_STATIC, parameters = listOf("L", "F")),
        methodCall(opcode = Opcode.INVOKE_STATIC, parameters = listOf("F"), returnType = "L"),
        methodCall(opcode = Opcode.INVOKE_STATIC, parameters = listOf("L", "J", "L"), returnType = "L"),
    ),
    custom = { _, classDef ->
        classDef.type.startsWith("Lcom/reddit/ui/compose/ds/")
    },
)

internal object TabItemToStringFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    strings = listOf(", indicatorLeft=", ", indicatorWidth="),
)

internal object TabItemFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC, AccessFlags.FINAL),
    returnType = "V",
    parameters = listOf(
        "L",
        "Lkotlin/jvm/functions/Function0;",
        "L",
        "Z",
        "Z",
        "Lcom/reddit/ui/compose/ds/TabSize;",
        "Lkotlin/jvm/functions/Function2;",
        "Lkotlin/jvm/functions/Function2;",
        "L",
        "Ljava/lang/String;",
        "L",
        "L",
        "I",
        "I",
    ),
)
