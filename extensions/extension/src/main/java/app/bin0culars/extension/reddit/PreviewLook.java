package app.bin0culars.extension.reddit;

import app.bin0culars.extension.reddit.settings.BinocularsMods;

final class PreviewLook {

    private static final PreviewLook STOCK = new PreviewLook(
            CornerStylePatch.MODE_DEFAULT,
            -1,
            1f,
            false,
            false,
            false,
            false,
            false,
            0,
            0,
            false,
            0,
            0f,
            0);

    private final int cornerMode;
    final int avatarPercent;
    final float titleFactor;
    final boolean titleBold;
    final boolean tabsFilled;
    final boolean buttonsJoined;
    final boolean buttonsTonal;
    final boolean cards;
    final int cardCornerDp;
    final int cardSpacingDp;
    final boolean stacked;
    final int stackCount;
    final float stackDim;
    final int stackBlurDp;

    private PreviewLook(
            int cornerMode,
            int avatarPercent,
            float titleFactor,
            boolean titleBold,
            boolean tabsFilled,
            boolean buttonsJoined,
            boolean buttonsTonal,
            boolean cards,
            int cardCornerDp,
            int cardSpacingDp,
            boolean stacked,
            int stackCount,
            float stackDim,
            int stackBlurDp) {
        this.cornerMode = cornerMode;
        this.avatarPercent = avatarPercent;
        this.titleFactor = titleFactor;
        this.titleBold = titleBold;
        this.tabsFilled = tabsFilled;
        this.buttonsJoined = buttonsJoined;
        this.buttonsTonal = buttonsTonal;
        this.cards = cards;
        this.cardCornerDp = cardCornerDp;
        this.cardSpacingDp = cardSpacingDp;
        this.stacked = stacked;
        this.stackCount = stackCount;
        this.stackDim = stackDim;
        this.stackBlurDp = stackBlurDp;
    }

    float cornerDp(float dp) {
        return CornerStylePatch.cornerDp(dp, cornerMode);
    }

    static PreviewLook stock() {
        return STOCK;
    }

    static PreviewLook read() {
        int cornerMode = CornerStylePatch.resolveMode();
        int avatarPercent = AvatarShapePatch.resolveCornerPercent();
        float rawTitle = TitleStylePatch.resolveFactor();
        boolean titleActive = rawTitle > 0f;
        float titleFactor = titleActive ? rawTitle : 1f;
        boolean tabsFilled = TabStylePatch.resolveFilled();

        String buttonChoice = JoinedButtonsPatch.resolveChoice();
        boolean buttonsJoined = JoinedButtonsPatch.resolveJoined(buttonChoice);
        boolean buttonsTonal = JoinedButtonsPatch.resolveTonal(buttonChoice);

        boolean cards = BinocularsMods.isEnabled("feed_cards");
        int cardCornerDp = cards
                ? Math.round(CornerStylePatch.cornerDp(BinocularsMods.getInt("feed_cards_corner"), cornerMode))
                : 0;
        int cardSpacingDp = cards ? Math.max(0, BinocularsMods.getInt("feed_cards_spacing")) : 0;

        boolean stacked = cards && BinocularsMods.isEnabled("feed_cards_stacked");
        int stackCount = stacked
                ? Math.max(1, Math.min(5, BinocularsMods.getInt("feed_cards_stack_count")))
                : 0;
        float stackDim = stacked
                ? Math.max(0f, Math.min(1f, BinocularsMods.getInt("feed_cards_stack_dim") / 100f))
                : 0f;
        int stackBlurDp = stacked ? Math.max(0, BinocularsMods.getInt("feed_cards_stack_blur")) : 0;

        return new PreviewLook(
                cornerMode,
                avatarPercent,
                titleFactor,
                titleActive,
                tabsFilled,
                buttonsJoined,
                buttonsTonal,
                cards,
                cardCornerDp,
                cardSpacingDp,
                stacked,
                stackCount,
                stackDim,
                stackBlurDp);
    }
}
