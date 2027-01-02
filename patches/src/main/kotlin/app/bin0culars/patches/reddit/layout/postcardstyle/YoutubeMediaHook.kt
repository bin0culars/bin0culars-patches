package app.bin0culars.patches.reddit.layout.postcardstyle

import app.bin0culars.patches.reddit.layout.glassnav.fillBridge
import app.bin0culars.patches.reddit.layout.glassnav.orThrow
import app.bin0culars.patches.reddit.layout.glassnav.toSmali
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.registersUsed
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val FLOAT_16_BITS = 0x41800000
private const val FLOAT_32_BITS = 0x42000000

internal fun hookYoutubeMedia() {
    val match = YoutubeVideoSectionFingerprint.match()
    val method = match.method
    val insts = method.instructions
    val playIconIdx = match.instructionMatches[1].index
    val roundRef = (playIconIdx - 1 downTo maxOf(0, playIconIdx - 5)).firstNotNullOfOrNull { i ->
        insts[i].staticCallRef()?.takeIf {
            it.parameterTypes.size == 1 &&
                it.parameterTypes[0].toString() == it.returnType &&
                it.returnType.startsWith("L")
        }
    }.orThrow("Could not find modifier rounding call before post_youtube_play_icon")
    val modifierType = roundRef.returnType
    val roundSmali = roundRef.toSmali()

    val roundIndices = requireCount(
        insts.indices.filter { insts[it].staticCallRef()?.toSmali() == roundSmali },
        2,
        "calls to $roundSmali",
    )
    val inset16Idx = requireCount(findFloatConstIndices(insts, FLOAT_16_BITS), 1, "literal 16.0f").single()
    val inset32Idx = requireCount(findFloatConstIndices(insts, FLOAT_32_BITS), 1, "literal 32.0f").single()

    val edits = mutableListOf<Pair<Int, () -> Unit>>()
    for (idx in roundIndices) {
        edits.add(roundingEdit(method, insts, idx, modifierType))
    }
    for ((idx, helper) in listOf(inset16Idx to "youtubeInset", inset32Idx to "youtubeWidthInset")) {
        val reg = (insts[idx] as OneRegisterInstruction).registerA
        edits.add(
            idx to {
                method.addInstructions(
                    idx + 1,
                    """
                        invoke-static/range { v$reg .. v$reg }, $EXTENSION_CLASS->$helper(F)F
                        move-result v$reg
                    """.trimIndent(),
                )
            },
        )
    }

    // Edit from the highest index down so earlier indices stay valid.
    for ((_, apply) in edits.sortedByDescending { it.first }) {
        apply()
    }
    method.addInstructions(
        0,
        "invoke-static/range { p0 .. p0 }, $EXTENSION_CLASS->beginYoutube(Ljava/lang/Object;)V",
    )

    fillRoundMediaBridge(roundRef, modifierType)
}

private fun requireCount(indices: List<Int>, count: Int, what: String): List<Int> {
    if (indices.size != count) {
        throw PatchException("Expected $count $what in YoutubeVideoSection, found ${indices.size}")
    }
    return indices
}

private fun roundingEdit(
    method: MutableMethod,
    insts: List<Instruction>,
    idx: Int,
    modifierType: String,
): Pair<Int, () -> Unit> {
    val argReg = insts[idx].registersUsed.singleOrNull()
        .orThrow("Expected 1 register in rounding call at index $idx")
    val moveIdx = idx + 1
    val moveInst = insts.getOrNull(moveIdx)
        ?.takeIf { it.opcode == Opcode.MOVE_RESULT_OBJECT }
        .orThrow("Expected move-result-object after rounding call at index $idx")
    val resReg = (moveInst as OneRegisterInstruction).registerA
    return idx to {
        method.addInstructions(moveIdx + 1, "check-cast v$resReg, $modifierType")
        method.replaceInstruction(
            idx,
            "invoke-static/range { v$argReg .. v$argReg }, $EXTENSION_CLASS->youtubeShape(Ljava/lang/Object;)Ljava/lang/Object;",
        )
    }
}

private fun fillRoundMediaBridge(roundRef: MethodReference, modifierType: String) {
    fillBridge(
        "roundMedia",
        """
            check-cast p0, $modifierType
            invoke-static { p0 }, ${roundRef.toSmali()}
            move-result-object p0
            return-object p0
        """,
        extensionClass = EXTENSION_CLASS,
    )
}

private fun findFloatConstIndices(insts: List<Instruction>, bits: Int): List<Int> =
    insts.indices.filter { i ->
        val inst = insts[i]
        (inst.opcode == Opcode.CONST_HIGH16 || inst.opcode == Opcode.CONST) &&
            (inst as? NarrowLiteralInstruction)?.narrowLiteral == bits
    }
