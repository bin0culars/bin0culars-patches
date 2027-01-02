package app.bin0culars.patches.reddit.misc.autocaptions

import app.bin0culars.patches.reddit.layout.autoscroll.MainActivityResumeFingerprint
import app.bin0culars.patches.reddit.layout.videopip.VideoMediaStateToStringFingerprint
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsChoice
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsGroup.MEDIA_VIDEO
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsSection.MEDIA
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsSetting
import app.bin0culars.patches.reddit.misc.settings.addBinocularsModsSetting
import app.bin0culars.patches.reddit.misc.settings.addBinocularsModsString
import app.bin0culars.patches.reddit.misc.settings.binocularsModsSettingsPatch
import app.bin0culars.patches.reddit.shared.Constants.COMPATIBILITY_REDDIT
import app.bin0culars.patches.reddit.shared.PatchCategory
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceXml
import app.morphe.patcher.util.registersUsed

private const val PERMISSION_AICORE_BIND_SERVICE =
    "com.google.android.apps.aicore.service.BIND_SERVICE"
private const val PACKAGE_AICORE = "com.google.android.aicore"
private const val PACKAGE_TTS = "com.google.android.tts"
private const val ACTION_RECOGNITION_SERVICE = "android.speech.RecognitionService"

private const val LIVE_CAPTIONS_EXTENSION_CLASS = "Lapp/bin0culars/extension/reddit/LiveCaptions;"
private const val LIVE_CAPTIONS_MEDIA_ID_CLASS = "Lapp/bin0culars/extension/reddit/LiveCaptionsMediaId;"
private const val KOTLIN_FUNCTION_INTERFACE = "Lkotlin/Function;"
private const val KOTLIN_FUNCTION_1 = "Lkotlin/jvm/functions/Function1;"

private val AUTO_CAPTIONS_STRINGS = listOf(
    "bin0culars_auto_captions_downloading" to "Downloading the caption model…",
    "bin0culars_auto_captions_nano_unavailable" to
        "Gemini Nano isn't available on this phone. Using Android.",
    "bin0culars_auto_captions_unavailable" to "Captions aren't available on this phone.",
    "bin0culars_auto_captions_button_on" to "Show captions",
    "bin0culars_auto_captions_button_off" to "Hide captions",
)

private val autoCaptionsManifestPatch =
    patch {
        execute {
            resourceXml("AndroidManifest.xml").use { manifest ->
                val hasPermission = manifest.root.children.any {
                    it.tag == "uses-permission" &&
                        it.attribute("android:name") == PERMISSION_AICORE_BIND_SERVICE
                }
                if (!hasPermission) {
                    manifest.root.appendChild("uses-permission") {
                        setAttribute("android:name", PERMISSION_AICORE_BIND_SERVICE)
                    }
                }

                val existingQueries = manifest.root.children.firstOrNull { it.tag == "queries" }
                if (existingQueries == null) {
                    manifest.root.appendChild("queries") {
                        appendChild("package") {
                            setAttribute("android:name", PACKAGE_AICORE)
                        }
                        appendChild("package") {
                            setAttribute("android:name", PACKAGE_TTS)
                        }
                        appendChild("intent") {
                            appendChild("action") {
                                setAttribute("android:name", ACTION_RECOGNITION_SERVICE)
                            }
                        }
                    }
                } else {
                    val hasAiCore = existingQueries.children.any {
                        it.tag == "package" && it.attribute("android:name") == PACKAGE_AICORE
                    }
                    if (!hasAiCore) {
                        existingQueries.appendChild("package") {
                            setAttribute("android:name", PACKAGE_AICORE)
                        }
                    }
                    val hasTts = existingQueries.children.any {
                        it.tag == "package" && it.attribute("android:name") == PACKAGE_TTS
                    }
                    if (!hasTts) {
                        existingQueries.appendChild("package") {
                            setAttribute("android:name", PACKAGE_TTS)
                        }
                    }
                    val hasRecognitionIntent = existingQueries.children.any { query ->
                        query.tag == "intent" && query.children.any {
                            it.tag == "action" &&
                                it.attribute("android:name") == ACTION_RECOGNITION_SERVICE
                        }
                    }
                    if (!hasRecognitionIntent) {
                        existingQueries.appendChild("intent") {
                            appendChild("action") {
                                setAttribute("android:name", ACTION_RECOGNITION_SERVICE)
                            }
                        }
                    }
                }
            }
        }
    }

