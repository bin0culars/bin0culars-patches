package app.bin0culars.patches.reddit.layout.joinedbuttons

import app.bin0culars.patches.reddit.layout.glassnav.orThrow
import app.bin0culars.patches.reddit.layout.postcardstyle.staticCallRef
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference

internal fun hookVoteColours(voteDrawMethod: MutableMethod, shapeType: String) {
    val insts = voteDrawMethod.instructions
    val sgetIdx = insts.indices.firstOrNull { i ->
        val inst = insts[i]
        inst.opcode == Opcode.SGET_OBJECT &&
            ((inst as? ReferenceInstruction)?.reference as? FieldReference)?.type == shapeType
    }.orThrow("Could not find RoundedCornerShape sget-object in ${voteDrawMethod.definingClass}->${voteDrawMethod.name}")

    val after = (sgetIdx + 1) until insts.size
    val fillIdx = after.firstOrNull { i ->
        val ref = insts[i].staticCallRef() ?: return@firstOrNull false
        val p = ref.parameterTypes.map { it.toString() }
        p.size == 3 && p[1] == "J" && ref.returnType == p[0] && p[0].startsWith("L") && p[2].startsWith("L")
    }.orThrow("Could not find vote background call in ${voteDrawMethod.definingClass}->${voteDrawMethod.name}")

    val outlineIndices = after.filter { i ->
        val ref = insts[i].staticCallRef() ?: return@filter false
        val p = ref.parameterTypes.map { it.toString() }
        p.size == 4 && p[1] == "F" && p[2] == "J" && ref.returnType == p[0] && p[0].startsWith("L") && p[3].startsWith("L")
    }
    val outlineIdx = outlineIndices.singleOrNull()
        .orThrow("Expected 1 vote outline call in ${voteDrawMethod.definingClass}->${voteDrawMethod.name}, found ${outlineIndices.size}")

    val edits = listOf(
        fillIdx to { voteDrawMethod.hookWideColor(fillIdx, 1, "fill") },
        outlineIdx to { voteDrawMethod.hookWideColor(outlineIdx, 2, "outline") },
    )
    edits.sortedByDescending { it.first }.forEach { it.second() }
}

internal fun hookActionColours(actionDrawMethod: MutableMethod) {
    val insts = actionDrawMethod.instructions
    val matches = insts.indices.filter { i ->
        val ref = insts[i].staticCallRef() ?: return@filter false
        val p = ref.parameterTypes.map { it.toString() }
        p.size == 9 &&
            ref.returnType == "V" &&
            p[0].startsWith("L") &&
            p[1].startsWith("L") &&
            p[2] == "F" &&
            p[3] == "J" &&
            p[4].startsWith("L") &&
            p[5] == "Lkotlin/jvm/functions/Function2;" &&
            p[6].startsWith("L") &&
            p[7] == "I" &&
            p[8] == "I"
    }
    val idx = matches.singleOrNull()
        .orThrow("Expected 1 action surface call in ${actionDrawMethod.definingClass}->${actionDrawMethod.name}, found ${matches.size}")
    val inst = insts[idx]
    val ref = inst.staticCallRef()
        .orThrow("Expected static action surface call at $idx in ${actionDrawMethod.name}")
    val fillLo = drawArgRegister(inst, ref, 3)
    val borderReg = drawArgRegister(inst, ref, 4)
    val borderType = ref.parameterTypes[4].toString()
    actionDrawMethod.insertBeforeInvoke(
        idx,
        listOf(
            "invoke-static/range { v$fillLo .. v${fillLo + 1} }, $EXTENSION_CLASS->fill(J)J",
            "move-result-wide v$fillLo",
            "invoke-static/range { v$borderReg .. v$borderReg }, $EXTENSION_CLASS->border(Ljava/lang/Object;)Ljava/lang/Object;",
            "move-result-object v$borderReg",
            "check-cast v$borderReg, $borderType",
        ),
    )
}

private fun MutableMethod.hookWideColor(index: Int, paramIndex: Int, hookName: String) {
    val inst = instructions[index]
    val ref = inst.staticCallRef()
        .orThrow("Expected static color call at $index in $name")
    val lo = drawArgRegister(inst, ref, paramIndex)
    insertBeforeInvoke(
        index,
        listOf(
            "invoke-static/range { v$lo .. v${lo + 1} }, $EXTENSION_CLASS->$hookName(J)J",
            "move-result-wide v$lo",
        ),
    )
}
