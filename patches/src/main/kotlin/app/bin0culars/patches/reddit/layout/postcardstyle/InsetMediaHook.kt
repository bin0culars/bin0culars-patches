package app.bin0culars.patches.reddit.layout.postcardstyle

import app.bin0culars.patches.reddit.layout.glassnav.orThrow
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference

private const val GALLERY_SECTION_PREFIX = "gallery_section_"

internal fun hookInsetMedia(sectionType: String, drawSectionRef: MethodReference) {
    val galleryClasses = mutableListOf<ClassDef>()
    classDefForEach { classDef ->
        if (classDef.interfaces.contains(sectionType) && containsStringPrefix(classDef, GALLERY_SECTION_PREFIX)) {
            galleryClasses.add(classDef)
        }
    }
    if (galleryClasses.isEmpty()) {
        throw PatchException("Could not find gallery section class implementing $sectionType")
    }

    val drawParams = drawSectionRef.parameterTypes.map { it.toString() }
    val getterRef = galleryClasses.firstNotNullOfOrNull { findStyleGetterInClass(it, drawParams) }
        .orThrow("Could not find FeedPostStyle insetMedia getter from gallery section")
    val subclasses = findStyleSubclasses(getterRef.definingClass)
    if (subclasses.isEmpty()) {
        throw PatchException("No Normal/Revamped subclasses found for ${getterRef.definingClass}")
    }

    subclasses.forEach { subClass ->
        val mutableSub = mutableClassDefBy(subClass)
        val override = mutableSub.methods.firstOrNull {
            !AccessFlags.ABSTRACT.isSet(it.accessFlags) &&
                it.name == getterRef.name &&
                it.parameterTypes.isEmpty() &&
                it.returnType == "Z"
        }
        override?.let(::hookBooleanReturns)
    }
}

private fun findStyleGetterInClass(
    galleryClass: ClassDef,
    drawParams: List<String>,
): MethodReference? {
    val composable = galleryClass.methods.firstOrNull {
        !AccessFlags.STATIC.isSet(it.accessFlags) &&
            it.returnType == "V" &&
            it.parameterTypes.map { p -> p.toString() } == drawParams
    } ?: return null
    val candidateRefs = composable.implementation?.instructions?.toList().orEmpty()
        .asSequence()
        .filter { it.opcode == Opcode.INVOKE_VIRTUAL || it.opcode == Opcode.INVOKE_VIRTUAL_RANGE }
        .mapNotNull { (it as? ReferenceInstruction)?.reference as? MethodReference }
        .filter { it.parameterTypes.isEmpty() && it.returnType == "Z" }
        .distinctBy { "${it.definingClass}->${it.name}" }
    return candidateRefs.firstOrNull { ref ->
        val defining = classDefByOrNull(ref.definingClass)
        defining != null &&
            AccessFlags.ABSTRACT.isSet(defining.accessFlags) &&
            findStyleSubclasses(defining.type).isNotEmpty()
    }
}

private fun findStyleSubclasses(styleBaseType: String): List<ClassDef> {
    val result = mutableListOf<ClassDef>()
    classDefForEach { classDef ->
        if (classDef.superclass != styleBaseType) return@classDefForEach
        val toString = classDef.methods.firstOrNull {
            it.name == "toString" && it.parameterTypes.isEmpty() && it.returnType == "Ljava/lang/String;"
        } ?: return@classDefForEach
        val strings = toString.implementation?.instructions?.toList().orEmpty()
            .mapNotNull { ((it as? ReferenceInstruction)?.reference as? StringReference)?.string }
        val isNormalOrRevamped = strings.any { it == "Normal" || it == "Revamped" }
        val isCrosspost = strings.any { it.startsWith("Crosspost(") }
        if (isNormalOrRevamped && !isCrosspost) {
            result.add(classDef)
        }
    }
    return result
}

private fun hookBooleanReturns(method: MutableMethod) {
    val returnIndices = method.instructions.indices.filter {
        method.instructions[it].opcode == Opcode.RETURN
    }
    for (idx in returnIndices.asReversed()) {
        val reg = (method.instructions[idx] as OneRegisterInstruction).registerA
        method.addInstructions(
            idx,
            """
                invoke-static/range { v$reg .. v$reg }, $EXTENSION_CLASS->insetMedia(Z)Z
                move-result v$reg
            """.trimIndent(),
        )
    }
}

private fun containsStringPrefix(classDef: ClassDef, prefix: String): Boolean =
    classDef.methods.any { method ->
        method.implementation?.instructions?.any { inst ->
            val s = ((inst as? ReferenceInstruction)?.reference as? StringReference)?.string
            s != null && s.startsWith(prefix)
        } == true
    }
