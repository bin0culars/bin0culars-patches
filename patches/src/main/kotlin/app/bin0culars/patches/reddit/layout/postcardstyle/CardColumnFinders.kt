package app.bin0culars.patches.reddit.layout.postcardstyle

import app.bin0culars.patches.reddit.layout.glassnav.orThrow
import app.morphe.patcher.patch.classDefByOrNull
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference

private val TEST_TAG_PARAMS = listOf("L", "Ljava/lang/String;")
private val TEST_TAG_HELPER_PARAMS = listOf("L", "Ljava/lang/String;", "L")

internal fun Instruction.staticCallRef(): MethodReference? =
    if (opcode == Opcode.INVOKE_STATIC || opcode == Opcode.INVOKE_STATIC_RANGE) {
        (this as? ReferenceInstruction)?.reference as? MethodReference
    } else {
        null
    }

internal fun MethodReference.matchesParams(expected: List<String>): Boolean =
    parameterTypes.size == expected.size &&
        parameterTypes.indices.all { i ->
            val actual = parameterTypes[i].toString()
            val want = expected[i]
            if (want == "L") actual.startsWith("L") else actual == want
        }

internal fun findTestTagRef(
    insts: List<Instruction>,
    unitStrIdx: Int,
): MethodReference = (unitStrIdx + 1 until insts.size).firstNotNullOfOrNull { i ->
    val ref = insts[i].staticCallRef()
    if (ref == null) {
        null
    } else if (ref.matchesParams(TEST_TAG_PARAMS) && ref.returnType == ref.parameterTypes[0].toString()) {
        ref
    } else if (ref.matchesParams(TEST_TAG_HELPER_PARAMS) && ref.returnType == ref.parameterTypes[2].toString()) {
        val helperParams = ref.parameterTypes.map { it.toString() }
        val helper = classDefByOrNull(ref.definingClass)?.methods?.firstOrNull {
            it.name == ref.name &&
                it.returnType == ref.returnType &&
                it.parameterTypes.map { p -> p.toString() } == helperParams
        }
        helper?.implementation?.instructions?.toList().orEmpty().firstNotNullOfOrNull { inst ->
            val inner = inst.staticCallRef()
            val matches = inner != null &&
                inner.matchesParams(TEST_TAG_PARAMS) &&
                inner.returnType == inner.parameterTypes[0].toString()
            if (matches) inner else null
        }
    } else {
        null
    }
}.orThrow("Could not find Modifier.testTag call after _unit")

internal fun findFirstIteratorCall(
    insts: List<Instruction>,
    startIdx: Int,
    name: String,
    returnType: String,
): Int? = (startIdx until insts.size).firstOrNull { i ->
    val inst = insts[i]
    val ref = (inst as? ReferenceInstruction)?.reference as? MethodReference
    val isIterator = inst.opcode == Opcode.INVOKE_INTERFACE && ref?.definingClass == "Ljava/util/Iterator;"
    val isTarget = ref?.name == name && ref.parameterTypes.isEmpty() && ref.returnType == returnType
    isIterator && isTarget
}

internal fun findSectionsField(
    insts: List<Instruction>,
    selfType: String,
    hookAIdx: Int,
    hasNextIdx: Int,
): FieldReference {
    val fieldAt: (Int) -> FieldReference? = { i ->
        val inst = insts[i]
        val ref = (inst as? ReferenceInstruction)?.reference as? FieldReference
        if (inst.opcode == Opcode.IGET_OBJECT && ref?.definingClass == selfType && isListType(ref.type)) ref else null
    }
    return (hookAIdx + 1 until hasNextIdx).firstNotNullOfOrNull(fieldAt)
        ?: (hookAIdx - 1 downTo 0).firstNotNullOfOrNull(fieldAt)
            .orThrow("Could not find List sections field on $selfType")
}

internal fun isListType(type: String): Boolean {
    if (type == "Ljava/util/List;" || !type.startsWith("L")) {
        return type == "Ljava/util/List;"
    }
    val visited = HashSet<String>()
    val queue = ArrayDeque<String>()
    queue.add(type)
    var found = false
    while (queue.isNotEmpty() && !found) {
        val current = queue.removeFirst()
        if (!visited.add(current)) continue
        if (current == "Ljava/util/List;") {
            found = true
        } else {
            val def = classDefByOrNull(current)
            def?.superclass?.let { queue.add(it) }
            def?.interfaces?.forEach { queue.add(it) }
        }
    }
    return found
}

internal fun findSectionCast(
    insts: List<Instruction>,
    nextIdx: Int,
): Pair<Int, String> {
    val limit = minOf(nextIdx + 6, insts.size)
    return (nextIdx + 1 until limit).firstNotNullOfOrNull { i ->
        val inst = insts[i]
        if (inst.opcode == Opcode.CHECK_CAST) {
            val reg = (inst as OneRegisterInstruction).registerA
            val type = ((inst as ReferenceInstruction).reference as TypeReference).type
            reg to type
        } else {
            null
        }
    }.orThrow("Could not find section check-cast after Iterator.next()")
}

internal fun findSectionKeyRef(
    insts: List<Instruction>,
    nextIdx: Int,
    sectionType: String,
): MethodReference = (nextIdx + 1 until insts.size).firstNotNullOfOrNull { i ->
    val inst = insts[i]
    val isIface = inst.opcode == Opcode.INVOKE_INTERFACE || inst.opcode == Opcode.INVOKE_INTERFACE_RANGE
    val ref = if (isIface) (inst as? ReferenceInstruction)?.reference as? MethodReference else null
    val isKey = ref?.definingClass == sectionType &&
        ref.parameterTypes.isEmpty() &&
        ref.returnType == "Ljava/lang/String;"
    if (isKey) ref else null
}.orThrow("Could not find section key method on $sectionType")

internal fun findDrawSectionIdx(
    insts: List<Instruction>,
    hasNextIdx: Int,
    sectionType: String,
    composerType: String,
): Int {
    val expected = listOf("L", composerType, "I")
    return (hasNextIdx + 1 until insts.size).firstOrNull { i ->
        val inst = insts[i]
        val isIface = inst.opcode == Opcode.INVOKE_INTERFACE || inst.opcode == Opcode.INVOKE_INTERFACE_RANGE
        val ref = if (isIface) (inst as? ReferenceInstruction)?.reference as? MethodReference else null
        val isSection = ref?.definingClass == sectionType && ref.returnType == "V"
        isSection && ref.matchesParams(expected)
    }.orThrow("Could not find section draw call on $sectionType")
}

internal fun findAlphaModifierIdx(
    insts: List<Instruction>,
    hasNextIdx: Int,
    drawIdx: Int,
    modifierType: String,
): Int {
    val expected = listOf(modifierType, "F")
    return (drawIdx - 1 downTo hasNextIdx + 1).firstOrNull { i ->
        val ref = insts[i].staticCallRef()
        ref != null && ref.returnType == modifierType && ref.matchesParams(expected)
    }.orThrow("Could not find alpha modifier call in FeedPostSection loop")
}
