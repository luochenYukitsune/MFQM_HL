package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.gameplay.StruggleFeedback;

/**
 * Pure, Minecraft-independent state machine and presentation rules for the client-side trapped
 * struggle HUD prompt. Never hardcodes any key name: callers inject live translated key labels
 * from the active {@code KeyMapping} (or fallback jump key) at render time.
 */
public final class StrugglePrompt {
    public static final int FADE_IN_DELAY_TICKS = 4;
    public static final double FADE_IN_RATE = 1.0 / 6.0;
    public static final double FADE_OUT_RATE = 1.0 / 7.0;
    public static final double PULSE_DURATION_TICKS = 10.0;
    public static final int URGENT_AIR_THRESHOLD = 120;

    public enum Kind {
        NONE("", 0xFFE6C88C),
        STICKY_BOARD("hud.mfqm.struggle_prompt.sticky_board", 0xFFF2C14E),
        GLUE("hud.mfqm.struggle_prompt.glue", 0xFFEEDB9B),
        DENSE_WEB("hud.mfqm.struggle_prompt.web", 0xFFDCE6F0),
        URGENT_SUBMERGED("hud.mfqm.struggle_prompt.urgent", 0xFFFF6B57),
        GENERAL("hud.mfqm.struggle_prompt.general", 0xFFE6C88C),
        UNBOUND_KEY("hud.mfqm.struggle_prompt.unbound", 0xFFF5B041),
        JUMP_FALLBACK("hud.mfqm.struggle_prompt.jump_fallback", 0xFFE6C88C);

        private final String translationKey;
        private final int accentRgb;

        Kind(String translationKey, int accentRgb) {
            this.translationKey = translationKey;
            this.accentRgb = accentRgb;
        }

        public String translationKey() {
            return translationKey;
        }

        public int accentRgb() {
            return accentRgb;
        }

        /** True when this prompt uses the dedicated struggle KeyMapping rather than the jump key fallback. */
        public boolean usesDedicatedKey() {
            return this == STICKY_BOARD
                    || this == GLUE
                    || this == DENSE_WEB
                    || this == URGENT_SUBMERGED
                    || this == GENERAL;
        }
    }

    /** Immutable per-tick observation of player trapping state and control bindings. */
    public record Input(
            boolean hintEnabled,
            boolean trapped,
            String material,
            String adhesiveMaterial,
            boolean onStickyBoard,
            boolean eyesCovered,
            int air,
            boolean struggleKeyEnabled,
            boolean struggleKeyBound
    ) {}

    /** Pure per-frame render snapshot ready for HUD drawing. */
    public record Snapshot(
            Kind kind,
            double alpha,
            double pulse,
            int accentRgb,
            boolean urgent
    ) {
        public static final Snapshot HIDDEN = new Snapshot(Kind.NONE, 0.0, 0.0, Kind.NONE.accentRgb(), false);

        public boolean visible() {
            return kind != Kind.NONE && alpha > 0.02;
        }
    }

    private StrugglePrompt() {}

    /** Resolves which material ID best describes the player's current trap. */
    public static String effectiveMaterial(String material, String adhesiveMaterial, boolean onStickyBoard) {
        if (onStickyBoard) {
            return "sticky_board";
        }
        if (material != null && !material.isEmpty()) {
            return material;
        }
        if (adhesiveMaterial != null && !adhesiveMaterial.isEmpty()) {
            return adhesiveMaterial;
        }
        return "";
    }

    /** Classifies the contextual prompt kind for the current trapping and keybind state. */
    public static Kind selectKind(Input input) {
        if (input == null || !input.hintEnabled() || !input.trapped()) {
            return Kind.NONE;
        }
        if (!input.struggleKeyEnabled()) {
            return Kind.JUMP_FALLBACK;
        }
        if (!input.struggleKeyBound()) {
            return Kind.UNBOUND_KEY;
        }
        if (input.eyesCovered() || (input.air() >= 0 && input.air() < URGENT_AIR_THRESHOLD)) {
            return Kind.URGENT_SUBMERGED;
        }
        String mat = effectiveMaterial(input.material(), input.adhesiveMaterial(), input.onStickyBoard());
        StruggleFeedback.Category category = StruggleFeedback.categorize(mat);
        return switch (category) {
            case STICKY_BOARD -> Kind.STICKY_BOARD;
            case GLUE -> Kind.GLUE;
            case DENSE_WEB -> Kind.DENSE_WEB;
            case ADHESIVE_RESIN, DRY_GRANULAR, MUD_CLAY, LIQUID -> Kind.GENERAL;
        };
    }

