package app.bin0culars.patches.reddit.layout.postcardstyle

import app.bin0culars.patches.reddit.layout.feedcards.BiasVerticalToStringFingerprint
import app.bin0culars.patches.reddit.layout.feedcards.OnPositionedUserFingerprint
import app.bin0culars.patches.reddit.layout.feedcards.PositionInParentFingerprint
import app.bin0culars.patches.reddit.layout.feedcards.WrapContentHeightFingerprint
import app.bin0culars.patches.reddit.layout.feedcards.fillModifierPairBridge
import app.bin0culars.patches.reddit.layout.feedcards.fillRequiredHeightBridge
import app.bin0culars.patches.reddit.layout.feedcards.hookCardShadowBridges
import app.bin0culars.patches.reddit.layout.feedcards.hookFloatStateBridges
import app.bin0culars.patches.reddit.layout.glassnav.LottieDrawFingerprint
import app.bin0culars.patches.reddit.layout.glassnav.fillBridge
import app.bin0culars.patches.reddit.layout.glassnav.findNativeField
import app.bin0culars.patches.reddit.layout.glassnav.findPaddingRef
import app.bin0culars.patches.reddit.layout.glassnav.toSmali
import app.morphe.patcher.patch.classDefBy
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

internal fun hookPostCardBridges(
    selfType: String,
    sectionsField: FieldReference,
    sectionKeyRef: MethodReference,
    drawSectionRef: MethodReference,
    composerType: String,
) {
    hookCardShadowBridges(EXTENSION_CLASS)
    hookFloatStateBridges(EXTENSION_CLASS)
    hookSetNativeCanvasBridge()
    hookModifierBridges()
    hookCoordsBridges()
    hookCardSectionBridges(selfType, sectionsField, sectionKeyRef, drawSectionRef)
    hookThemeBridges(composerType)
    hookUnitBridge()
}

private fun hookSetNativeCanvasBridge() {
    val nativeField = findNativeField(LottieDrawFingerprint.method)
    fillBridge(
        "setNativeCanvas",
        """
            check-cast p0, ${nativeField.definingClass}
            iput-object p1, p0, ${nativeField.toSmali()}
            return-void
        """,
        extensionClass = EXTENSION_CLASS,
    )
}

private fun hookModifierBridges() {
    fillModifierPairBridge(
        "onPositioned",
        OnPositionedUserFingerprint.match().instructionMatches[1].methodReference,
        EXTENSION_CLASS,
    )
    val wrapMatch = WrapContentHeightFingerprint.match()
    val wrapRef = wrapMatch.originalMethod
    fillBridge(
        "wrapContentHeight",
        """
            check-cast p0, ${wrapRef.parameterTypes[0]}
            check-cast p1, ${wrapRef.parameterTypes[1]}
            invoke-static { p0, p1, p2 }, ${wrapRef.toSmali()}
            move-result-object p0
            return-object p0
        """,
        extensionClass = EXTENSION_CLASS,
    )
    val biasVerticalClass = BiasVerticalToStringFingerprint.originalClassDef.type
    fillBridge(
        "newBiasVertical",
        """
            new-instance p1, $biasVerticalClass
            invoke-direct { p1, p0 }, $biasVerticalClass-><init>(F)V
            return-object p1
        """,
        extensionClass = EXTENSION_CLASS,
    )
    fillRequiredHeightBridge(EXTENSION_CLASS, wrapMatch.originalClassDef)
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

private fun hookCoordsBridges() {
    val posMatch = PositionInParentFingerprint.match()
    val posMethod = posMatch.originalMethod
    val parentRef = posMatch.instructionMatches[0].methodReference
    val localPosRef = posMatch.instructionMatches[4].methodReference
    val coordsType = posMethod.parameterTypes[0].toString()
    val coordsClass = classDefBy(coordsType)
    val attachedRef = coordsClass.methods.single { it.parameterTypes.isEmpty() && it.returnType == "Z" }
    val sizeRef = coordsClass.methods.single { it.parameterTypes.isEmpty() && it.returnType == "J" }

    fun fillNoArgInterface(name: String, ref: MethodReference, moveOp: String, retOp: String) {
        fillBridge(
            name,
            """
                check-cast p0, ${ref.definingClass}
                invoke-interface { p0 }, ${ref.toSmali()}
                $moveOp p0
                $retOp p0
            """,
            extensionClass = EXTENSION_CLASS,
        )
    }

    fillNoArgInterface("parentCoords", parentRef, "move-result-object", "return-object")
    fillNoArgInterface("coordsAttached", attachedRef, "move-result", "return")
    fillNoArgInterface("coordsSize", sizeRef, "move-result-wide", "return-wide")
    fillBridge(
        "localPositionOf",
        """
            check-cast p0, ${localPosRef.definingClass}
            check-cast p1, ${localPosRef.parameterTypes[0]}
            invoke-interface { p0, p1, p2, p3 }, ${localPosRef.toSmali()}
            move-result-wide p0
            return-wide p0
        """,
        extensionClass = EXTENSION_CLASS,
    )
    fillBridge(
        "positionInParent",
        """
            check-cast p0, $coordsType
            invoke-static { p0 }, ${posMethod.toSmali()}
            move-result-wide p0
            return-wide p0
        """,
        extensionClass = EXTENSION_CLASS,
    )
}

private fun hookCardSectionBridges(
    selfType: String,
    sectionsField: FieldReference,
    sectionKeyRef: MethodReference,
    drawSectionRef: MethodReference,
) {
    fillBridge(
        "cardSections",
        """
            check-cast p0, $selfType
            iget-object p0, p0, ${sectionsField.toSmali()}
            check-cast p0, Ljava/util/List;
            return-object p0
        """,
        extensionClass = EXTENSION_CLASS,
    )
    fillBridge(
        "sectionKey",
        """
            check-cast p0, ${sectionKeyRef.definingClass}
            invoke-interface { p0 }, ${sectionKeyRef.toSmali()}
            move-result-object p0
            return-object p0
        """,
        extensionClass = EXTENSION_CLASS,
    )
    fillBridge(
        "callSection",
        """
            check-cast p0, ${drawSectionRef.definingClass}
            check-cast p1, ${drawSectionRef.parameterTypes[0]}
            check-cast p2, ${drawSectionRef.parameterTypes[1]}
            invoke-interface { p0, p1, p2, p3 }, ${drawSectionRef.toSmali()}
            return-void
        """,
        extensionClass = EXTENSION_CLASS,
    )
}
