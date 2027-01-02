package app.bin0culars.patches.reddit.layout.titlestyle

import app.bin0culars.patches.reddit.misc.settings.BinocularsModsChoice
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsGroup.SHAPES_TEXT
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsSection.APPEARANCE_SHAPES
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsSetting
import app.bin0culars.patches.reddit.misc.settings.addBinocularsModsSetting
import app.bin0culars.patches.reddit.misc.settings.binocularsModsSettingsPatch
import app.bin0culars.patches.reddit.shared.Constants.COMPATIBILITY_REDDIT
import app.bin0culars.patches.reddit.shared.PatchCategory
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter

private const val EXTENSION_CLASS = "Lapp/bin0culars/extension/reddit/TitleStylePatch;"

private val HEADING_FIELDS = listOf(
    "display",
    "title1",
    "title2",
    "title3",
    "headingReg18",
    "headingReg24",
    "headingReg32",
    "headingBold18",
    "headingBold24",
    "headingBold32",
)

@Suppress("unused")
val titleStylePatch =
    patch(
        name = "Title style",
        description = "Makes page titles and headings larger and bolder; post titles stay the same. Set it up in Settings → bin0culars mods → Appearance → Shapes and text.",
        default = true,
    ) {
        compatibleWith(COMPATIBILITY_REDDIT)
        category(PatchCategory.APPEARANCE)
        dependsOn(binocularsModsSettingsPatch)
        extendWith("extensions/extension.mpe")

        execute {
            addBinocularsModsSetting(
                BinocularsModsSetting(
                    key = "title_style",
                    section = APPEARANCE_SHAPES,
                    group = SHAPES_TEXT,
                    title = "Title style",
                    summary = "Size and weight of page titles and headings. Post titles stay the same.",
                    aiHint = "Make page titles and headings larger and bolder, Material 3 Expressive typography",
                    choices = listOf(
                        BinocularsModsChoice("app_default", "Reddit default"),
                        BinocularsModsChoice("larger", "Larger"),
                        BinocularsModsChoice("expressive", "Expressive"),
                    ),
                    defaultChoice = "app_default",
                ),
            )

            val typographyClassDef = TypographyToStringFingerprint.originalClassDef
            val typographyClass = typographyClassDef.type
            val styleType = findStyleType(typographyClassDef)
            val headingFields = resolveHeadingFields(typographyClass, styleType)

            val copyMethod = TextStyleCopyFingerprint(styleType).originalMethod
            val fontWeightType = copyMethod.parameterTypes[3].toString()
            fillCopyStyleBridge(styleType, fontWeightType, copyMethod)

            val ctor = TypographyConstructorFingerprint(typographyClass).method
            val instructions = ctor.instructions
            val returnIdx = instructions.indexOfLast { it.opcode == Opcode.RETURN_VOID }
            if (returnIdx <= 0) {
                throw PatchException("Could not find return-void in Typography.<init>")
            }
            val lastIputIdx = (returnIdx - 1 downTo 0).firstOrNull {
                instructions[it].opcode == Opcode.IPUT_OBJECT
            } ?: throw PatchException("Could not find last iput-object before return-void in Typography.<init>")
            val thisReg = (instructions[lastIputIdx] as TwoRegisterInstruction).registerB
            if (thisReg > 15) {
                throw PatchException("Typography.<init> this register out of range: v$thisReg")
            }
            val tmpReg = if (thisReg != 0) 0 else 1

            val smali = headingFields.joinToString("\n") { field ->
                """
                    iget-object v$tmpReg, v$thisReg, ${field.toSmali()}
                    invoke-static { v$tmpReg }, $EXTENSION_CLASS->titleStyle(Ljava/lang/Object;)Ljava/lang/Object;
                    move-result-object v$tmpReg
                    check-cast v$tmpReg, $styleType
                    iput-object v$tmpReg, v$thisReg, ${field.toSmali()}
                """.trimIndent()
            }
            ctor.addInstructions(returnIdx, smali)
        }
    }

