package app.bin0culars.patches.reddit.layout.joinedbuttons

import app.bin0culars.patches.reddit.layout.glassnav.orThrow
import app.bin0culars.patches.reddit.layout.glassnav.toSmali
import app.bin0culars.patches.reddit.layout.postcardstyle.staticCallRef
import app.bin0culars.patches.reddit.layout.quickbuttons.paramWidth
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.util.proxy.mutableTypes.MutableClass
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.registersUsed
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

internal const val EXTENSION_CLASS = "Lapp/bin0culars/extension/reddit/JoinedButtonsPatch;"
internal const val VOTE_SIZE_TYPE = "Lcom/reddit/ui/compose/ds/VoteButtonGroupSize;"
internal const val VOTE_APPEARANCE_TYPE = "Lcom/reddit/ui/compose/ds/VoteButtonGroupAppearance;"
internal const val ACTION_SIZE_TYPE = "Lcom/reddit/ui/compose/ds/ContentActionButtonSize;"
internal const val ACTION_APPEARANCE_TYPE = "Lcom/reddit/ui/compose/ds/ContentActionButtonAppearance;"

private val GAP_SIX_BITS = 6f.toRawBits()

internal fun findSixDpConstIndices(method: Method): List<Int> {
    val insts = method.implementation?.instructions?.toList() ?: return emptyList()
    return insts.indices.filter { i ->
        val inst = insts[i]
        inst.opcode == Opcode.CONST_HIGH16 &&
            (inst as? NarrowLiteralInstruction)?.narrowLiteral == GAP_SIX_BITS
    }
}

internal fun findRowMethod(slotsClass: MutableClass): MutableMethod =
    slotsClass.methods.singleOrNull { m ->
        val p = m.parameterTypes.map { it.toString() }
        AccessFlags.STATIC.isSet(m.accessFlags) &&
            m.returnType == "V" &&
            p.size == 8 &&
            p[7] == "I" &&
            p[2] == p[3] &&
            p[2] == p[4] &&
            p[2] == p[5] &&
            m.implementation != null &&
            findSixDpConstIndices(m).size == 3
    }.orThrow("Could not uniquely find action bar row method in ${slotsClass.type}")

internal fun findMethodCallingDraw(
    slotsClass: MutableClass,
    sizeType: String,
    appearanceType: String,
    label: String,
): Pair<MutableMethod, MethodReference> {
    val matches = slotsClass.methods.mapNotNull { method ->
        val call = method.implementation?.instructions?.firstNotNullOfOrNull { inst ->
            val ref = inst.staticCallRef() ?: return@firstNotNullOfOrNull null
            if (ref.definingClass == slotsClass.type) return@firstNotNullOfOrNull null
            val p = ref.parameterTypes.map { it.toString() }
            if (sizeType in p && appearanceType in p) ref else null
        }
        call?.let { method to it }
    }
    return matches.singleOrNull()
        .orThrow("Expected 1 method calling $label draw in ${slotsClass.type}, found ${matches.size}")
}

internal fun findVoteCallerKeys(slotsClass: MutableClass, voteMethod: MutableMethod): Set<String> {
    val voteKey = voteMethod.toSmali()
    val callers = slotsClass.methods.filter { m ->
        m.implementation?.instructions?.any { inst ->
            inst.staticCallRef()?.toSmali() == voteKey
        } == true
    }.map { it.toSmali() }
    return (callers + voteKey).toSet()
}

internal fun resolveDrawMethod(ref: MethodReference): MutableMethod {
    val targetClass = mutableClassDefBy(ref.definingClass)
    val params = ref.parameterTypes.map { it.toString() }
    return targetClass.methods.singleOrNull { m ->
        AccessFlags.STATIC.isSet(m.accessFlags) &&
            m.name == ref.name &&
            m.returnType == ref.returnType &&
            m.parameterTypes.map { it.toString() } == params
    }.orThrow("Could not resolve draw method ${ref.toSmali()}")
}

internal fun resolveVoteDrawMethod(ref: MethodReference, shapeType: String): MutableMethod {
    val drawMethod = resolveDrawMethod(ref)
    if (hasShapeSget(drawMethod, shapeType)) return drawMethod

    val selfParams = drawMethod.parameterTypes.map { it.toString() }
    val innerCalls = drawMethod.instructions.mapNotNull { inst ->
        val call = inst.staticCallRef() ?: return@mapNotNull null
        val p = call.parameterTypes.map { it.toString() }
        val isSelf = call.definingClass == drawMethod.definingClass &&
            call.name == drawMethod.name &&
            p == selfParams
        if (!isSelf && VOTE_SIZE_TYPE in p && VOTE_APPEARANCE_TYPE in p) call else null
    }
    val innerRef = innerCalls.singleOrNull()
        .orThrow("Expected 1 inner vote draw call in ${drawMethod.toSmali()}, found ${innerCalls.size}")
    val innerMethod = resolveDrawMethod(innerRef)
    if (!hasShapeSget(innerMethod, shapeType)) {
        throw PatchException("Could not find RoundedCornerShape sget-object in ${drawMethod.toSmali()} or ${innerMethod.toSmali()}")
    }
    return innerMethod
}

private fun hasShapeSget(method: MutableMethod, shapeType: String): Boolean =
    method.instructions.any { inst ->
        inst.opcode == Opcode.SGET_OBJECT &&
            ((inst as? ReferenceInstruction)?.reference as? FieldReference)?.type == shapeType
    }

internal fun findSingleCallIndex(method: MutableMethod, targetRef: MethodReference): Int {
    val targetSmali = targetRef.toSmali()
    val indices = method.instructions.indices.filter { i ->
        method.instructions[i].staticCallRef()?.toSmali() == targetSmali
    }
    return indices.singleOrNull()
        .orThrow("Expected 1 call to $targetSmali in ${method.name}, found ${indices.size}")
}

internal fun drawArgRegister(inst: Instruction, ref: MethodReference, paramIndex: Int): Int {
    val regOffset = ref.parameterTypes.take(paramIndex).sumOf { paramWidth(it.toString()) }
    return inst.registersUsed.getOrNull(regOffset)
        .orThrow("Missing register for param $paramIndex in ${ref.toSmali()}")
}

internal fun findWidthCallIndices(rowMethod: MutableMethod): List<Int> {
    val insts = rowMethod.instructions
    val byTarget = insts.indices.mapNotNull { i ->
        val ref = insts[i].staticCallRef() ?: return@mapNotNull null
        val p = ref.parameterTypes.map { it.toString() }
        if (p.size == 2 && p[1] == "F" && ref.returnType == p[0]) ref.toSmali() to i else null
    }.groupBy({ it.first }, { it.second })
    val fourGroups = byTarget.values.filter { it.size == 4 }
    return fourGroups.singleOrNull()
        .orThrow("Expected 1 width method with 4 calls in row method ${rowMethod.name}, found ${fourGroups.size}")
}
