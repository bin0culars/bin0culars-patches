package app.bin0culars.patches.reddit.layout.viewedposts

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.instanceOf

object MarkLinkAsReadFingerprint : Fingerprint(
    returnType = "Ljava/lang/Object;",
    parameters = listOf("Ljava/lang/String;", "Lkotlin/coroutines/jvm/internal/ContinuationImpl;"),
    filters = listOf(
        instanceOf("Lcom/reddit/link/impl/data/repository/RedditLinkRepository\$markLinkAsRead\$1;"),
    ),
)

object MarkLinksAsSeenFingerprint : Fingerprint(
    returnType = "Ljava/lang/Object;",
    parameters = listOf("Ljava/util/List;", "Lkotlin/coroutines/jvm/internal/ContinuationImpl;"),
    filters = listOf(
        instanceOf("Lcom/reddit/link/impl/data/repository/RedditLinkRepository\$markLinksAsSeen\$1;"),
    ),
)
