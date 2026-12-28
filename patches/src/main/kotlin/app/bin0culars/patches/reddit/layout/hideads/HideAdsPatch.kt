package app.bin0culars.patches.reddit.layout.hideads

import app.bin0culars.patches.reddit.layout.glassnav.fillBridge
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsGroup.FEED_FILTERS
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsSection
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsSetting
import app.bin0culars.patches.reddit.misc.settings.addBinocularsModsSetting
import app.bin0culars.patches.reddit.misc.settings.binocularsModsSettingsPatch
import app.bin0culars.patches.reddit.shared.Constants.COMPATIBILITY_REDDIT
import app.bin0culars.patches.reddit.shared.PatchCategory
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction

@Suppress("unused")
val hideAdsPatch =
    patch(
        name = "Hide ads",
        description = "Hides promoted posts and other ads in feeds, search and comments.",
        default = true,
    ) {
        compatibleWith(COMPATIBILITY_REDDIT)
        category(PatchCategory.FEED)
        dependsOn(binocularsModsSettingsPatch)
        extendWith("extensions/extension.mpe")

        execute {
            registerSettings()
            fillIsAdElementBridge()
            fillIsPromotedLinkBridge()
            hookFeedData()
            hookFeedSections()
            hookPostDetailAdLoader()
            hookListingConstructor()
        }
    }

private fun registerSettings() {
    addBinocularsModsSetting(
        BinocularsModsSetting(
            key = "hide_ads",
            section = BinocularsModsSection.FEED,
            title = "Hide ads",
            summary = "Hides promoted posts in feeds and search, and ads around comments.",
            aiHint = "Remove sponsored and promoted posts, advertising",
            default = true,
            group = FEED_FILTERS,
            restartRequired = true,
        ),
    )
}

private fun fillIsAdElementBridge() {
    val adTypes = listOf(
        AdElementFingerprint,
        AdPromotedCommunityPostElementFingerprint,
        SearchAdPostFeedElementFingerprint,
        ConversationAdElementFingerprint,
        ConversationAdPlaceholderElementFingerprint,
    ).map { it.classDef.type }

    val checks = adTypes.joinToString("\n") { type ->
        """
            instance-of p1, p0, $type
            if-nez p1, :ad
        """.trimIndent()
    }

    val smali = """
        $checks
        const/4 p1, 0x0
        return p1
        :ad
        const/4 p1, 0x1
        return p1
    """.trimIndent()
    fillBridge("isAdElement", smali, EXTENSION_CLASS)
}

private fun fillIsPromotedLinkBridge() {
    val smali = """
        instance-of p1, p0, $LINK_CLASS
        if-eqz p1, :not_link
        check-cast p0, $LINK_CLASS
        invoke-virtual { p0 }, $LINK_CLASS->getPromoted()Z
        move-result p1
        return p1
        :not_link
        const/4 p1, 0x0
        return p1
    """.trimIndent()
    fillBridge("isPromotedLink", smali, EXTENSION_CLASS)
}

private fun hookFeedData() {
    FeedDataConstructorFingerprint.method.addInstructions(
        0,
        """
            invoke-static/range { p1 .. p1 }, $EXTENSION_CLASS->filterElements(Ljava/util/List;)Ljava/util/List;
            move-result-object p1
        """.trimIndent(),
    )
}

// FeedData only covers the caching pager; this covers both pagers when building feed cards.
private fun hookFeedSections() {
    FeedSectionsBuilderFingerprint.method.addInstructions(
        0,
        """
            invoke-static/range { p2 .. p2 }, $EXTENSION_CLASS->filterElements(Ljava/util/List;)Ljava/util/List;
            move-result-object p2
        """.trimIndent(),
    )
}

private fun hookPostDetailAdLoader() {
    val match = PostDetailAdLoaderFingerprint.instructionMatches.first()
    val reg = match.getInstruction<TwoRegisterInstruction>().registerA
    PostDetailAdLoaderFingerprint.method.addInstructions(
        match.index + 1,
        """
            invoke-static { v$reg }, $EXTENSION_CLASS->skipCommentAds(Z)Z
            move-result v$reg
        """.trimIndent(),
    )
}

private fun hookListingConstructor() {
    ListingConstructorFingerprint.method.addInstructions(
        0,
        """
            invoke-static/range { p1 .. p1 }, $EXTENSION_CLASS->filterLinks(Ljava/util/List;)Ljava/util/List;
            move-result-object p1
        """.trimIndent(),
    )
}
