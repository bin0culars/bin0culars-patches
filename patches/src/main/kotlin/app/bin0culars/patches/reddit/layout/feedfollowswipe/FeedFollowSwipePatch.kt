package app.bin0culars.patches.reddit.layout.feedfollowswipe

import app.bin0culars.patches.reddit.layout.volumekeynav.POST_DETAIL_PAGER_SCREEN_CLASS
import app.bin0culars.patches.reddit.layout.volumekeynav.PagerPageSelectedFingerprint
import app.bin0culars.patches.reddit.layout.volumekeynav.fillBridge
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsGroup.FEED_REFRESH
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsSection
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsSetting
import app.bin0culars.patches.reddit.misc.settings.addBinocularsModsSetting
import app.bin0culars.patches.reddit.misc.settings.binocularsModsSettingsPatch
import app.bin0culars.patches.reddit.shared.Constants.COMPATIBILITY_REDDIT
import app.bin0culars.patches.reddit.shared.PatchCategory
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.classDefBy
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.p0Register
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val EXTENSION_CLASS = "Lapp/bin0culars/extension/reddit/FeedFollowSwipePatch;"
private const val BUNDLE_CLASS = "Landroid/os/Bundle;"

private data class PageSelectedHook(
    val insertIndex: Int,
    val screenReg: Int,
    val pageReg: Int,
    val idReg: Int,
)

private fun findSuperInitIndex(pagerInit: Method, pagerSuperClass: String): Int {
    val instructions = pagerInit.implementation?.instructions?.toList()
        ?: throw PatchException("Missing implementation for $POST_DETAIL_PAGER_SCREEN_CLASS.<init>")
    val index = instructions.indexOfFirst { instr ->
        (instr.opcode == Opcode.INVOKE_DIRECT || instr.opcode == Opcode.INVOKE_DIRECT_RANGE) &&
            ((instr as? ReferenceInstruction)?.reference as? MethodReference)?.let { ref ->
                ref.definingClass == pagerSuperClass &&
                    ref.name == "<init>" &&
                    ref.returnType == "V" &&
                    ref.parameterTypes.map { it.toString() } == listOf(BUNDLE_CLASS)
            } == true
    }
    if (index == -1) {
        throw PatchException(
            "Could not find super <init>($BUNDLE_CLASS)V call in $POST_DETAIL_PAGER_SCREEN_CLASS.<init>",
        )
    }
    return index
}

private fun Instruction.isIputOn(p0: Int, fieldType: String): Boolean {
    val twoReg = this as? TwoRegisterInstruction
    val ref = (this as? ReferenceInstruction)?.reference as? FieldReference
    return opcode == Opcode.IPUT_OBJECT &&
        twoReg?.registerB == p0 &&
        ref?.definingClass == POST_DETAIL_PAGER_SCREEN_CLASS &&
        ref.type == fieldType
}

private fun checkHookRegisters(methodName: String, screenReg: Int, pageReg: Int, idReg: Int) {
    if (screenReg >= 16 || pageReg >= 16 || idReg >= 16) {
        throw PatchException(
            "Registers out of range in $methodName: screen=v$screenReg, page=v$pageReg, id=v$idReg",
        )
    }
}

private fun findIputIndex(instructions: List<Instruction>, from: Int, p0: Int, fieldType: String): Int =
    (from until instructions.size)
        .firstOrNull { instructions[it].isIputOn(p0, fieldType) }
        ?: throw PatchException("Could not find $fieldType iput-object on p0 in $POST_DETAIL_PAGER_SCREEN_CLASS")

private fun findPageSelectedHook(pageSelected: Method, pageClass: String): PageSelectedHook {
    val p0 = pageSelected.p0Register
    val instructions = pageSelected.implementation?.instructions?.toList()
        ?: throw PatchException("Missing implementation for ${pageSelected.name}")
    val idIputIndex = findIputIndex(instructions, from = 0, p0 = p0, fieldType = "Ljava/lang/String;")
    val pageIputIndex = findIputIndex(instructions, from = idIputIndex + 1, p0 = p0, fieldType = pageClass)
    val idIput = instructions[idIputIndex] as TwoRegisterInstruction
    val pageIput = instructions[pageIputIndex] as TwoRegisterInstruction
    val screenReg = idIput.registerB
    val idReg = idIput.registerA
    val pageReg = pageIput.registerA
    checkHookRegisters(pageSelected.name, screenReg, pageReg, idReg)
    return PageSelectedHook(idIputIndex + 1, screenReg, pageReg, idReg)
}

