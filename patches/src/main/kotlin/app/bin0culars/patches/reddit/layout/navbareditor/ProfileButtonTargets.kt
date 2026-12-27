package app.bin0culars.patches.reddit.layout.navbareditor

import app.morphe.patcher.Match
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.util.proxy.mutableTypes.MutableClass
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.Reference

internal data class ButtonTargets(
    val accountSlotClass: MutableClass,
    val accountSlotMethod: MutableMethod,
    val buttonMethod: MethodReference,
    val buttonParameters: List<CharSequence>,
    val plainStyleField: Reference,
    val insertIndex: Int,
    val modifierRegister: Int,
    val composerRegister: Int,
    val loggedOutRegister: Int,
)

private fun findPlainStyleField(accountSlotMatch: Match, buttonSizeIndex: Int): Reference? =
    accountSlotMatch.originalMethod.implementation
        ?.instructions
        ?.toList()
        ?.getOrNull(buttonSizeIndex - 1)
        ?.takeIf { it.opcode == Opcode.SGET_OBJECT }
        ?.let { it as? ReferenceInstruction }
        ?.reference

private val MOVE_OBJECT_OPCODES = setOf(
    Opcode.MOVE_OBJECT,
    Opcode.MOVE_OBJECT_FROM16,
    Opcode.MOVE_OBJECT_16,
)

private fun registerAt(
    method: MutableMethod,
    insertIndex: Int,
    callIndex: Int,
    argumentRegister: Int,
): Int {
    val instructions = method.instructions
    var register = argumentRegister
    for (i in callIndex - 1 downTo insertIndex) {
        val instruction = instructions[i]
        if (instruction.opcode in MOVE_OBJECT_OPCODES &&
            instruction is TwoRegisterInstruction &&
            instruction.registerA == register
        ) {
            register = instruction.registerB
        }
    }
    return register
}

internal fun resolveButtonTargets(accountSlotMatch: Match): ButtonTargets? {
    val loggedOutMatch = accountSlotMatch.instructionMatches[1]
    val buttonMatch = accountSlotMatch.instructionMatches[3]
    val buttonMethod = buttonMatch.methodReference
    val buttonParameters = buttonMethod.parameterTypes

    // Hard-coded Compose flags below only fit this exact DS button signature.
    val signatureMatches = buttonParameters.size == 17 &&
        buttonParameters[10].toString() == "Lcom/reddit/ui/compose/ds/ButtonSize;" &&
        buttonParameters.takeLast(3).all { type -> type.toString() == "I" }

    val plainStyleField = if (signatureMatches) {
        findPlainStyleField(accountSlotMatch, accountSlotMatch.instructionMatches[2].index)
    } else {
        null
    } ?: return null

    val insertIndex = loggedOutMatch.index + 2
    val buttonStartRegister = accountSlotMatch.method
        .getInstruction<RegisterRangeInstruction>(buttonMatch.index)
        .startRegister

    return ButtonTargets(
        accountSlotClass = accountSlotMatch.classDef,
        accountSlotMethod = accountSlotMatch.method,
        buttonMethod = buttonMethod,
        buttonParameters = buttonParameters,
        plainStyleField = plainStyleField,
        insertIndex = insertIndex,
        modifierRegister = registerAt(
            accountSlotMatch.method,
            insertIndex,
            buttonMatch.index,
            buttonStartRegister + 1,
        ),
        composerRegister = registerAt(
            accountSlotMatch.method,
            insertIndex,
            buttonMatch.index,
            buttonStartRegister + 13,
        ),
        loggedOutRegister = accountSlotMatch.method
            .getInstruction<OneRegisterInstruction>(loggedOutMatch.index + 1)
            .registerA,
    )
}
