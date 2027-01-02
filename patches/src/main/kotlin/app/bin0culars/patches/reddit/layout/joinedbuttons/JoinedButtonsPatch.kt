package app.bin0culars.patches.reddit.layout.joinedbuttons

import app.bin0culars.patches.reddit.layout.cornerstyle.RoundedCornerShapeFourFingerprint
import app.bin0culars.patches.reddit.layout.cornerstyle.RoundedCornerShapeToStringFingerprint
import app.bin0culars.patches.reddit.layout.glassnav.fillBridge
import app.bin0culars.patches.reddit.layout.glassnav.findPaddingRef
import app.bin0culars.patches.reddit.layout.glassnav.invokeToSmali
import app.bin0culars.patches.reddit.layout.glassnav.orThrow
import app.bin0culars.patches.reddit.layout.glassnav.toSmali
import app.bin0culars.patches.reddit.layout.postcardstyle.staticCallRef
import app.bin0culars.patches.reddit.layout.quickbuttons.ActionBarSlotsFingerprint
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
import app.morphe.patcher.util.proxy.mutableTypes.MutableClass
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

@Suppress("unused")
val joinedButtonsPatch =
    patch(
        name = "Joined post buttons",
        description = "Adds an option to group the buttons under posts with small gaps and inner corners. Set it in Settings → bin0culars mods → Appearance → Posts and comments.",
        default = true,
    ) {
        compatibleWith(COMPATIBILITY_REDDIT)
        category(PatchCategory.APPEARANCE)
        dependsOn(binocularsModsSettingsPatch)
        extendWith("extensions/extension.mpe")

        execute {
            val slotsClass = mutableClassDefBy(ActionBarSlotsFingerprint.classDef)
            val shapeType = RoundedCornerShapeToStringFingerprint.originalClassDef.type

            val (voteMethod, voteDrawRef) = findMethodCallingDraw(
                slotsClass,
                VOTE_SIZE_TYPE,
                VOTE_APPEARANCE_TYPE,
                "VoteButtonGroup",
            )
            val (actionMethod, actionDrawRef) = findMethodCallingDraw(
                slotsClass,
                ACTION_SIZE_TYPE,
                ACTION_APPEARANCE_TYPE,
                "ContentActionButton",
            )
            val rowMethod = findRowMethod(slotsClass)

            val actionDrawMethod = resolveDrawMethod(actionDrawRef)
            val voteDrawMethod = resolveVoteDrawMethod(voteDrawRef, shapeType)
            hookRowMethod(slotsClass, rowMethod, voteMethod)
            hookVoteMethod(voteMethod, voteDrawRef)
            hookActionMethod(actionMethod, actionDrawRef)
            hookDrawMethod(actionDrawMethod, shapeType, modifierParam = 1, requireSingle = true)
            hookDrawMethod(voteDrawMethod, shapeType, modifierParam = 2, requireSingle = false)
            hookActionColours(actionDrawMethod)
            hookVoteColours(voteDrawMethod, shapeType)
            hookPaddingBridge()
            hookShapeBridge(shapeType)
        }

        finalize {
            addPostButtonStyleSetting()
        }
    }

private fun addPostButtonStyleSetting() {
    addBinocularsModsSetting(
        BinocularsModsSetting(
            key = "post_button_style",
            section = APPEARANCE_POSTS,
            group = LOOK_POST_CARDS,
            title = "Post button style",
            summary = "How the buttons under posts look. Joined groups them with small gaps. Tonal also fills them with a soft accent colour, including over pictures.",
            aiHint = "Group post action buttons with small gaps and inner corners, optionally with a soft tonal accent fill",
            choices = listOf(
                BinocularsModsChoice("app_default", "Reddit default"),
                BinocularsModsChoice("joined", "Joined"),
                BinocularsModsChoice("joined_tonal", "Joined, tonal"),
            ),
            defaultChoice = "app_default",
        ),
        afterKey = "post_card_glass",
    )
}

private fun hookRowMethod(
    slotsClass: MutableClass,
    rowMethod: MutableMethod,
    voteMethod: MutableMethod,
) {
    val sixIndices = findSixDpConstIndices(rowMethod)
    val voteCallerKeys = findVoteCallerKeys(slotsClass, voteMethod)
    val voteCallIdx = rowMethod.instructions.indices.firstOrNull { i ->
        val ref = rowMethod.instructions[i].staticCallRef()
        ref != null && ref.toSmali() in voteCallerKeys
    }.orThrow("Could not find vote call in row method ${rowMethod.name}")

    // Insert in descending index order so earlier indices stay valid.
    val edits = mutableListOf<Pair<Int, () -> Unit>>()
    edits.add(
        voteCallIdx to {
            rowMethod.insertBeforeInvoke(
                voteCallIdx,
                listOf(
                    "invoke-static/range { p0 .. p0 }, $EXTENSION_CLASS->rowVote(Ljava/lang/Object;)V",
                    "invoke-static/range { p2 .. p5 }, $EXTENSION_CLASS->rowActions(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V",
                ),
            )
        },
    )
    val widthIndices = findWidthCallIndices(rowMethod)
    val firstSixReg = (rowMethod.instructions[sixIndices[0]] as OneRegisterInstruction).registerA
    edits.add(
        (sixIndices[0] + 1) to {
            rowMethod.addInstructions(
                sixIndices[0] + 1,
                """
                    invoke-static/range { v$firstSixReg .. v$firstSixReg }, $EXTENSION_CLASS->gap(F)F
                    move-result v$firstSixReg
                """.trimIndent(),
            )
        },
    )
    for (idx in listOf(widthIndices[2], widthIndices[3])) {
        val inst = rowMethod.instructions[idx]
        val ref = inst.staticCallRef()
            .orThrow("Expected static width call at $idx in ${rowMethod.name}")
        val floatReg = drawArgRegister(inst, ref, 1)
        edits.add(
            idx to {
                rowMethod.insertBeforeInvoke(
                    idx,
                    listOf(
                        "invoke-static/range { v$floatReg .. v$floatReg }, $EXTENSION_CLASS->gap(F)F",
                        "move-result v$floatReg",
                    ),
                )
            },
        )
    }
    edits.sortedByDescending { it.first }.forEach { it.second() }
}

