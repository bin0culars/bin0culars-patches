package app.bin0culars.patches.reddit.layout.naviconsize

import app.bin0culars.patches.reddit.misc.settings.BinocularsModsGroup.NAV_BUTTONS
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsSection.NAVIGATION
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsSetting
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsSlider
import app.bin0culars.patches.reddit.misc.settings.addBinocularsModsSetting
import app.bin0culars.patches.reddit.misc.settings.binocularsModsSettingsPatch
import app.bin0culars.patches.reddit.shared.Constants.COMPATIBILITY_REDDIT
import app.bin0culars.patches.reddit.shared.PatchCategory
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.BuilderInstruction
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference

private const val EXTENSION_CLASS = "Lapp/bin0culars/extension/reddit/NavigationIconSizePatch;"
private const val MIN_NAV_BUTTON_METHODS = 2
private const val MIN_ICON_SIZE_SITES = 2
private val FLOAT_24_BITS = 24f.toRawBits()

private val INVOKE_OPCODES = setOf(
    Opcode.INVOKE_VIRTUAL,
    Opcode.INVOKE_SUPER,
    Opcode.INVOKE_DIRECT,
    Opcode.INVOKE_STATIC,
    Opcode.INVOKE_INTERFACE,
    Opcode.INVOKE_VIRTUAL_RANGE,
    Opcode.INVOKE_SUPER_RANGE,
    Opcode.INVOKE_DIRECT_RANGE,
    Opcode.INVOKE_STATIC_RANGE,
    Opcode.INVOKE_INTERFACE_RANGE,
)

@Suppress("unused")
val navigationIconSizePatch =
    patch(
        name = "Navigation icon size",
        description = "Makes the icons in the bottom navigation bar bigger or smaller. Change it in Settings → bin0culars mods → Appearance → Navigation bar.",
        default = true,
    ) {
        compatibleWith(COMPATIBILITY_REDDIT)
        category(PatchCategory.NAVIGATION)
        dependsOn(binocularsModsSettingsPatch)
        extendWith("extensions/extension.mpe")

        execute {
            addBinocularsModsSetting(
                BinocularsModsSetting(
                    key = "navigation_icon_size",
                    section = NAVIGATION,
                    title = "Icon size",
                    summary = "Size of the icons in the navigation bar. Restart the app to apply.",
                    aiHint = "Make the bottom bar icons bigger or smaller",
                    slider = BinocularsModsSlider(min = 70, max = 130, step = 10, unit = "%", default = 100),
                    group = NAV_BUTTONS,
                ),
            )

            hookNavButtonIcons()
        }
    }

private fun hookNavButtonIcons() {
    val targetClass = NavButtonIconFingerprint.classDef
    val targets = targetClass.methods.filter(::isNavButtonIconMethod)
    if (targets.size < MIN_NAV_BUTTON_METHODS) {
        throw PatchException(
            "Expected at least $MIN_NAV_BUTTON_METHODS nav button methods in ${targetClass.type}, found ${targets.size}",
        )
    }
    targets.forEach(::hookNavButtonMethod)
}

private fun isNavButtonIconMethod(method: Method): Boolean =
    method.implementation?.instructions?.let { instructions ->
        instructions.any { isString(it, BOTTOM_NAV_BUTTON_TAG) } &&
            instructions.any(::isIconStyleFilled)
    } ?: false

private fun isString(instruction: Instruction, value: String): Boolean =
    (instruction.opcode == Opcode.CONST_STRING || instruction.opcode == Opcode.CONST_STRING_JUMBO) &&
        ((instruction as? ReferenceInstruction)?.reference as? StringReference)?.string == value

private fun isIconStyleFilled(instruction: Instruction): Boolean {
    val ref = (instruction as? ReferenceInstruction)?.reference as? FieldReference ?: return false
    return ref.definingClass == ICON_STYLE_CLASS && ref.name == ICON_STYLE_FILLED
}

private fun hookNavButtonMethod(method: MutableMethod) {
    val sites = findIconSizeSites(method)
    if (sites.size < MIN_ICON_SIZE_SITES) {
        throw PatchException(
            "Expected at least $MIN_ICON_SIZE_SITES icon size sites in ${method.name}, found ${sites.size}",
        )
    }
    for ((insertIndex, reg) in sites.asReversed()) {
        // Use /range so registers >= 16 stay valid.
        method.addInstructions(
            insertIndex,
            """
                invoke-static/range { v$reg .. v$reg }, $EXTENSION_CLASS->iconSize(F)F
                move-result v$reg
            """.trimIndent(),
        )
    }
}

private fun findIconSizeSites(method: MutableMethod): List<Pair<Int, Int>> =
    method.implementation?.instructions?.let { instructions ->
        (0 until instructions.size - 1).mapNotNull { index -> iconSizeSiteAt(instructions, index) }
    } ?: emptyList()

private fun iconSizeSiteAt(instructions: List<BuilderInstruction>, index: Int): Pair<Int, Int>? {
    val inst = instructions[index]
    if (!isConst24f(inst)) return null
    val reg = (inst as OneRegisterInstruction).registerA
    val next = instructions[index + 1]
    return (index + 1 to reg).takeIf { next.location.labels.isEmpty() && invokeUsesRegister(next, reg) }
}

private fun isConst24f(instruction: Instruction): Boolean =
    (instruction.opcode == Opcode.CONST_HIGH16 || instruction.opcode == Opcode.CONST) &&
        (instruction as? NarrowLiteralInstruction)?.narrowLiteral == FLOAT_24_BITS

private fun invokeUsesRegister(instruction: Instruction, register: Int): Boolean {
    if (instruction.opcode !in INVOKE_OPCODES) {
        return false
    }
    return when (instruction) {
        is RegisterRangeInstruction ->
            register in instruction.startRegister until (instruction.startRegister + instruction.registerCount)

        is FiveRegisterInstruction -> {
            val regs = intArrayOf(
                instruction.registerC,
                instruction.registerD,
                instruction.registerE,
                instruction.registerF,
                instruction.registerG,
            )
            (0 until instruction.registerCount).any { regs[it] == register }
        }

        else -> false
    }
}
