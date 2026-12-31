package app.bin0culars.patches.reddit.layout.postcardstyle

import app.bin0culars.patches.reddit.layout.glassnav.orThrow
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsChoice
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsGroup.LOOK_POST_CARDS
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsSection.APPEARANCE_POSTS
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsSetting
import app.bin0culars.patches.reddit.misc.settings.addBinocularsModsSetting
import app.bin0culars.patches.reddit.misc.settings.binocularsModsSettingsPatch
import app.bin0culars.patches.reddit.shared.Constants.COMPATIBILITY_REDDIT
import app.bin0culars.patches.reddit.shared.PatchCategory
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.registersUsed
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference

private val CARD_BG_PARAMS = listOf("L", "J", "L")

private data class CardColumnRefs(
    val selfType: String,
    val methodName: String,
    val methodParams: List<String>,
    val sectionsField: FieldReference,
    val sectionType: String,
    val sectionKeyRef: MethodReference,
    val drawSectionRef: MethodReference,
    val composerType: String,
    val testTagRef: MethodReference,
)

private data class CardColumnHooks(
    val hookAIdx: Int,
    val selfReg: Int,
    val flagReg: Int,
    val alphaMoveIdx: Int,
    val modReg: Int,
    val sectionReg: Int,
    val modifierType: String,
    val drawIdx: Int,
    val drawInst: Instruction,
)

@Suppress("unused")
val postCardStylePatch = patch(
    name = "Post card style",
    description = "Adds an option to restyle feed posts: the picture blends into the title and the buttons float over it as glass.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_REDDIT)
    category(PatchCategory.APPEARANCE)
    dependsOn(binocularsModsSettingsPatch)
    extendWith("extensions/extension.mpe")

    var cardRefs: CardColumnRefs? = null

    execute {
        addPostCardStyleSettings()
        val refs = hookCardColumn()
        cardRefs = refs
        hookTestTag(refs.testTagRef)
        hookInsetMedia(refs.sectionType, refs.drawSectionRef)
        hookPostCardBridges(
            refs.selfType,
            refs.sectionsField,
            refs.sectionKeyRef,
            refs.drawSectionRef,
            refs.composerType,
        )
    }

    finalize {
        val refs = cardRefs ?: return@finalize
        // Finalize also runs after Full width feed media, which wraps the YouTube rounding calls.
        hookYoutubeMedia()
        // Finalize runs after Rounded post cards, so we observe the final card colour.
        hookCardColorObserver(refs.selfType, refs.methodName, refs.methodParams)
    }
}

private fun addPostCardStyleSettings() {
    addBinocularsModsSetting(
        BinocularsModsSetting(
            key = "post_card_style",
            section = APPEARANCE_POSTS,
            group = LOOK_POST_CARDS,
            title = "Post card style",
            summary = "How posts with a picture or video look in feeds.",
            aiHint = "Restyle feed posts with a picture or video so the image blends into the title with floating glass buttons",
            choices = listOf(
                BinocularsModsChoice("reddit", "Reddit default"),
                BinocularsModsChoice("fade", "Soft fade"),
                BinocularsModsChoice("match", "Colour match"),
                BinocularsModsChoice("full", "Full picture"),
            ),
            defaultChoice = "reddit",
            restartRequired = true,
        ),
    )
    addBinocularsModsSetting(
        BinocularsModsSetting(
            key = "post_card_glass",
            section = APPEARANCE_POSTS,
            group = LOOK_POST_CARDS,
            title = "Card buttons",
            summary = "Glass for the buttons floating over the picture. Frosted and Colour blur what's behind them on Android 14 and newer.",
            aiHint = "Pick the glass finish for the vote, comment and share buttons floating over post images",
            choices = listOf(
                BinocularsModsChoice("frosted", "Frosted"),
                BinocularsModsChoice("clear", "Clear"),
                BinocularsModsChoice("colour", "Colour"),
            ),
            defaultChoice = "frosted",
            restartRequired = true,
        ),
    )
}

