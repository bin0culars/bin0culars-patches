package app.bin0culars.patches.reddit.misc.autocaptions

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.methodCall

object AudioTrackWriteFingerprint : Fingerprint(
    returnType = "Z",
    filters = listOf(
        methodCall(
            definingClass = "Landroid/media/AudioTrack;",
            name = "write",
            parameters = listOf("Ljava/nio/ByteBuffer;", "I", "I", "J"),
        ),
        methodCall(
            definingClass = "Landroid/media/AudioTrack;",
            name = "write",
            parameters = listOf("Ljava/nio/ByteBuffer;", "I", "I"),
        ),
    ),
)

object SubtitleViewSetCuesFingerprint : Fingerprint(
    name = "setCues",
    returnType = "V",
    parameters = listOf("Ljava/util/List;"),
)