private fun findStyleType(classDef: ClassDef): String =
    classDef.instanceFields
        .filter { AccessFlags.FINAL.isSet(it.accessFlags) }
        .groupingBy { it.type }
        .eachCount()
        .maxByOrNull { it.value }
        ?.key
        ?: throw PatchException("Could not determine TextStyle type on ${classDef.type}")

private fun resolveHeadingFields(typographyClass: String, styleType: String): List<FieldReference> {
    val instructions = TypographyToStringFingerprint.originalMethod.implementation!!.instructions.toList()
    val labels = labelNames(instructions)
    val styleIgets = styleFields(instructions, typographyClass, styleType)
    if (labels.isEmpty() || labels.size != styleIgets.size) {
        throw PatchException("Typography.toString mismatch: ${labels.size} labels vs ${styleIgets.size} style fields")
    }
    val fieldMap = labels.zip(styleIgets).associate { (raw, field) ->
        raw.removePrefix("Typography(").removePrefix(", ").removeSuffix("=") to field
    }
    return HEADING_FIELDS.map { name ->
        fieldMap[name] ?: throw PatchException("Missing Typography heading field: $name")
    }
}

private fun labelNames(instructions: List<Instruction>): List<String> =
    instructions
        .filterIsInstance<ReferenceInstruction>()
        .mapNotNull { (it.reference as? StringReference)?.string }
        .filter { it.endsWith("=") }

private fun styleFields(
    instructions: List<Instruction>,
    typographyClass: String,
    styleType: String,
): List<FieldReference> =
    instructions
        .filterIsInstance<ReferenceInstruction>()
        .mapNotNull { it.reference as? FieldReference }
        .filter { it.definingClass == typographyClass && it.type == styleType }

private fun fillCopyStyleBridge(styleType: String, fontWeightType: String, copyMethod: MethodReference) {
    fillBridge(
        "copyStyle",
        locals = 19,
        smali = """
            move-object/from16 v0, p0
            check-cast v0, $styleType
            const-wide/16 v1, 0x0
            move-wide/from16 v3, p1
            move/from16 v6, p5
            new-instance v5, $fontWeightType
            invoke-direct { v5, v6 }, $fontWeightType-><init>(I)V
            const/4 v6, 0x0
            const-wide/16 v7, 0x0
            const/4 v9, 0x0
            const/4 v10, 0x0
            const/4 v11, 0x0
            const/4 v12, 0x0
            move-wide/from16 v13, p3
            const/4 v15, 0x0
            const/16 v16, 0x0
            const/16 v17, 0x0
            move/from16 v18, p6
            invoke-static/range { v0 .. v18 }, ${copyMethod.toSmali()}
            move-result-object v0
            return-object v0
        """,
    )
}

private fun fillBridge(name: String, locals: Int, smali: String) {
    val extClass = mutableClassDefBy(EXTENSION_CLASS)
    val stub = extClass.methods.firstOrNull { it.name == name }
        ?: throw PatchException("Could not find bridge stub $name in $EXTENSION_CLASS")
    val paramRegisters = stub.parameterTypes.sumOf {
        val type = it.toString()
        if (type == "J" || type == "D") 2 else 1
    }
    val params = stub.parameterTypes.map { ImmutableMethodParameter(it.toString(), null, null) }
    val replacement = ImmutableMethod(
        stub.definingClass,
        stub.name,
        params,
        stub.returnType,
        stub.accessFlags,
        null,
        null,
        MutableMethodImplementation(paramRegisters + locals),
    ).toMutable().apply {
        addInstructions(0, smali.trimIndent())
    }
    extClass.methods.remove(stub)
    extClass.methods.add(replacement)
}

private fun MethodReference.toSmali(): String =
    "$definingClass->$name(${parameterTypes.joinToString("")})$returnType"

private fun FieldReference.toSmali(): String =
    "$definingClass->$name:$type"
