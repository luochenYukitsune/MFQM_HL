package com.mfqm.morefunquicksandmod.client;

/** Pure Java behavioral checks for {@link StrugglePrompt} (dynamic key labels, contexts, fade, pulse). */
public final class StrugglePromptTest {
    private static int checks;

    public static void main(String[] args) {
        testCategorySelection();
        testDynamicKeyLabelNeverHardcoded();
        testFadeInDelayAndFadeOut();
        testToggleOffResetsImmediately();
        testPressPulseAndAccentBlend();
        System.out.println("StrugglePrompt: " + checks + " behavioral checks passed");
    }

    private static void testCategorySelection() {
        require(StrugglePrompt.selectKind(null) == StrugglePrompt.Kind.NONE, "null input hides prompt");
        require(StrugglePrompt.selectKind(new StrugglePrompt.Input(
                false, true, "glue", "glue", false, false, 300, true, true)) == StrugglePrompt.Kind.NONE,
                "disabled hint config suppresses prompt");
        require(StrugglePrompt.selectKind(new StrugglePrompt.Input(
                true, false, "glue", "glue", false, false, 300, true, true)) == StrugglePrompt.Kind.NONE,
                "untrapped player gets no prompt");

        require(StrugglePrompt.selectKind(new StrugglePrompt.Input(
                true, true, "", "sticky_board", true, false, 300, true, true)) == StrugglePrompt.Kind.STICKY_BOARD,
                "sticky board chooses sticky board prompt");
        require(StrugglePrompt.selectKind(new StrugglePrompt.Input(
                true, true, "", "sticky_board", false, false, 300, true, true)) == StrugglePrompt.Kind.STICKY_BOARD,
                "sticky board adhesive tether chooses sticky board prompt");
        require(StrugglePrompt.selectKind(new StrugglePrompt.Input(
                true, true, "glue", "", false, false, 300, true, true)) == StrugglePrompt.Kind.GLUE,
                "glue pool chooses glue prompt");
        require(StrugglePrompt.selectKind(new StrugglePrompt.Input(
                true, true, "red_glue", "", false, false, 300, true, true)) == StrugglePrompt.Kind.GLUE,
                "colored glue chooses glue prompt");
        require(StrugglePrompt.selectKind(new StrugglePrompt.Input(
                true, true, "dense_web", "", false, false, 300, true, true)) == StrugglePrompt.Kind.DENSE_WEB,
                "dense web chooses web prompt");
        require(StrugglePrompt.selectKind(new StrugglePrompt.Input(
                true, true, "quicksand", "", false, false, 300, true, true)) == StrugglePrompt.Kind.GENERAL,
                "quicksand chooses general trapped prompt");
        require(StrugglePrompt.selectKind(new StrugglePrompt.Input(
                true, true, "mud", "", false, false, 300, true, true)) == StrugglePrompt.Kind.GENERAL,
                "mud chooses general trapped prompt");
        require(StrugglePrompt.selectKind(new StrugglePrompt.Input(
                true, true, "glue", "", false, true, 300, true, true)) == StrugglePrompt.Kind.URGENT_SUBMERGED,
                "covered eyes escalates to urgent submerged prompt");
        require(StrugglePrompt.selectKind(new StrugglePrompt.Input(
                true, true, "mud", "", false, false, 90, true, true)) == StrugglePrompt.Kind.URGENT_SUBMERGED,
                "low air escalates to urgent submerged prompt");
        require(StrugglePrompt.selectKind(new StrugglePrompt.Input(
                true, true, "glue", "", false, false, 300, true, false)) == StrugglePrompt.Kind.UNBOUND_KEY,
                "unbound dedicated key chooses unbound guidance prompt");
        require(StrugglePrompt.selectKind(new StrugglePrompt.Input(
                true, true, "sticky_board", "sticky_board", true, false, 300, false, true)) == StrugglePrompt.Kind.JUMP_FALLBACK,
                "disabled dedicated key falls back to jump key prompt");

        for (StrugglePrompt.Kind kind : StrugglePrompt.Kind.values()) {
            if (kind == StrugglePrompt.Kind.NONE) {
                require(kind.translationKey().isEmpty(), "NONE has empty translation key");
            } else {
                require(kind.translationKey().startsWith("hud.mfqm.struggle_prompt."),
                        "active prompt uses hud.mfqm.struggle_prompt.* key: " + kind);
            }
        }
    }

    private static void testDynamicKeyLabelNeverHardcoded() {
        String[] customKeys = {"G", "V", "CTRL + F", "SHIFT + G", "Mouse Button 4", "空格"};
        for (String bound : customKeys) {
            for (StrugglePrompt.Kind kind : StrugglePrompt.Kind.values()) {
                if (kind == StrugglePrompt.Kind.NONE) {
                    require(StrugglePrompt.resolveKeyLabel(kind, bound, "Space").isEmpty(), "NONE yields empty label");
                } else if (kind.usesDedicatedKey()) {
                    require(bound.equals(StrugglePrompt.resolveKeyLabel(kind, bound, "Space")),
                            "dedicated prompt dynamically reflects rebound key " + bound + " for " + kind);
                } else {
                    require("Space".equals(StrugglePrompt.resolveKeyLabel(kind, bound, "Space")),
                            "fallback/unbound prompt dynamically reflects live jump key for " + kind);
                }
            }
        }
    }

