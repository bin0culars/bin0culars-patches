package app.bin0culars.patches.reddit.layout.postpanel

import app.bin0culars.patches.reddit.layout.customfeedsrow.fillBridge
import app.bin0culars.patches.reddit.layout.customfeedsrow.invokeRefOrNull
import app.bin0culars.patches.reddit.layout.customfeedsrow.toSmali
import app.bin0culars.patches.reddit.layout.fullscreenreply.RedditButtonFingerprint
import app.bin0culars.patches.reddit.layout.fullscreenreply.ReplyPreviewFingerprint
import app.bin0culars.patches.reddit.layout.fullscreenreply.fail
import app.bin0culars.patches.reddit.layout.fullscreenreply.findDrawIconRef
import app.bin0culars.patches.reddit.layout.fullscreenreply.findEmptyModifierField
import app.bin0culars.patches.reddit.layout.glassnav.orThrow
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val REFRESH_EXTENSION_CLASS = "Lapp/bin0culars/extension/reddit/PostRefreshButton;"
private const val REFRESH_EVENT_CLASS = "Lcom/reddit/postdetail/refactor/events/PostDetailRefreshEvent;"

internal fun hookPostRefreshButton() {
    val searchMethod = SearchCommentsButtonFingerprint.method
    val igetMatch = PostTopBarActionsFingerprint.instructionMatches[0]
    val ifNezMatch = PostTopBarActionsFingerprint.instructionMatches[1]
    val callMatch = PostTopBarActionsFingerprint.instructionMatches[2]
    val callRef = callMatch.methodReference
    if (callRef.definingClass != searchMethod.definingClass || callRef.name != searchMethod.name) {
        fail(
            "Expected search comments button call ${searchMethod.definingClass}->${searchMethod.name}, " +
                "found ${callRef.definingClass}->${callRef.name}",
        )
    }

    val start = (callMatch.instruction as RegisterRangeInstruction).startRegister
    val onEventReg = start + 2
    val scratchReg = start + 3
    val composerReg = start + 4
    if (composerReg > 15) {
        fail("Post top bar registers out of range: start=v$start")
    }
    val igetDest = (igetMatch.instruction as TwoRegisterInstruction).registerA
    if (igetDest != onEventReg) {
        fail("Expected Function1 IGET_OBJECT destination v$onEventReg, found v$igetDest")
    }

    val actionsMethod = PostTopBarActionsFingerprint.method
    val instructions = actionsMethod.instructions
    val startGroup = instructions.firstNotNullOfOrNull { instr ->
        instr.invokeRefOrNull(Opcode.INVOKE_VIRTUAL, Opcode.INVOKE_VIRTUAL)
            ?.takeIf { it.returnType == "V" && it.parameterTypes.map { p -> p.toString() } == listOf("I") }
    }.orThrow("Could not find Compose startGroup in ${actionsMethod.name}")
    val endGroup = instructions.firstNotNullOfOrNull { instr ->
        instr.invokeRefOrNull(Opcode.INVOKE_VIRTUAL, Opcode.INVOKE_VIRTUAL)
            ?.takeIf {
                it.definingClass == startGroup.definingClass &&
                    it.returnType == "V" &&
                    it.parameterTypes.map { p -> p.toString() } == listOf("Z")
            }
    }.orThrow("Could not find Compose endGroup in ${actionsMethod.name}")

    installRefreshBridges()

    actionsMethod.addInstructions(
        ifNezMatch.index,
        """
            const v$scratchReg, 0x62696e31
            invoke-virtual { v$composerReg, v$scratchReg }, ${startGroup.toSmali()}
            invoke-static { v$composerReg, v$start, v${start + 1}, v$onEventReg }, $REFRESH_EXTENSION_CLASS->draw(Ljava/lang/Object;JLkotlin/jvm/functions/Function1;)V
            const/4 v$scratchReg, 0x0
            invoke-virtual { v$composerReg, v$scratchReg }, ${endGroup.toSmali()}
        """.trimIndent(),
    )
}

private fun installRefreshBridges() {
    val drawIconRef = findDrawIconRef(ReplyPreviewFingerprint.method.instructions)
    val drawIconParams = drawIconRef.parameterTypes.map { it.toString() }
    val buttonRef = RedditButtonFingerprint.method
    val buttonParams = buttonRef.parameterTypes.map { it.toString() }
    val emptyModifierField = findEmptyModifierField(SearchCommentsButtonFingerprint.method.instructions, buttonParams[1])

    fillDrawIconBridge(drawIconRef, drawIconParams[0], drawIconParams[2], drawIconParams[5])
    fillDrawButtonBridge(buttonRef, buttonParams[13], emptyModifierField)
    fillRefreshEventBridge()
}

private fun fillDrawIconBridge(
    drawIconRef: MethodReference,
    iconType: String,
    modifierType: String,
    composerType: String,
) {
    // 0x14 defaults modifier and tint flag so the passed color is applied as-is.
    fillBridge(
        "drawIcon",
        locals = 9,
        smali = """
            check-cast p0, $iconType
            check-cast p4, $composerType
            move-object v0, p0
            move-object v1, p1
            const/4 v2, 0x0
            check-cast v2, $modifierType
            move-wide v3, p2
            const/4 v5, 0x0
            move-object v6, p4
            const/4 v7, 0x0
            const/16 v8, 0x14
            invoke-static/range { v0 .. v8 }, ${drawIconRef.toSmali()}
            return-void
        """,
        extensionClass = REFRESH_EXTENSION_CLASS,
    )
}

private fun fillDrawButtonBridge(
    buttonRef: MethodReference,
    composerType: String,
    emptyModifierField: FieldReference,
) {
    fillBridge(
        "drawButton",
        locals = 17,
        smali = """
            check-cast p0, Lkotlin/jvm/functions/Function0;
            check-cast p1, Lkotlin/jvm/functions/Function2;
            check-cast p2, $composerType
            move-object/from16 v0, p0
            sget-object v1, ${emptyModifierField.toSmali()}
            const/4 v2, 0x0
            move-object/from16 v3, p1
            const/4 v4, 0x0
            const/4 v5, 0x0
            const/4 v6, 0x0
            const/4 v7, 0x0
            const/4 v8, 0x0
            const/4 v9, 0x0
            const/4 v10, 0x0
            const/4 v11, 0x0
            const/4 v12, 0x0
            move-object/from16 v13, p2
            const/4 v14, 0x0
            const/4 v15, 0x0
            const/16 v16, 0x1ff4
            invoke-static/range { v0 .. v16 }, ${buttonRef.toSmali()}
            return-void
        """,
        extensionClass = REFRESH_EXTENSION_CLASS,
    )
}

private fun fillRefreshEventBridge() {
    fillBridge(
        "refreshEvent",
        locals = 1,
        smali = """
            sget-object v0, $REFRESH_EVENT_CLASS->INSTANCE:$REFRESH_EVENT_CLASS
            return-object v0
        """,
        extensionClass = REFRESH_EXTENSION_CLASS,
    )
}