@Suppress("unused")
val autoCaptionsPatch =
    patch(
        name = "Auto captions",
        description = "Shows captions made on your phone over videos as they play. Turn it on in Settings → bin0culars mods.",
        default = true,
    ) {
        compatibleWith(COMPATIBILITY_REDDIT)
        category(PatchCategory.MEDIA)
        dependsOn(binocularsModsSettingsPatch, autoCaptionsManifestPatch)
        extendWith("extensions/extension.mpe")

        execute {
            addBinocularsModsSetting(
                BinocularsModsSetting(
                    key = "auto_captions",
                    section = MEDIA,
                    group = MEDIA_VIDEO,
                    title = "Auto captions",
                    summary = "Shows captions over videos as they play. Your phone makes them, so the sound isn't sent anywhere. Videos that already have subtitles are skipped. Reddit asks for the microphone permission, but only the video's sound is used.",
                    aiHint = "Subtitles for videos, speech to text, watch without sound, hard of hearing",
                    default = false,
                    restartRequired = false,
                ),
            )
            addBinocularsModsSetting(
                BinocularsModsSetting(
                    key = "auto_captions_engine",
                    section = MEDIA,
                    group = MEDIA_VIDEO,
                    title = "Caption engine",
                    summary = "Android works on most phones and is best for English. Gemini Nano also recognises other languages, on phones that support it.",
                    aiHint = "Choose between Android and Gemini Nano for video captions",
                    parentKey = "auto_captions",
                    choices = listOf(
                        BinocularsModsChoice("android", "Android"),
                        BinocularsModsChoice("nano", "Gemini Nano"),
                    ),
                    defaultChoice = "android",
                    restartRequired = false,
                ),
            )
            addBinocularsModsSetting(
                BinocularsModsSetting(
                    key = "auto_captions_button",
                    section = MEDIA,
                    group = MEDIA_VIDEO,
                    title = "CC button on videos",
                    summary = "Tap CC on a video to hide or show captions.",
                    aiHint = "Show a CC toggle button on videos",
                    parentKey = "auto_captions",
                    default = true,
                    restartRequired = false,
                ),
            )
            for ((name, value) in AUTO_CAPTIONS_STRINGS) {
                addBinocularsModsString(name, value)
            }

            val writeMatch = AudioTrackWriteFingerprint.instructionMatches[1]
            val writeRegs = writeMatch.instruction.registersUsed
            if (writeRegs.size != 4 || writeRegs.any { it > 15 }) {
                throw PatchException("Unexpected AudioTrack.write registers: $writeRegs")
            }
            val regList = writeRegs.joinToString(", ") { "v$it" }
            AudioTrackWriteFingerprint.method.replaceInstruction(
                writeMatch.index,
                "invoke-static { $regList }, $LIVE_CAPTIONS_EXTENSION_CLASS->write(" +
                    "Landroid/media/AudioTrack;Ljava/nio/ByteBuffer;II)I",
            )

            MainActivityResumeFingerprint.method.addInstructions(
                0,
                "invoke-static { p0 }, $LIVE_CAPTIONS_EXTENSION_CLASS->onActivityResumed(Landroid/app/Activity;)V",
            )

            SubtitleViewSetCuesFingerprint.method.addInstructions(
                0,
                "invoke-static { p0, p1 }, $LIVE_CAPTIONS_EXTENSION_CLASS->onRedditCues(Landroid/view/View;Ljava/util/List;)V",
            )

            // Reddit obfuscates kotlin.Function, so our TypeIntrinsics instanceof check fails on its FunctionN classes.
            if (classDefByOrNull(KOTLIN_FUNCTION_1) == null) {
                throw PatchException("Missing $KOTLIN_FUNCTION_1 in target app")
            }
            for (arity in 0..22) {
                val classDef = classDefByOrNull("Lkotlin/jvm/functions/Function$arity;") ?: continue
                val mutableClass = mutableClassDefBy(classDef)
                if (KOTLIN_FUNCTION_INTERFACE !in mutableClass.interfaces) {
                    mutableClass.interfaces.add(KOTLIN_FUNCTION_INTERFACE)
                }
            }

            val videoStateMutable = mutableClassDefBy(VideoMediaStateToStringFingerprint.classDef)
            val stateCtor = videoStateMutable.methods.firstOrNull { method ->
                if (method.name != "<init>") return@firstOrNull false
                val params = method.parameterTypes.map { it.toString() }
                params.size == 4 &&
                    params[0].startsWith("L") &&
                    params[1] == "J" &&
                    params[2] == "Z" &&
                    params[3].startsWith("L")
            } ?: throw PatchException("Missing expected constructor on VideoMediaState class")
            stateCtor.addInstructions(
                0,
                "invoke-static { p1, p5 }, $LIVE_CAPTIONS_MEDIA_ID_CLASS->onVideoState(" +
                    "Ljava/lang/Object;Ljava/lang/Object;)V",
            )
        }
    }