    /**
     * Resolves which key display label should fill {@code %1$s} for the chosen prompt kind.
     * Never returns a hardcoded key literal; always selects between live bound key texts.
     */
    public static String resolveKeyLabel(Kind kind, String dedicatedKeyLabel, String jumpKeyLabel) {
        if (kind == null || kind == Kind.NONE) {
            return "";
        }
        if (kind.usesDedicatedKey()) {
            return dedicatedKeyLabel == null ? "" : dedicatedKeyLabel;
        }
        return jumpKeyLabel == null ? "" : jumpKeyLabel;
    }

    /**
     * Smoothly decaying press-confirmation pulse in {@code [0, 1]} after an accepted server struggle press.
     * Resilient to {@link Long#MIN_VALUE} sentinel, tick rollbacks, and non-finite {@code partialTick}.
     */
    public static double pulseStrength(long gameTime, long struggleAnimationTick, double partialTick) {
        if (struggleAnimationTick == Long.MIN_VALUE || gameTime < struggleAnimationTick) {
            return 0.0;
        }
        double pt = Double.isFinite(partialTick) ? clamp(partialTick, 0.0, 1.0) : 0.0;
        double elapsed = (gameTime - struggleAnimationTick) + pt;
        if (elapsed < 0.0 || elapsed >= PULSE_DURATION_TICKS) {
            return 0.0;
        }
        double u = 1.0 - elapsed / PULSE_DURATION_TICKS;
        return clamp(u * u, 0.0, 1.0);
    }

    /** Blends a base RGB accent smoothly toward warm bright gold when a struggle press pulse is active. */
    public static int pulsedAccentRgb(int baseRgb, double pulse) {
        double p = Double.isFinite(pulse) ? clamp(pulse, 0.0, 1.0) : 0.0;
        int br = (baseRgb >> 16) & 0xFF;
        int bg = (baseRgb >> 8) & 0xFF;
        int bb = baseRgb & 0xFF;
        int tr = 0xFF;
        int tg = 0xE5;
        int tb = 0x7F;
        int r = (int) Math.round(br + (tr - br) * p * 0.75);
        int g = (int) Math.round(bg + (tg - bg) * p * 0.75);
        int b = (int) Math.round(bb + (tb - bb) * p * 0.75);
        return (0xFF << 24) | ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
    }

    /** Stateful per-client tracker advancing once per client tick for smooth fade-in/out without flicker. */
    public static final class Tracker {
        private int trappedTicks;
        private double prevAlpha;
        private double alpha;
        private Kind activeKind = Kind.NONE;
        private Kind displayKind = Kind.NONE;

        public void reset() {
            trappedTicks = 0;
            prevAlpha = 0.0;
            alpha = 0.0;
            activeKind = Kind.NONE;
            displayKind = Kind.NONE;
        }

        public void tick(Input input) {
            prevAlpha = alpha;
            if (input == null || !input.hintEnabled()) {
                reset();
                return;
            }
            Kind next = selectKind(input);
            activeKind = next;
            if (next != Kind.NONE) {
                trappedTicks = Math.min(trappedTicks + 1, 100000);
                displayKind = next;
                if (trappedTicks >= FADE_IN_DELAY_TICKS) {
                    alpha = Math.min(1.0, alpha + FADE_IN_RATE);
                }
            } else {
                trappedTicks = 0;
                alpha = Math.max(0.0, alpha - FADE_OUT_RATE);
                if (alpha <= 1.0e-4) {
                    alpha = 0.0;
                    displayKind = Kind.NONE;
                }
            }
        }

        public Snapshot snapshot(long gameTime, long struggleAnimationTick, double partialTick) {
            double pt = Double.isFinite(partialTick) ? clamp(partialTick, 0.0, 1.0) : 0.0;
            double interpAlpha = clamp(prevAlpha + (alpha - prevAlpha) * pt, 0.0, 1.0);
            if (displayKind == Kind.NONE || interpAlpha <= 0.02) {
                return Snapshot.HIDDEN;
            }
            double pulse = pulseStrength(gameTime, struggleAnimationTick, pt);
            int accent = pulsedAccentRgb(displayKind.accentRgb(), pulse);
            return new Snapshot(displayKind, interpAlpha, pulse, accent, displayKind == Kind.URGENT_SUBMERGED);
        }

        public Kind activeKind() {
            return activeKind;
        }

        public Kind displayKind() {
            return displayKind;
        }

        public int trappedTicks() {
            return trappedTicks;
        }

        public double alpha() {
            return alpha;
        }
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