private fun hookVoteMethod(voteMethod: MutableMethod, voteDrawRef: MethodReference) {
    val drawCallIdx = findSingleCallIndex(voteMethod, voteDrawRef)
    val modReg = drawArgRegister(voteMethod.instructions[drawCallIdx], voteDrawRef, 2)
    voteMethod.insertBeforeInvoke(
        drawCallIdx,
        listOf("invoke-static/range { v$modReg .. v$modReg }, $EXTENSION_CLASS->bind(Ljava/lang/Object;)V"),
    )
    voteMethod.addInstructions(
        0,
        "invoke-static/range { p0 .. p0 }, $EXTENSION_CLASS->enter(Ljava/lang/Object;)V",
    )
}

private fun hookActionMethod(actionMethod: MutableMethod, actionDrawRef: MethodReference) {
    val drawCallIdx = findSingleCallIndex(actionMethod, actionDrawRef)
    val modReg = drawArgRegister(actionMethod.instructions[drawCallIdx], actionDrawRef, 1)
    val modifierType = actionDrawRef.parameterTypes[1].toString()
    actionMethod.insertBeforeInvoke(
        drawCallIdx,
        listOf("invoke-static/range { v$modReg .. v$modReg }, $EXTENSION_CLASS->bind(Ljava/lang/Object;)V"),
    )
    actionMethod.addInstructions(
        0,
        """
            invoke-static/range { p0 .. p0 }, $EXTENSION_CLASS->enter(Ljava/lang/Object;)V
            invoke-static/range { p4 .. p4 }, $EXTENSION_CLASS->outerModifier(Ljava/lang/Object;)Ljava/lang/Object;
            move-result-object p4
            check-cast p4, $modifierType
        """.trimIndent(),
    )
}

private fun hookDrawMethod(
    drawMethod: MutableMethod,
    shapeType: String,
    modifierParam: Int,
    requireSingle: Boolean,
) {
    val insts = drawMethod.instructions
    val sgetIndices = insts.indices.filter { i ->
        val inst = insts[i]
        inst.opcode == Opcode.SGET_OBJECT &&
            ((inst as? ReferenceInstruction)?.reference as? FieldReference)?.type == shapeType
    }
    val sgetIdx = if (requireSingle) {
        sgetIndices.singleOrNull()
            .orThrow("Expected 1 RoundedCornerShape sget-object in ${drawMethod.definingClass}->${drawMethod.name}, found ${sgetIndices.size}")
    } else {
        sgetIndices.firstOrNull()
            .orThrow("Could not find RoundedCornerShape sget-object in ${drawMethod.definingClass}->${drawMethod.name}")
    }
    val reg = (insts[sgetIdx] as OneRegisterInstruction).registerA
    drawMethod.addInstructions(
        sgetIdx + 1,
        """
            invoke-static/range { v$reg .. v$reg }, $EXTENSION_CLASS->shape(Ljava/lang/Object;)Ljava/lang/Object;
            move-result-object v$reg
            check-cast v$reg, $shapeType
        """.trimIndent(),
    )
    drawMethod.addInstructions(
        0,
        "invoke-static/range { p$modifierParam .. p$modifierParam }, $EXTENSION_CLASS->beginDraw(Ljava/lang/Object;)V",
    )
}

internal fun MutableMethod.insertBeforeInvoke(index: Int, hookLines: List<String>) {
    if (hookLines.isEmpty()) {
        throw PatchException("No hook instructions for index $index in $name")
    }
    val inst = instructions[index]
    val ref = (inst as? ReferenceInstruction)?.reference as? MethodReference
        ?: throw PatchException("Expected method invoke at $index in $name")
    val origSmali = invokeToSmali(inst, ref)
    // replaceInstruction keeps branch labels targeting index on the first hook line.
    replaceInstruction(index, hookLines.first())
    addInstructions(index + 1, (hookLines.drop(1) + origSmali).joinToString("\n"))
}

private fun hookPaddingBridge() {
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

private fun hookShapeBridge(shapeType: String) {
    val fourFactory = RoundedCornerShapeFourFingerprint(shapeType).method
    fillBridge(
        "roundedCornerShape",
        """
            invoke-static/range { p0 .. p3 }, ${fourFactory.toSmali()}
            move-result-object p0
            return-object p0
        """,
        extensionClass = EXTENSION_CLASS,
    )
}
