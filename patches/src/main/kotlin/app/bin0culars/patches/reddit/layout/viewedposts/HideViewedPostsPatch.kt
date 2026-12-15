package app.bin0culars.patches.reddit.layout.viewedposts

import app.bin0culars.patches.reddit.layout.contenttypefilter.feedPageFilterPatch
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsChoice
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsSection
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsSetting
import app.bin0culars.patches.reddit.misc.settings.addBinocularsModsSetting
import app.bin0culars.patches.reddit.misc.settings.binocularsModsSettingsPatch
import app.bin0culars.patches.reddit.shared.Constants.COMPATIBILITY_REDDIT
import app.bin0culars.patches.reddit.shared.PatchCategory
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch

private const val EXTENSION_CLASS = "Lapp/bin0culars/extension/reddit/ViewedPosts;"

@Suppress("unused")
val hideViewedPostsPatch =
    patch(
        name = "Hide viewed posts",
        description = "Hides posts you've already viewed on Home, Following and Popular. Turn it on in Settings → bin0culars mods.",
        default = true,
    ) {
        compatibleWith(COMPATIBILITY_REDDIT)
        category(PatchCategory.FEED)
        dependsOn(binocularsModsSettingsPatch, feedPageFilterPatch)
        extendWith("extensions/extension.mpe")

        execute {
            addBinocularsModsSetting(
                BinocularsModsSetting(
                    key = "hide_viewed_posts",
                    section = BinocularsModsSection.FEED,
                    title = "Hide viewed posts",
                    summary = "Leaves out posts you've already viewed on Home, Following and Popular the next time the feed loads. Only posts viewed while this is on count. The list stays on your device; choosing Off clears it.",
                    aiHint = "Stop seeing the same posts again after reading or scrolling past them",
                    choices = listOf(
                        BinocularsModsChoice("off", "Off"),
                        BinocularsModsChoice("opened", "Posts I opened"),
                        BinocularsModsChoice("seen", "Posts I opened or scrolled past"),
                    ),
                    defaultChoice = "off",
                ),
            )

            MarkLinkAsReadFingerprint.method.addInstructions(
                0,
                "invoke-static { p1 }, $EXTENSION_CLASS->onOpened(Ljava/lang/String;)V",
            )
            MarkLinksAsSeenFingerprint.method.addInstructions(
                0,
                "invoke-static { p1 }, $EXTENSION_CLASS->onSeen(Ljava/util/List;)V",
            )
        }
    }
