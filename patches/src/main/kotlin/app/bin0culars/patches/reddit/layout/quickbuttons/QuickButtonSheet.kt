package app.bin0culars.patches.reddit.layout.quickbuttons

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.classDefBy
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

internal fun hideShareSheet(
    eventHandlerType: String,
    shareActionHandlerFieldName: String,
    launchMethod: MutableMethod,
) {
    hideSheetContent()
    val scopeType = keepDownloadAfterClosing(launchMethod)
    fillScopeBridges(eventHandlerType, shareActionHandlerFieldName, launchMethod.definingClass, scopeType)
}

private fun hideSheetContent() {
    val contentMethod = BottomSheetContentFingerprint.method
    contentMethod.addInstructionsWithLabels(
        0,
        """
            invoke-static/range { p0 .. p0 }, $EXTENSION_CLASS->hideSheetContent(Ljava/lang/Object;)Z
            move-result v0
            if-eqz v0, :show
            return-void
        """,
        ExternalLabel("show", contentMethod.instructions.first()),
    )

    val actionSheetVmMethod = ActionSheetViewModelFingerprint.method
    val stateGetterMethod = CompositionViewModelStateFingerprint.method
    fillBridge(
        "startSheet",
        locals = 0,
        """
            check-cast p0, Lcom/reddit/sharing/actions/ActionSheet;
            invoke-virtual { p0 }, ${actionSheetVmMethod.definingClass}->${actionSheetVmMethod.name}()${actionSheetVmMethod.returnType}
            move-result-object p0
            invoke-virtual { p0 }, ${stateGetterMethod.definingClass}->${stateGetterMethod.name}()${stateGetterMethod.returnType}
            return-void
        """,
    )

    val closeMethod = CloseBottomSheetFingerprint.method
    fillBridge(
        "closeSheet",
        locals = 0,
        """
            check-cast p0, Lcom/reddit/screen/ComposeBottomSheetScreen;
            invoke-virtual { p0 }, ${closeMethod.definingClass}->${closeMethod.name}()V
            return-void
        """,
    )

    fillBridge(
        "isShareSheet",
        locals = 0,
        """
            instance-of p0, p0, Lcom/reddit/sharing/actions/ActionSheet;
            return p0
        """,
    )
}

private fun keepDownloadAfterClosing(launchMethod: MutableMethod): String {
    val launchInstrs = launchMethod.instructions
    val launchScopeIndex = launchInstrs.indexOfFirst { inst ->
        if (inst.opcode != Opcode.INVOKE_STATIC && inst.opcode != Opcode.INVOKE_STATIC_RANGE) {
            return@indexOfFirst false
        }
        val ref = (inst as? ReferenceInstruction)?.reference as? MethodReference ?: return@indexOfFirst false
        ref.parameterTypes.size >= 2 &&
            ref.parameterTypes[0].toString().startsWith("L") &&
            ref.parameterTypes.any { it.toString() == "Lkotlin/coroutines/CoroutineContext;" }
    }
    if (launchScopeIndex < 0) {
        throw PatchException("Could not find coroutine launch in ${launchMethod.definingClass}->${launchMethod.name}")
    }
    val launchScopeInst = launchInstrs[launchScopeIndex]
    val launchScopeRef = (launchScopeInst as ReferenceInstruction).reference as MethodReference
    val scopeType = launchScopeRef.parameterTypes[0].toString()
    val scopeReg = when (launchScopeInst) {
        is FiveRegisterInstruction -> launchScopeInst.registerC
        is RegisterRangeInstruction -> launchScopeInst.startRegister
        else -> throw PatchException("Unexpected coroutine launch instruction: ${launchScopeInst.opcode}")
    }
    launchMethod.addInstructions(
        launchScopeIndex,
        """
            invoke-static/range { v$scopeReg .. v$scopeReg }, $EXTENSION_CLASS->downloadScope(Ljava/lang/Object;)Ljava/lang/Object;
            move-result-object v$scopeReg
            check-cast v$scopeReg, $scopeType
        """,
    )
    return scopeType
}

private fun fillScopeBridges(
    eventHandlerType: String,
    shareActionHandlerFieldName: String,
    shareActionHandlerType: String,
    scopeType: String,
) {
    val distinctScopeFields = classDefBy(shareActionHandlerType).methods
        .filter { it.name == "<init>" }
        .flatMap { ctor ->
            ctor.implementation?.instructions?.mapNotNull { inst ->
                if (inst.opcode != Opcode.IPUT_OBJECT) return@mapNotNull null
                val ref = (inst as? ReferenceInstruction)?.reference as? FieldReference ?: return@mapNotNull null
                ref.takeIf { it.definingClass == shareActionHandlerType && it.type == scopeType }
            } ?: emptyList()
        }
        .distinctBy { it.name }
    if (distinctScopeFields.size != 2) {
        throw PatchException(
            "Expected 2 scope fields of type $scopeType in $shareActionHandlerType, found ${distinctScopeFields.size}",
        )
    }
    val (sheetScope, sessionScope) = distinctScopeFields
    fillScopeBridge("sheetScope", eventHandlerType, shareActionHandlerFieldName, shareActionHandlerType, sheetScope)
    fillScopeBridge("sessionScope", eventHandlerType, shareActionHandlerFieldName, shareActionHandlerType, sessionScope)
}

private fun fillScopeBridge(
    name: String,
    eventHandlerType: String,
    shareActionHandlerFieldName: String,
    shareActionHandlerType: String,
    field: FieldReference,
) {
    fillBridge(
        name,
        locals = 0,
        """
            if-eqz p0, :null
            check-cast p0, $eventHandlerType
            iget-object p0, p0, $eventHandlerType->$shareActionHandlerFieldName:$shareActionHandlerType
            if-eqz p0, :null
            iget-object p0, p0, $shareActionHandlerType->${field.name}:${field.type}
            return-object p0
            :null
            const/4 p0, 0x0
            return-object p0
        """,
    )
}