@Suppress("unused")
val feedFollowSwipePatch = patch(
    name = "Feed follows swiped posts",
    description = "After swiping through posts, closing the post takes you to the last one you viewed in the feed. Change it in Settings → bin0culars mods.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_REDDIT)
    category(PatchCategory.FEED)
    dependsOn(binocularsModsSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        val rememberPostOriginal = RememberPostFingerprint.originalMethod
        val providerClass = rememberPostOriginal.definingClass
        val rememberPostRef = "$providerClass->${rememberPostOriginal.name}(Ljava/lang/String;)V"

        val commitMatches = CommitRememberedPostFingerprint.instructionMatches
        val flowFieldRef = commitMatches[0].fieldReference
        val valueFieldRef = commitMatches[1].fieldReference
        val emitMethodRef = commitMatches[2].methodReference

        val promotedFieldRef = PostDetailPageToStringFingerprint.instructionMatches.last().fieldReference
        val pageClass = promotedFieldRef.definingClass

        val pagerClassDef = classDefBy(POST_DETAIL_PAGER_SCREEN_CLASS)
        val pagerSuperClass = pagerClassDef.superclass
            ?: throw PatchException("Missing superclass for $POST_DETAIL_PAGER_SCREEN_CLASS")
        val pagerInitOriginal = pagerClassDef.methods.firstOrNull { method ->
            method.name == "<init>" &&
                method.parameterTypes.map { it.toString() } == listOf(BUNDLE_CLASS) &&
                method.implementation != null
        } ?: throw PatchException("Could not find <init>($BUNDLE_CLASS)V in $POST_DETAIL_PAGER_SCREEN_CLASS")
        val superInitIndex = findSuperInitIndex(pagerInitOriginal, pagerSuperClass)

        val pageSelectedHook = findPageSelectedHook(PagerPageSelectedFingerprint.originalMethod, pageClass)

        val rememberInvoke = if (rememberPostOriginal.p0Register < 15) {
            "invoke-static { p0, p1 }, $EXTENSION_CLASS->onPostRemembered(Ljava/lang/Object;Ljava/lang/String;)V"
        } else {
            "invoke-static/range { p0 .. p1 }, $EXTENSION_CLASS->onPostRemembered(Ljava/lang/Object;Ljava/lang/String;)V"
        }
        val pagerCreatedInvoke = if (pagerInitOriginal.p0Register < 15) {
            "invoke-static { p0, p1 }, $EXTENSION_CLASS->onPagerCreated(Ljava/lang/Object;$BUNDLE_CLASS)V"
        } else {
            "invoke-static/range { p0 .. p1 }, $EXTENSION_CLASS->onPagerCreated(Ljava/lang/Object;$BUNDLE_CLASS)V"
        }
        val pageSelectedInvoke =
            "invoke-static { v${pageSelectedHook.screenReg}, v${pageSelectedHook.pageReg}, v${pageSelectedHook.idReg} }, " +
                "$EXTENSION_CLASS->onPageSelected(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/String;)V"

        addBinocularsModsSetting(
            BinocularsModsSetting(
                key = "feed_follows_swipe",
                section = BinocularsModsSection.FEED,
                group = FEED_REFRESH,
                title = "Feed follows swiped posts",
                summary = "When you swipe from post to post and then go back, the feed is at the last post you viewed instead of the first one you opened.",
                aiHint = "Return to where sideways browsing ended rather than the original tapped item",
                default = true,
            ),
        )

        RememberPostFingerprint.method.addInstructions(0, rememberInvoke)

        val pagerInitMutable = mutableClassDefBy(POST_DETAIL_PAGER_SCREEN_CLASS).methods.first { method ->
            method.name == "<init>" && method.parameterTypes.map { it.toString() } == listOf(BUNDLE_CLASS)
        }
        pagerInitMutable.addInstructions(superInitIndex + 1, pagerCreatedInvoke)

        PagerPageSelectedFingerprint.method.addInstructions(pageSelectedHook.insertIndex, pageSelectedInvoke)

        fillBridge(
            "rememberPost",
            locals = 0,
            smali = """
                check-cast p0, $providerClass
                invoke-virtual { p0, p1 }, $rememberPostRef
                return-void
            """,
            extensionClass = EXTENSION_CLASS,
        )

        fillBridge(
            "applyRememberedPost",
            locals = 1,
            smali = """
                check-cast p0, $providerClass
                iget-object v0, p0, $flowFieldRef
                iget-object p0, p0, $valueFieldRef
                invoke-virtual { v0, p0 }, $emitMethodRef
                return-void
            """,
            extensionClass = EXTENSION_CLASS,
        )

        fillBridge(
            "isPromoted",
            locals = 0,
            smali = """
                check-cast p0, $pageClass
                iget-boolean p0, p0, $promotedFieldRef
                return p0
            """,
            extensionClass = EXTENSION_CLASS,
        )
    }
}
