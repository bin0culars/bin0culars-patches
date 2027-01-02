package app.bin0culars.patches.reddit.layout.feedfollowswipe

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.InstructionLocation.MatchAfterWithin
import app.morphe.patcher.fieldAccess
import app.morphe.patcher.methodCall
import app.morphe.patcher.newInstance
import app.morphe.patcher.string
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode

object FeedStateToStringFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    filters = listOf(
        string("Feed(sections="),
        string(", lastPostIdVisited="),
        fieldAccess(
            opcode = Opcode.IGET_OBJECT,
            definingClass = "this",
            location = MatchAfterWithin(3),
        ),
    ),
)

object RememberPostFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "V",
    parameters = listOf("Ljava/lang/String;"),
    filters = listOf(
        newInstance(type = { FeedStateToStringFingerprint.instructionMatches.last().fieldReference.type }),
        fieldAccess(
            opcode = Opcode.IPUT_OBJECT,
            definingClass = "this",
            type = { FeedStateToStringFingerprint.instructionMatches.last().fieldReference.type },
        ),
    ),
)

object CommitRememberedPostFingerprint : Fingerprint(
    definingClass = "Lcom/reddit/feeds/impl/ui/RedditFeedViewModel\$createFeedViewState\$1\$3\$1;",
    name = "invokeSuspend",
    filters = listOf(
        fieldAccess(
            opcode = Opcode.IGET_OBJECT,
            definingClass = { RememberPostFingerprint.originalClassDef.type },
        ),
        fieldAccess(
            opcode = Opcode.IGET_OBJECT,
            definingClass = { RememberPostFingerprint.originalClassDef.type },
            type = { FeedStateToStringFingerprint.instructionMatches.last().fieldReference.type },
        ),
        methodCall(
            opcode = Opcode.INVOKE_VIRTUAL,
            returnType = "V",
            parameters = listOf("Ljava/lang/Object;"),
        ),
    ),
)

object PostDetailPageToStringFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    filters = listOf(
        string("PostDetailPage(linkId="),
        string(", promoted="),
        fieldAccess(
            opcode = Opcode.IGET_BOOLEAN,
            definingClass = "this",
            location = MatchAfterWithin(3),
        ),
    ),
)
