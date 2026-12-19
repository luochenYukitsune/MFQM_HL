package com.mfqm.morefunquicksandmod.block;

/**
 * Pure break-permission and scraper-action rules for sticky boards;
 * contains no Minecraft or loader dependencies.
 */
public final class StickyBoardBreakRules {
    /** Charge removed per right-click scrape while standing trapped on the board. */
    public static final int TRAPPED_SCRAPE_CHARGE_REDUCTION = 2;
    /** Cooldown in ticks between trapped right-click scrapes. */
    public static final int TRAPPED_SCRAPE_COOLDOWN_TICKS = 20;
    /** Cooldown in ticks after scraping sole residue clean. */
    public static final int SOLE_SCRAPE_COOLDOWN_TICKS = 15;

    private StickyBoardBreakRules() {}

    /**
     * Determines whether breaking the target block should be allowed.
     *
     * @param isCreative            creative players bypass survival restrictions
     * @param targetIsBoard         whether the block being mined is a sticky board
     * @param targetBoardCoated     whether that sticky board currently has charge > 0
     * @param targetIsTrappedBoard  whether the player is currently trapped by this board
     * @param targetIsTrappedFloor  whether the block directly supports a board trapping this player
     * @param holdingScraper        whether the player holds the dedicated glue scraper tool
     */
    public static boolean canBreak(
            boolean isCreative,
            boolean targetIsBoard,
            boolean targetBoardCoated,
            boolean targetIsTrappedBoard,
            boolean targetIsTrappedFloor,
            boolean holdingScraper) {
        if (isCreative) return true;
        if (targetIsTrappedBoard || targetIsTrappedFloor) {
            return false;
        }
        if (targetIsBoard && targetBoardCoated) {
            return holdingScraper;
        }
        return true;
    }

    /**
     * Computes remaining board charge after applying the glue scraper right-click action.
     * Untrapped players scrape the whole coating off cleanly in one action; trapped players
     * chip away at the coating incrementally so the trap retains real restraint pressure.
     */
    public static int chargeAfterScrape(int currentCharge, boolean playerTrappedOnThisBoard) {
        int clamped = Math.max(0, Math.min(7, currentCharge));
        if (clamped == 0) return 0;
        if (!playerTrappedOnThisBoard) return 0;
        return Math.max(0, clamped - TRAPPED_SCRAPE_CHARGE_REDUCTION);
    }
}
