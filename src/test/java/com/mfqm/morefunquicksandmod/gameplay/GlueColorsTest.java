package com.mfqm.morefunquicksandmod.gameplay;

import java.util.HashSet;
import java.util.List;

/** Standalone Java 21 behavioral tests; no Minecraft classes or game bootstrap are required. */
public final class GlueColorsTest {
    private static int checks;

    public static void main(String[] args) {
        fluidMappings();
        idMapping();
        paletteDistinctAndValid();
        System.out.println("GlueColors: " + checks + " behavioral checks passed");
    }

    private static void fluidMappings() {
        List<String> ids = GlueColors.Pure.allFluidIds();
        check(ids.size() == 16, "exactly 16 glue fluid IDs");
        check(new HashSet<>(ids).size() == 16, "all 16 glue fluid IDs are unique");
        check("glue".equals(GlueColors.Pure.fluidId(0)), "white glue keeps canonical 'glue' ID");
        for (int i = 0; i < GlueColors.Pure.COUNT; i++) {
            String id = GlueColors.Pure.fluidId(i);
            check(ids.contains(id), "allFluidIds contains " + id);
            check(GlueColors.Pure.isGlueId(id), "isGlueId recognizes " + id);
            check(GlueColors.Pure.colorIdOfBlockId(id) == i, "round-trip colorIdOfBlockId for " + id);
            if (i != 0) {
                check((GlueColors.Pure.colorName(i) + "_glue").equals(id), "non-white fluidId uses <color>_glue");
            }
        }
        check(!GlueColors.Pure.isGlueId("white_glue"), "white_glue is not a registered glue ID");
        check(!GlueColors.Pure.isGlueId("mud"), "mud is not a glue ID");
        check(!GlueColors.Pure.isGlueId("sticky_board"), "sticky_board is not a glue fluid ID");
        check(!GlueColors.Pure.isGlueId(null), "null is not a glue ID");
        check(GlueColors.Pure.colorIdOfBlockId("mud") == 0, "unknown block ID falls back to white (0)");
        check(GlueColors.Pure.colorIdOfBlockId(null) == 0, "null block ID falls back to white (0)");
    }

    private static void idMapping() {
        for (int i = 0; i < 16; i++) {
            check(GlueColors.Pure.clampId(i) == i, "clampId(" + i + ") preserves valid color ID");
        }
        check(GlueColors.Pure.clampId(-1) == 0, "negative ID falls back to white (0)");
        check(GlueColors.Pure.clampId(16) == 0, "out-of-range ID 16 falls back to white (0)");
        check(GlueColors.Pure.clampId(Integer.MAX_VALUE) == 0, "extreme ID falls back to white (0)");
    }

    private static void paletteDistinctAndValid() {
        check(GlueColors.Pure.tetherRgb(0) == 0xf5f4ee, "white tether RGB matches spec");
        check(GlueColors.Pure.coatingRgb(0) == 0xffffff, "white coating RGB matches spec");
        check(GlueColors.Pure.fluidArgb(0) == 0xffffffff, "white fluid ARGB is opaque white");
        var tethers = new HashSet<Integer>();
        var coatings = new HashSet<Integer>();
        for (int i = 0; i < GlueColors.Pure.COUNT; i++) {
            int tether = GlueColors.Pure.tetherRgb(i);
            int coating = GlueColors.Pure.coatingRgb(i);
            int argb = GlueColors.Pure.fluidArgb(i);
            check((tether & ~0xffffff) == 0, "tetherRgb is 24-bit RGB for color " + i);
            check((coating & ~0xffffff) == 0, "coatingRgb is 24-bit RGB for color " + i);
            check(argb == (0xff000000 | coating), "fluidArgb combines opaque alpha and coatingRgb for color " + i);
            tethers.add(tether);
            coatings.add(coating);
        }
        check(tethers.size() == 16, "all 16 tether colors are distinct");
        check(coatings.size() == 16, "all 16 coating colors are distinct");
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
