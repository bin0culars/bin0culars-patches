package app.bin0culars.patches.reddit.layout.loadingstyle

import app.bin0culars.patches.reddit.misc.settings.BinocularsModsChoice
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsGroup.SHAPES_SHAPES
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsSection.APPEARANCE_SHAPES
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsSetting
import app.bin0culars.patches.reddit.misc.settings.addBinocularsModsSetting
import app.bin0culars.patches.reddit.misc.settings.binocularsModsSettingsPatch
import app.bin0culars.patches.reddit.shared.Constants.COMPATIBILITY_REDDIT
import app.bin0culars.patches.reddit.shared.PatchCategory
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.registersUsed

private const val EXTENSION_CLASS = "Lapp/bin0culars/extension/reddit/LoadingStylePatch;"

@Suppress("unused")
val loadingStylePatch =
    patch(
        name = "Loading style",
        description = "Replaces Reddit's loading and refresh animations with Material 3 Expressive ones. Set it up in Settings → bin0culars mods → Appearance → Shapes and text.",
        default = true,
    ) {
        compatibleWith(COMPATIBILITY_REDDIT)
        category(PatchCategory.APPEARANCE)
        dependsOn(binocularsModsSettingsPatch)
        extendWith("extensions/extension.mpe")

        execute {
            addBinocularsModsSetting(
                BinocularsModsSetting(
                    key = "loading_style",
                    section = APPEARANCE_SHAPES,
                    group = SHAPES_SHAPES,
                    title = "Loading style",
                    summary = "The animation shown while pages load or refresh.",
                    aiHint = "Replace the loading Snoo and spinner animations with Material 3 Expressive morphing shape and wavy ring",
                    choices = listOf(
                        BinocularsModsChoice("app_default", "Reddit default"),
                        BinocularsModsChoice("expressive", "Expressive shape"),
                    ),
                    defaultChoice = "app_default",
                ),
            )

            val match = LottieRawResourceFingerprint.instructionMatches.first()
            val regs = match.instruction.registersUsed
            if (regs.size != 2 || regs.any { it > 15 }) {
                throw PatchException("Unexpected Resources.openRawResource registers: $regs")
            }
            LottieRawResourceFingerprint.method.replaceInstruction(
                match.index,
                "invoke-static { v${regs[0]}, v${regs[1]} }, " +
                    "$EXTENSION_CLASS->openRawResource(Landroid/content/res/Resources;I)Ljava/io/InputStream;",
            )
        }
    }
