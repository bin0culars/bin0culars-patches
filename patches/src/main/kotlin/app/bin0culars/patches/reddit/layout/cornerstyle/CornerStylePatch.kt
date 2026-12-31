package app.bin0culars.patches.reddit.layout.cornerstyle

import app.bin0culars.patches.reddit.misc.settings.BinocularsModsChoice
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsGroup.SHAPES_SHAPES
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsSection.APPEARANCE_SHAPES
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsSetting
import app.bin0culars.patches.reddit.misc.settings.addBinocularsModsSetting
import app.bin0culars.patches.reddit.misc.settings.binocularsModsSettingsPatch
import app.bin0culars.patches.reddit.shared.Constants.COMPATIBILITY_REDDIT
import app.bin0culars.patches.reddit.shared.PatchCategory
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch

private const val EXTENSION_CLASS = "Lapp/bin0culars/extension/reddit/CornerStylePatch;"

@Suppress("unused")
val cornerStylePatch =
    patch(
        name = "Corner style",
        description = "Adds rounder corners across the app, up to Material 3 Expressive roundness. Set it up in Settings → bin0culars mods → Appearance → Shapes and text.",
        default = true,
    ) {
        compatibleWith(COMPATIBILITY_REDDIT)
        category(PatchCategory.APPEARANCE)
        dependsOn(binocularsModsSettingsPatch)
        extendWith("extensions/extension.mpe")

        execute {
            addBinocularsModsSetting(
                BinocularsModsSetting(
                    key = "corner_style",
                    section = APPEARANCE_SHAPES,
                    group = SHAPES_SHAPES,
                    title = "Corner style",
                    summary = "How round boxes, pictures, sheets and menus are. Circles and pill buttons stay the same.",
                    aiHint = "Make corners rounder across the app, Material 3 Expressive shapes",
                    choices = listOf(
                        BinocularsModsChoice("app_default", "Reddit default"),
                        BinocularsModsChoice("rounder", "Rounder"),
                        BinocularsModsChoice("expressive", "Expressive"),
                    ),
                    defaultChoice = "app_default",
                ),
            )

            val shapeType = RoundedCornerShapeToStringFingerprint.originalClassDef.type
            val singleFactory = RoundedCornerShapeSingleFingerprint(shapeType).method
            val fourFactory = RoundedCornerShapeFourFingerprint(shapeType).method

            singleFactory.addInstructions(0, scaleParams(1))
            fourFactory.addInstructions(0, scaleParams(4))
        }
    }

private fun scaleParams(count: Int): String =
    (0 until count).joinToString("\n") { i ->
        """
            invoke-static { p$i }, $EXTENSION_CLASS->cornerDp(F)F
            move-result p$i
        """.trimIndent()
    }