private fun hookCardColumn(): CardColumnRefs {
    val match = FeedPostSectionUnitFingerprint.match()
    val method = match.method
    val selfType = match.classDef.type
    val composerType = method.parameterTypes[7].toString()
    val insts = method.instructions
    val unitStrIdx = match.instructionMatches[0].index

    val testTagRef = findTestTagRef(insts, unitStrIdx)
    val modifierType = testTagRef.parameterTypes[0].toString()
    val hasNextIdx = findFirstIteratorCall(insts, unitStrIdx, "hasNext", "Z")
        .orThrow("Could not find Iterator.hasNext() in FeedPostSection")

    val hookAIdx = (hasNextIdx - 1 downTo 0).firstOrNull { i ->
        val inst = insts[i]
        val ref = (inst as? ReferenceInstruction)?.reference as? FieldReference
        inst.opcode == Opcode.IGET_BOOLEAN && ref?.definingClass == selfType
    }.orThrow("Could not find own-section iget-boolean before Iterator.hasNext()")
    val hookAInst = insts[hookAIdx]
    val sectionsField = findSectionsField(insts, selfType, hookAIdx, hasNextIdx)

    val nextIdx = findFirstIteratorCall(insts, hasNextIdx + 1, "next", "Ljava/lang/Object;")
        .orThrow("Could not find Iterator.next() in FeedPostSection")
    val (sectionReg, sectionType) = findSectionCast(insts, nextIdx)
    val sectionKeyRef = findSectionKeyRef(insts, nextIdx, sectionType)
    val drawIdx = findDrawSectionIdx(insts, hasNextIdx, sectionType, composerType)
    val drawInst = insts[drawIdx]
    val drawRef = (drawInst as ReferenceInstruction).reference as MethodReference

    val alphaMoveIdx = findAlphaModifierIdx(insts, hasNextIdx, drawIdx, modifierType) + 1
    val alphaMoveInst = insts.getOrNull(alphaMoveIdx)
        ?.takeIf { it.opcode == Opcode.MOVE_RESULT_OBJECT }
        .orThrow("Expected move-result-object after alpha modifier call")
    val modReg = (alphaMoveInst as OneRegisterInstruction).registerA

    applyCardColumnHooks(
        method,
        CardColumnHooks(
            hookAIdx = hookAIdx,
            selfReg = (hookAInst as TwoRegisterInstruction).registerB,
            flagReg = (hookAInst as OneRegisterInstruction).registerA,
            alphaMoveIdx = alphaMoveIdx,
            modReg = modReg,
            sectionReg = sectionReg,
            modifierType = modifierType,
            drawIdx = drawIdx,
            drawInst = drawInst,
        ),
    )

    return CardColumnRefs(
        selfType = selfType,
        methodName = method.name,
        methodParams = method.parameterTypes.map { it.toString() },
        sectionsField = sectionsField,
        sectionType = sectionType,
        sectionKeyRef = sectionKeyRef,
        drawSectionRef = drawRef,
        composerType = composerType,
        testTagRef = testTagRef,
    )
}

private fun applyCardColumnHooks(method: MutableMethod, h: CardColumnHooks) {
    if (h.modReg > 15 || h.sectionReg > 15) {
        throw PatchException("Section modifier registers exceed 15: mod=v${h.modReg}, section=v${h.sectionReg}")
    }
    val drawRegs = h.drawInst.registersUsed
    if (drawRegs.size != 4) {
        throw PatchException("Expected 4 registers in section draw call, found ${drawRegs.size}")
    }
    // Apply in descending index order so earlier indices stay valid.
    val drawInvoke = if (h.drawInst is RegisterRangeInstruction) {
        val start = h.drawInst.startRegister
        "invoke-static/range { v$start .. v${start + 3} }, $EXTENSION_CLASS->drawSection(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;I)V"
    } else {
        "invoke-static { v${drawRegs[0]}, v${drawRegs[1]}, v${drawRegs[2]}, v${drawRegs[3]} }, $EXTENSION_CLASS->drawSection(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;I)V"
    }
    method.replaceInstruction(h.drawIdx, drawInvoke)
    method.addInstructions(
        h.alphaMoveIdx + 1,
        """
            invoke-static { v${h.modReg}, v${h.sectionReg} }, $EXTENSION_CLASS->sectionModifier(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;
            move-result-object v${h.modReg}
            check-cast v${h.modReg}, ${h.modifierType}
        """.trimIndent(),
    )
    method.addInstructions(
        h.hookAIdx + 1,
        """
            invoke-static { v${h.selfReg}, v${h.flagReg} }, $EXTENSION_CLASS->beginCard(Ljava/lang/Object;Z)Z
            move-result v${h.flagReg}
        """.trimIndent(),
    )
}

private fun hookTestTag(testTagRef: MethodReference) {
    val owner = mutableClassDefBy(testTagRef.definingClass)
    val targetParams = testTagRef.parameterTypes.map { it.toString() }
    val method = owner.methods.singleOrNull {
        it.name == testTagRef.name &&
            it.returnType == testTagRef.returnType &&
            it.parameterTypes.map { p -> p.toString() } == targetParams
    }.orThrow("Could not find testTag method ${testTagRef.definingClass}->${testTagRef.name}")
    val modifierType = testTagRef.parameterTypes[0].toString()
    method.addInstructions(
        0,
        """
            invoke-static/range { p0 .. p1 }, $EXTENSION_CLASS->tagModifier(Ljava/lang/Object;Ljava/lang/String;)Ljava/lang/Object;
            move-result-object p0
            check-cast p0, $modifierType
        """.trimIndent(),
    )
}

private fun hookCardColorObserver(
    selfType: String,
    methodName: String,
    methodParams: List<String>,
) {
    val owner = mutableClassDefBy(selfType)
    val method = owner.methods.singleOrNull {
        it.name == methodName &&
            it.returnType == "V" &&
            it.parameterTypes.map { p -> p.toString() } == methodParams
    }.orThrow("Could not re-find $selfType->$methodName for card colour observer")
    val insts = method.instructions
    val unitStrIdx = insts.indexOfFirst { inst ->
        ((inst as? ReferenceInstruction)?.reference as? StringReference)?.string == "_unit"
    }
    if (unitStrIdx < 0) {
        throw PatchException("Could not find _unit string in $selfType->$methodName during finalize")
    }
    val bgIdx = (unitStrIdx - 1 downTo 0).firstOrNull { i ->
        val ref = insts[i].staticCallRef()
        ref != null && ref.returnType.startsWith("L") && ref.matchesParams(CARD_BG_PARAMS)
    }.orThrow("Could not find card background call before _unit in $selfType->$methodName")
    val colorLowReg = insts[bgIdx].registersUsed[1]
    method.addInstructions(
        bgIdx,
        "invoke-static/range { v$colorLowReg .. v${colorLowReg + 1} }, $EXTENSION_CLASS->observeCardColor(J)V",
    )
}
