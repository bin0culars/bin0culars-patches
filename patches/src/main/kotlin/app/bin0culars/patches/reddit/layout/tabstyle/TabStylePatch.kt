package app.bin0culars.patches.reddit.layout.tabstyle

import app.bin0culars.patches.reddit.layout.feedcards.hookCardShadowBridges
import app.bin0culars.patches.reddit.layout.glassnav.fillBridge
import app.bin0culars.patches.reddit.layout.glassnav.findPaddingRef
import app.bin0culars.patches.reddit.layout.glassnav.toSmali
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsChoice
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsGroup.TABS_STYLE
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsSection.APPEARANCE_TABS
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsSetting
import app.bin0culars.patches.reddit.misc.settings.addBinocularsModsSetting
import app.bin0culars.patches.reddit.misc.settings.binocularsModsSettingsPatch
import app.bin0culars.patches.reddit.shared.Constants.COMPATIBILITY_REDDIT
import app.bin0culars.patches.reddit.shared.PatchCategory
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.registersUsed

internal const val EXTENSION_CLASS = "Lapp/bin0culars/extension/reddit/TabStylePatch;"
private val TAB_ITEM_CTOR_PARAMS = listOf("F", "F", "F", "F", "F")

@Suppress("unused")
val tabStylePatch =
    patch(
        name = "Tab style",
        description = "Adds a filled selected tab instead of an underline. Set it up in Settings → bin0culars mods → Appearance → Tabs and top bar.",
        default = true,
    ) {
        compatibleWith(COMPATIBILITY_REDDIT)
        category(PatchCategory.APPEARANCE)
        dependsOn(binocularsModsSettingsPatch)
        extendWith("extensions/extension.mpe")

        execute {
            addBinocularsModsSetting(
                BinocularsModsSetting(
                    key = "tab_style",
                    section = APPEARANCE_TABS,
                    group = TABS_STYLE,
                    title = "Tab style",
                    summary = "How tabs look, such as on Home, in Inbox and on profiles. Filled puts the selected tab in a solid pill and the others in soft boxes. With Glass tabs on, the Home tabs keep the glass bar and only the selected tab is filled.",
                    aiHint = "Put the selected tab in a solid pill and other tabs in soft boxes",
                    choices = listOf(
                        BinocularsModsChoice("app_default", "Reddit default"),
                        BinocularsModsChoice("filled", "Filled"),
                    ),
                    defaultChoice = "app_default",
                ),
            )

            hookTabIndicator()
            hookTabItem()
            hookTabLabelAndBox()
            hookHomeTabRow()
            hookPaddingBridge()
            hookCardShadowBridges(EXTENSION_CLASS)
        }
    }

private fun hookTabIndicator() {
    val match = TabIndicatorFingerprint.match()
    val method = match.method
    val heightMatch = match.instructionMatches[3]
    val shapeMatch = match.instructionMatches[4]
    val bgMatch = match.instructionMatches[5]

    val bgRegs = bgMatch.instruction.registersUsed
    val modReg = bgRegs[0]
    val modifierType = bgMatch.methodReference.parameterTypes[0]
    val shapeFloatReg = shapeMatch.instruction.registersUsed.single()
    val heightFloatReg = heightMatch.instruction.registersUsed[1]

    // Insert from the last instruction to the first so earlier indices stay valid.
    method.addInstructions(
        bgMatch.index,
        """
            invoke-static { v$modReg }, $EXTENSION_CLASS->indicatorModifier(Ljava/lang/Object;)Ljava/lang/Object;
            move-result-object v$modReg
            check-cast v$modReg, $modifierType
        """.trimIndent(),
    )
    method.addInstructions(
        shapeMatch.index,
        """
            invoke-static { v$shapeFloatReg }, $EXTENSION_CLASS->indicatorCorner(F)F
            move-result v$shapeFloatReg
        """.trimIndent(),
    )
    method.addInstructions(
        heightMatch.index,
        """
            invoke-static { v$heightFloatReg }, $EXTENSION_CLASS->indicatorHeight(F)F
            move-result v$heightFloatReg
        """.trimIndent(),
    )
}

private fun hookTabItem() {
    val ctor = TabItemToStringFingerprint.classDef.methods.single {
        it.name == "<init>" && it.parameterTypes.map { p -> p.toString() } == TAB_ITEM_CTOR_PARAMS
    }
    ctor.addInstructions(
        1,
        """
            invoke-static { p4, p1 }, $EXTENSION_CLASS->indicatorEdge(FF)F
            move-result p4
            invoke-static { p5, p2 }, $EXTENSION_CLASS->indicatorEdge(FF)F
            move-result p5
        """.trimIndent(),
    )
}

private fun hookPaddingBridge() {
    val paddingRef = findPaddingRef()
    fillBridge(
        "padding",
        """
            check-cast p0, ${paddingRef.parameterTypes[0]}
            invoke-static/range { p0 .. p5 }, ${paddingRef.toSmali()}
            move-result-object p0
            return-object p0
        """,
        extensionClass = EXTENSION_CLASS,
    )
}
