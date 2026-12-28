package app.bin0culars.patches.reddit.layout.postcardstyle

import app.bin0culars.patches.reddit.layout.glassnav.fillBridge
import app.bin0culars.patches.reddit.layout.glassnav.orThrow
import app.bin0culars.patches.reddit.layout.glassnav.toSmali
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.classDefBy
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.util.registersUsed
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val COMPOSABLE_LAMBDA_TYPE = "Landroidx/compose/runtime/internal/a;"
private val DARK_COLORS_4_PARAMS = listOf("L", "L", "L", "I")

private data class ThemeWrapperResult(
    val wrapperRef: MethodReference,
    val darkRef: MethodReference,
    val darkMask: Int?,
)

internal fun hookThemeBridges(composerType: String) {
    val pagerMatch = FbpHorizontalPagerFingerprint.match()
    val (wrapperRef, darkRef, darkMask) = findThemeWrapperAndDark(
        pagerMatch.originalMethod,
        pagerMatch.originalClassDef,
        composerType,
    )
    val colorsType = wrapperRef.parameterTypes[0].toString()

    val darkSmali = when {
        darkRef.parameterTypes.size == 1 && darkRef.parameterTypes[0].toString() == composerType -> """
            check-cast p0, $composerType
            invoke-static { p0 }, ${darkRef.toSmali()}
            move-result-object p0
            return-object p0
        """

        darkRef.parameterTypes.size == 4 -> {
            val maskLiteral = darkMask
                .orThrow("Could not determine mask literal for ${darkRef.toSmali()}")
            """
                check-cast p1, ${darkRef.parameterTypes[0]}
                check-cast p2, ${darkRef.parameterTypes[1]}
                check-cast p3, ${darkRef.parameterTypes[2]}
                const p4, $maskLiteral
                invoke-static { p1, p2, p3, p4 }, ${darkRef.toSmali()}
                move-result-object p0
                return-object p0
            """
        }

        else -> throw PatchException("Unexpected darkColors helper signature: ${darkRef.toSmali()}")
    }
    fillBridge("darkColors", darkSmali, extensionClass = EXTENSION_CLASS)

    fillBridge(
        "withColors",
        """
            check-cast p0, $colorsType
            check-cast p1, ${wrapperRef.parameterTypes[1]}
            check-cast p2, ${wrapperRef.parameterTypes[2]}
            check-cast p3, ${wrapperRef.parameterTypes[3]}
            check-cast p4, $COMPOSABLE_LAMBDA_TYPE
            check-cast p5, $composerType
            invoke-static/range { p0 .. p7 }, ${wrapperRef.toSmali()}
            return-void
        """,
        extensionClass = EXTENSION_CLASS,
    )

    val composableLambdaCtor = findComposableLambdaCtor()
    fillBridge(
        "newComposableLambda",
        """
            new-instance p3, $COMPOSABLE_LAMBDA_TYPE
            check-cast p2, ${composableLambdaCtor.parameterTypes[2]}
            invoke-direct { p3, p0, p1, p2 }, ${composableLambdaCtor.toSmali()}
            return-object p3
        """,
        extensionClass = EXTENSION_CLASS,
    )
}

internal fun hookUnitBridge() {
    val unitField = classDefBy("Lkotlin/Unit;").fields.singleOrNull {
        AccessFlags.STATIC.isSet(it.accessFlags) && it.type == "Lkotlin/Unit;"
    }.orThrow("Could not find kotlin.Unit INSTANCE field")
    fillBridge(
        "kotlinUnit",
        """
            sget-object p0, ${unitField.definingClass}->${unitField.name}:${unitField.type}
            return-object p0
        """,
        extensionClass = EXTENSION_CLASS,
    )
}

private fun findComposableLambdaCtor(): Method {
    val expected = listOf("I", "Z", "L")
    return classDefByOrNull(COMPOSABLE_LAMBDA_TYPE)?.methods?.firstOrNull { method ->
        method.name == "<init>" && method.matchesParams(expected)
    }.orThrow("Could not find $COMPOSABLE_LAMBDA_TYPE constructor")
}

private fun findThemeWrapperAndDark(
    primaryMethod: Method,
    ownerClass: ClassDef,
    composerType: String,
): ThemeWrapperResult {
    val inPrimary = findThemeInMethod(primaryMethod, composerType)
    val found = inPrimary ?: ownerClass.methods
        .asSequence()
        .filter { it != primaryMethod }
        .firstNotNullOfOrNull { findThemeInMethod(it, composerType) }
    return found.orThrow("Could not find theme wrapper and dark colors helper in ${ownerClass.type}")
}

private fun findThemeInMethod(method: Method, composerType: String): ThemeWrapperResult? {
    val insts = method.implementation?.instructions?.toList() ?: return null
    val wrapperParams = listOf("L", "L", "L", "L", COMPOSABLE_LAMBDA_TYPE, composerType, "I", "I")
    return insts.indices.firstNotNullOfOrNull { i ->
        val ref = insts[i].staticCallRef()
        val isWrapper = ref != null && ref.returnType == "V" && ref.matchesParams(wrapperParams)
        if (!isWrapper) {
            null
        } else {
            val colorsType = ref.parameterTypes[0].toString()
            val darkIdx = findDarkColorsIdx(insts, i, colorsType, composerType)
            if (darkIdx == null) {
                null
            } else {
                val darkInst = insts[darkIdx]
                val darkRef = darkInst.staticCallRef()
                val darkMask = if (darkRef != null && darkRef.parameterTypes.size == 4) {
                    darkInst.registersUsed.getOrNull(3)?.let { reg -> findLastLiteral(insts, darkIdx, reg) }
                } else {
                    null
                }
                darkRef?.let { ThemeWrapperResult(ref, it, darkMask) }
            }
        }
    }
}

private fun findDarkColorsIdx(
    insts: List<Instruction>,
    beforeIdx: Int,
    colorsType: String,
    composerType: String,
): Int? {
    val composerParam = listOf(composerType)
    return (beforeIdx - 1 downTo 0).firstOrNull { j ->
        val prevRef = insts[j].staticCallRef()
        val matchesReturn = prevRef?.returnType == colorsType
        val matchesArgs = prevRef != null &&
            (prevRef.matchesParams(composerParam) || prevRef.matchesParams(DARK_COLORS_4_PARAMS))
        matchesReturn && matchesArgs
    }
}

private fun findLastLiteral(
    insts: List<Instruction>,
    beforeIdx: Int,
    reg: Int,
): Int? = (beforeIdx - 1 downTo 0).firstNotNullOfOrNull { i ->
    val inst = insts[i]
    val isMatch = inst is NarrowLiteralInstruction &&
        inst is OneRegisterInstruction &&
        inst.registerA == reg
    if (isMatch) inst.narrowLiteral else null
}
