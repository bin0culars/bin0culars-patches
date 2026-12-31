package app.bin0culars.patches.reddit.layout.tabstyle

import app.bin0culars.patches.reddit.layout.glassnav.HomeTabBarFingerprint
import app.bin0culars.patches.reddit.layout.glassnav.orThrow
import app.bin0culars.patches.reddit.layout.postcardstyle.staticCallRef
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.util.proxy.mutableTypes.MutableClass
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.registersUsed
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference

private const val HOME_TAB_BAR_TAG = "home_tab_bar"

internal fun hookHomeTabRow() {
    val match = HomeTabBarFingerprint.match()
    val rowMethod = match.method
    val ownerClass = match.classDef
    val insns = rowMethod.instructions

    // Read the height-call reference before modifying the row method.
    val heightRef = findHomeRowHeightRef(insns, ownerClass.type)
    val heightMethod = resolveHeightMethod(ownerClass, heightRef)

    hookHomeRowModifier(rowMethod, insns)
    hookHomeRowHeight(heightMethod)
}

private fun findHomeRowHeightRef(insns: List<Instruction>, ownerType: String): MethodReference {
    val refs = insns.mapNotNull { it.staticCallRef() }
        .filter { it.definingClass == ownerType && isHomeRowHeightCall(it) }
        .distinctBy {
            "${it.definingClass}->${it.name}${it.parameterTypes.joinToString("", "(", ")")}${it.returnType}"
        }
    return refs.singleOrNull()
        .orThrow("Expected unique static (Z+L)F height call in HomeTabBar, found ${refs.size}")
}

private fun isHomeRowHeightCall(ref: MethodReference): Boolean {
    if (ref.returnType != "F") return false
    val params = ref.parameterTypes.map { it.toString() }
    return params.size >= 2 &&
        params.last().startsWith("L") &&
        params.dropLast(1).all { it == "Z" }
}

private fun resolveHeightMethod(ownerClass: MutableClass, ref: MethodReference): MutableMethod {
    val targetParams = ref.parameterTypes.map { it.toString() }
    val matches = ownerClass.methods.filter {
        it.name == ref.name &&
            it.returnType == ref.returnType &&
            it.parameterTypes.map { p -> p.toString() } == targetParams
    }
    return matches.singleOrNull()
        .orThrow("Expected unique height method ${ref.name} in ${ownerClass.type}, found ${matches.size}")
}

private fun hookHomeRowModifier(rowMethod: MutableMethod, insns: List<Instruction>) {
    val tagIndices = insns.indices.filter { i ->
        val insn = insns[i]
        insn.opcode == Opcode.CONST_STRING &&
            ((insn as? ReferenceInstruction)?.reference as? StringReference)?.string == HOME_TAB_BAR_TAG
    }
    val tagIdx = tagIndices.singleOrNull()
        .orThrow("Expected unique const-string \"$HOME_TAB_BAR_TAG\" in HomeTabBar, found ${tagIndices.size}")

    val nextInsn = insns.getOrNull(tagIdx + 1)
    val callRef = nextInsn?.staticCallRef()
    val modType = callRef?.parameterTypes?.firstOrNull()?.toString()
    val validCall = callRef != null &&
        callRef.parameterTypes.size == 2 &&
        modType != null &&
        modType.startsWith("L") &&
        callRef.parameterTypes[1].toString() == "Ljava/lang/String;" &&
        callRef.returnType == modType
    val checkedModType = (if (validCall) modType else null)
        .orThrow("Expected invoke-static (L, String)L after \"$HOME_TAB_BAR_TAG\"")

    val modReg = nextInsn!!.registersUsed.first()
    rowMethod.addInstructions(
        tagIdx,
        """
            invoke-static/range { v$modReg .. v$modReg }, $EXTENSION_CLASS->homeRowModifier(Ljava/lang/Object;)Ljava/lang/Object;
            move-result-object v$modReg
            check-cast v$modReg, $checkedModType
        """.trimIndent(),
    )
}

private fun hookHomeRowHeight(heightMethod: MutableMethod) {
    val insns = heightMethod.instructions
    val returnIndices = insns.indices.filter { insns[it].opcode == Opcode.RETURN }
    val retIdx = returnIndices.singleOrNull()
        .orThrow("Expected unique return in ${heightMethod.name}, found ${returnIndices.size}")
    val retReg = (insns[retIdx] as OneRegisterInstruction).registerA

    // replaceInstruction keeps any branch label targeting the return on our hook.
    heightMethod.replaceInstruction(
        retIdx,
        "invoke-static/range { v$retReg .. v$retReg }, $EXTENSION_CLASS->homeRowHeight(F)F",
    )
    heightMethod.addInstructions(
        retIdx + 1,
        """
            move-result v$retReg
            return v$retReg
        """.trimIndent(),
    )
}
