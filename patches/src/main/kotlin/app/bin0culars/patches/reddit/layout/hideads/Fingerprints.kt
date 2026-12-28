package app.bin0culars.patches.reddit.layout.hideads

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.fieldAccess
import app.morphe.patcher.methodCall
import app.morphe.patcher.string
import com.android.tools.smali.dexlib2.Opcode

internal const val EXTENSION_CLASS = "Lapp/bin0culars/extension/reddit/HideAdsPatch;"
internal const val LINK_CLASS = "Lcom/reddit/domain/model/Link;"

internal object FeedDataConstructorFingerprint : Fingerprint(
    name = "<init>",
    returnType = "V",
    parameters = listOf(
        "Ljava/util/List;",
        "Lcom/reddit/feeds/caching/data/DataSourceType;",
        "Ljava/lang/String;",
        "Ljava/lang/Integer;",
        "Ljava/lang/Integer;",
        "Ljava/time/Instant;",
        "Ljava/lang/Long;",
        "Ljava/time/Instant;",
        "L",
        "Lcom/reddit/feeds/data/paging/ChunkLoadingPhase;",
        "Ljava/util/List;",
    ),
)

internal object FeedSectionsBuilderFingerprint : Fingerprint(
    returnType = "Lkotlin/Pair;",
    parameters = listOf(
        "Lcom/reddit/feeds/data/FeedType;",
        "Ljava/util/List;",
        "Ljava/util/List;",
    ),
)

internal object AdElementFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    filters = listOf(string("AdElement(linkId=")),
)

internal object AdPromotedCommunityPostElementFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    filters = listOf(string("AdPromotedCommunityPostElement(linkId=")),
)

internal object SearchAdPostFeedElementFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    filters = listOf(string("SearchAdPostFeedElement(viewState=")),
)

internal object ConversationAdElementFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    filters = listOf(string("ConversationAdElement(id=")),
)

internal object ConversationAdPlaceholderElementFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    filters = listOf(string("ConversationAdPlaceholderElement(id=")),
)

internal object PostDetailAdLoaderFingerprint : Fingerprint(
    filters = listOf(
        fieldAccess(opcode = Opcode.IGET_BOOLEAN),
        methodCall(
            definingClass = "Lcom/reddit/ads/impl/postdetail/RedditPostDetailAdLoader\$loadPostDetailAds\$3;",
            name = "<init>",
        ),
        methodCall(
            definingClass = "Lcom/reddit/ads/impl/postdetail/RedditPostDetailAdLoader\$loadPostDetailAds\$2;",
            name = "<init>",
        ),
    ),
)

internal object ListingConstructorFingerprint : Fingerprint(
    definingClass = "Lcom/reddit/domain/model/listing/Listing;",
    name = "<init>",
    returnType = "V",
    parameters = listOf(
        "Ljava/util/List;",
        "Ljava/lang/String;",
        "Ljava/lang/String;",
        "Ljava/lang/String;",
        "Ljava/lang/String;",
        "Z",
        "Ljava/util/List;",
    ),
)
