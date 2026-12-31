package app.bin0culars.patches.reddit.layout.avatarshape

import app.bin0culars.patches.reddit.layout.cornerstyle.RoundedCornerShapeToStringFingerprint
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsChoice
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsGroup.SHAPES_SHAPES
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsSection.APPEARANCE_SHAPES
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsSetting
import app.bin0culars.patches.reddit.misc.settings.addBinocularsModsSetting
import app.bin0culars.patches.reddit.misc.settings.binocularsModsSettingsPatch
import app.bin0culars.patches.reddit.shared.Constants.COMPATIBILITY_REDDIT
import app.bin0culars.patches.reddit.shared.PatchCategory
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.smali.ExternalLabel

private const val EXTENSION_CLASS = "Lapp/bin0culars/extension/reddit/AvatarShapePatch;"

@Suppress("unused")
val avatarShapePatch =
    patch(
        name = "Avatar shape",
        description = "Adds rounded square user and community pictures. Set it up in Settings → bin0culars mods → Appearance → Shapes and text.",
        default = true,
    ) {
        compatibleWith(COMPATIBILITY_REDDIT)
        category(PatchCategory.APPEARANCE)
        dependsOn(binocularsModsSettingsPatch)
        extendWith("extensions/extension.mpe")

        execute {
            addBinocularsModsSetting(
                BinocularsModsSetting(
                    key = "avatar_shape",
                    section = APPEARANCE_SHAPES,
                    group = SHAPES_SHAPES,
                    title = "Avatar shape",
                    summary = "Shape of round user and community pictures.",
                    aiHint = "Make avatars and community icons square with rounded corners instead of circles",
                    choices = listOf(
                        BinocularsModsChoice("app_default", "Reddit default"),
                        BinocularsModsChoice("soft_square", "Soft square"),
                        BinocularsModsChoice("square", "Square"),
                    ),
                    defaultChoice = "app_default",
                ),
            )

            val shapeType = RoundedCornerShapeToStringFingerprint.originalClassDef.type
            val percentFactory = RoundedCornerShapePercentFingerprint(shapeType).originalMethod
            val factoryRef = "${percentFactory.definingClass}->${percentFactory.name}(I)${percentFactory.returnType}"
            val avatarMethod = AvatarOutlineFingerprint.method

            avatarMethod.addInstructionsWithLabels(
                0,
                """
                    invoke-static { p0 }, $EXTENSION_CLASS->cornerPercent(Ljava/lang/Enum;)I
                    move-result v0
                    if-ltz v0, :bin0_avatar_original
                    invoke-static { v0 }, $factoryRef
                    move-result-object v0
                    return-object v0
                """.trimIndent(),
                ExternalLabel("bin0_avatar_original", avatarMethod.getInstruction(0)),
            )
        }
    }