    private static void testFadeInDelayAndFadeOut() {
        StrugglePrompt.Tracker tracker = new StrugglePrompt.Tracker();
        StrugglePrompt.Input trapped = new StrugglePrompt.Input(
                true, true, "sticky_board", "sticky_board", true, false, 300, true, true);
        StrugglePrompt.Input free = new StrugglePrompt.Input(
                true, false, "", "", false, false, 300, true, true);

        // Brief 1..3 tick edge touches stay hidden (anti-flicker delay).
        for (int i = 0; i < StrugglePrompt.FADE_IN_DELAY_TICKS - 1; i++) {
            tracker.tick(trapped);
            require(!tracker.snapshot(100 + i, Long.MIN_VALUE, 1.0).visible(),
                    "prompt does not flicker on brief contact tick " + i);
        }
        // Tick 4 begins smooth fade-in and reaches full alpha.
        double prev = 0.0;
        for (int i = 0; i < 10; i++) {
            tracker.tick(trapped);
            double a = tracker.alpha();
            require(a >= prev && a <= 1.0, "alpha monotonically rises during fade-in");
            prev = a;
        }
        require(Math.abs(tracker.alpha() - 1.0) < 1.0e-6, "prompt reaches full visibility");
        require(tracker.snapshot(120, Long.MIN_VALUE, 0.5).kind() == StrugglePrompt.Kind.STICKY_BOARD,
                "active kind preserved while trapped");

        // Releasing fades smoothly down to 0 while keeping last kind visible until fully faded.
        prev = tracker.alpha();
        for (int i = 0; i < 10; i++) {
            tracker.tick(free);
            double a = tracker.alpha();
            require(a <= prev && a >= 0.0, "alpha monotonically falls during fade-out");
            if (a > 0.05) {
                require(tracker.displayKind() == StrugglePrompt.Kind.STICKY_BOARD,
                        "display kind retained through smooth fade-out");
            }
            prev = a;
        }
        require(!tracker.snapshot(140, Long.MIN_VALUE, 1.0).visible(), "prompt hidden after fade-out");
        require(tracker.displayKind() == StrugglePrompt.Kind.NONE, "display kind clears once fully faded");
    }

    private static void testToggleOffResetsImmediately() {
        StrugglePrompt.Tracker tracker = new StrugglePrompt.Tracker();
        StrugglePrompt.Input trapped = new StrugglePrompt.Input(
                true, true, "glue", "", false, false, 300, true, true);
        for (int i = 0; i < 12; i++) tracker.tick(trapped);
        require(tracker.snapshot(50, Long.MIN_VALUE, 1.0).visible(), "visible before disabling hint");

        tracker.tick(new StrugglePrompt.Input(false, true, "glue", "", false, false, 300, true, true));
        require(!tracker.snapshot(51, Long.MIN_VALUE, 1.0).visible(), "disabling struggleHint hides prompt immediately");
        require(tracker.trappedTicks() == 0 && tracker.alpha() == 0.0, "disabled hint resets tracker cleanly");
    }

    private static void testPressPulseAndAccentBlend() {
        require(StrugglePrompt.pulseStrength(100, Long.MIN_VALUE, 0.5) == 0.0, "sentinel tick produces zero pulse");
        require(StrugglePrompt.pulseStrength(95, 100, 0.5) == 0.0, "clock rollback produces zero pulse");
        double p0 = StrugglePrompt.pulseStrength(100, 100, 0.0);
        double pMid = StrugglePrompt.pulseStrength(104, 100, 0.5);
        double pEnd = StrugglePrompt.pulseStrength(110, 100, 0.0);
        require(Math.abs(p0 - 1.0) < 1.0e-6, "pulse peaks at 1.0 on accepted struggle tick");
        require(pMid > 0.0 && pMid < p0, "pulse decays smoothly mid-window");
        require(pEnd == 0.0, "pulse settles back to 0.0 after window");
        require(StrugglePrompt.pulseStrength(102, 100, Double.NaN) > 0.0, "NaN partialTick guarded safely");

        int base = StrugglePrompt.Kind.URGENT_SUBMERGED.accentRgb();
        int same = StrugglePrompt.pulsedAccentRgb(base, 0.0);
        int bright = StrugglePrompt.pulsedAccentRgb(base, 1.0);
        require(same == base, "zero pulse preserves base accent");
        require(bright != base && ((bright >>> 24) == 0xFF), "active pulse blends cleanly with opaque alpha");
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("StrugglePromptTest failed: " + message);
        }
        checks++;
    }
}
