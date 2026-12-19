package com.mfqm.morefunquicksandmod.block;

/** Standalone behavioral tests for {@link StickyBoardBreakRules}; no Minecraft bootstrap required. */
public final class StickyBoardBreakRulesTest {
    private static int checks;

    public static void main(String[] args) {
        trappedBreakRestrictions();
        coatedBoardToolGate();
        scraperChargeReduction();
        System.out.println("StickyBoardBreakRules: " + checks + " behavioral checks passed");
    }

    private static void trappedBreakRestrictions() {
        // Trapped player cannot break the board trapping them, even with the scraper.
        check(!StickyBoardBreakRules.canBreak(false, true, true, true, false, false),
                "trapped survival player cannot break coated board bare-handed");
        check(!StickyBoardBreakRules.canBreak(false, true, true, true, false, true),
                "trapped survival player cannot bypass trap by mining board even with scraper");

        // Trapped player cannot break the supporting floor directly underneath the trapping board.
        check(!StickyBoardBreakRules.canBreak(false, false, false, false, true, false),
                "trapped survival player cannot mine supporting floor under trapping board");
        check(!StickyBoardBreakRules.canBreak(false, false, false, false, true, true),
                "trapped survival player cannot mine supporting floor even while holding scraper");

        // Creative players retain unrestricted breaking.
        check(StickyBoardBreakRules.canBreak(true, true, true, true, false, false),
                "creative player may break trapping board");
        check(StickyBoardBreakRules.canBreak(true, false, false, false, true, false),
                "creative player may break supporting floor");
    }

    private static void coatedBoardToolGate() {
        // Untrapped player needs scraper for coated boards.
        check(!StickyBoardBreakRules.canBreak(false, true, true, false, false, false),
                "untrapped survival player cannot break coated board without glue scraper");
        check(StickyBoardBreakRules.canBreak(false, true, true, false, false, true),
                "untrapped survival player can break coated board with glue scraper");

        // Empty (depleted) boards remain breakable with or without scraper.
        check(StickyBoardBreakRules.canBreak(false, true, false, false, false, false),
                "empty board can be recovered without scraper");
        check(StickyBoardBreakRules.canBreak(false, true, false, false, false, true),
                "empty board can be recovered with scraper");

        // Ordinary non-trapping blocks remain untouched.
        check(StickyBoardBreakRules.canBreak(false, false, false, false, false, false),
                "ordinary blocks are unaffected");
    }

    private static void scraperChargeReduction() {
        check(StickyBoardBreakRules.chargeAfterScrape(7, false) == 0,
                "untrapped scrape clears full board coating in one use");
        check(StickyBoardBreakRules.chargeAfterScrape(3, false) == 0,
                "untrapped scrape clears partial board coating in one use");
        check(StickyBoardBreakRules.chargeAfterScrape(0, false) == 0,
                "empty board remains zero");

        check(StickyBoardBreakRules.chargeAfterScrape(7, true) == 5,
                "trapped scrape chips 2 charges from full board");
        check(StickyBoardBreakRules.chargeAfterScrape(5, true) == 3,
                "second trapped scrape chips 2 more charges");
        check(StickyBoardBreakRules.chargeAfterScrape(1, true) == 0,
                "final trapped scrape clamps cleanly at zero");
        check(StickyBoardBreakRules.chargeAfterScrape(-5, true) == 0,
                "negative input clamps to zero");
    }

    private static void check(boolean condition, String description) {
        checks++;
        if (!condition) throw new AssertionError(description);
    }
}
