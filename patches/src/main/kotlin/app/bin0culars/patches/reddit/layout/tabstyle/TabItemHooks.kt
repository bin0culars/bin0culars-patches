package app.bin0culars.patches.reddit.layout.tabstyle

import app.bin0culars.patches.reddit.layout.glassnav.orThrow
import app.bin0culars.patches.reddit.layout.postcardstyle.staticCallRef
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.registersUsed
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

internal fun hookTabLabelAndBox() {
    val method = TabItemFingerprint.match().method
    val insns = method.instructions
    val ctorIndex = findTabCtorIndex(insns)
    val colourIndex = findLabelColourIndex(insns)

    // Inject from higher index to lower so earlier indices stay valid.
    hookTabBox(method, ctorIndex)
    hookTabLabel(method, colourIndex)
}

private fun findTabCtorIndex(insns: List<Instruction>): Int {
    val matches = insns.indices.filter { i ->
        val ref = (insns[i] as? ReferenceInstruction)?.reference as? MethodReference
        ref != null &&
            ref.name == "<init>" &&
            ref.parameterTypes.firstOrNull()?.toString() == "Lcom/reddit/ui/compose/ds/TabSize;"
    }
    return matches.singleOrNull()
        .orThrow("Expected unique TabSize <init> in TabItem, found ${matches.size}")
}

private fun findLabelColourIndex(insns: List<Instruction>): Int {
    val matches = insns.indices.filter { i ->
        val ref = insns[i].staticCallRef()
        ref != null &&
            ref.parameterTypes.size == 2 &&
            ref.parameterTypes[0].toString() == "J" &&
            ref.parameterTypes[1].toString().startsWith("L") &&
            ref.returnType.startsWith("L")
    }
    return matches.singleOrNull()
        .orThrow("Expected unique static (J, L)L call in TabItem, found ${matches.size}")
}

private fun hookTabBox(method: MutableMethod, ctorIndex: Int) {
    val insn = method.instructions[ctorIndex]
    val ctorRef = (insn as ReferenceInstruction).reference as MethodReference
    val ctorStart = (insn as? RegisterRangeInstruction)?.startRegister
        .orThrow("Expected range invoke for TabSize <init>")
    val modReg = ctorStart + 2
    val selectedArgReg = ctorStart + 3
    val modifierType = ctorRef.parameterTypes[1]

    method.addInstructions(
        ctorIndex,
        """
            invoke-static/range { v$modReg .. v$selectedArgReg }, $EXTENSION_CLASS->tabModifier(Ljava/lang/Object;Z)Ljava/lang/Object;
            move-result-object v$modReg
            check-cast v$modReg, $modifierType
        """.trimIndent(),
    )
}

private fun hookTabLabel(method: MutableMethod, colourIndex: Int) {
    val insns = method.instructions
    val sgetIdx = colourIndex - 1
    val sgetInsn = insns.getOrNull(sgetIdx)
    val sgetRef = (sgetInsn as? ReferenceInstruction)?.reference as? FieldReference
    val colorRegs = insns[colourIndex].registersUsed
    val colorLow = colorRegs[0]
    val colorHigh = colorRegs[1]
    val scratchReg = colorRegs[2]
    val validSget = sgetInsn?.opcode == Opcode.SGET_OBJECT &&
        sgetRef != null &&
        (sgetInsn as? OneRegisterInstruction)?.registerA == scratchReg
    val checkedSgetRef = (if (validSget) sgetRef else null)
        .orThrow("Expected sget-object loading v$scratchReg before TabItem color call")

    val selectedReg = insns.take(colourIndex)
        .lastOrNull { it.opcode == Opcode.IF_EQZ }
        ?.let { (it as OneRegisterInstruction).registerA }
        .orThrow("Expected IF_EQZ for selected flag before TabItem color call")

    // replaceInstruction keeps any branch label targeting the sget-object on our hook.
    method.replaceInstruction(sgetIdx, "move/from16 v$scratchReg, v$selectedReg")
    method.addInstructions(
        sgetIdx + 1,
        """
            invoke-static { v$colorLow, v$colorHigh, v$scratchReg }, $EXTENSION_CLASS->labelColor(JZ)J
            move-result-wide v$colorLow
            sget-object v$scratchReg, $checkedSgetRef
        """.trimIndent(),
    )
}
