package com.mfqm.morefunquicksandmod.gameplay;

import com.mfqm.morefunquicksandmod.registry.ModItems;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;

/** Shared 16-color palette, fluid IDs, and bucket component helpers for dyeable glue. */
public final class GlueColors {
    /** Pure-Java 16-color table usable by standalone unit tests without Minecraft classes on classpath. */
    public static final class Pure {
        public static final int COUNT = 16;
        private static final List<String> NAMES = List.of(
                "white", "orange", "magenta", "light_blue",
                "yellow", "lime", "pink", "gray",
                "light_gray", "cyan", "purple", "blue",
                "brown", "green", "red", "black"
        );
        private static final List<String> FLUID_IDS = NAMES.stream()
                .map(name -> "white".equals(name) ? "glue" : name + "_glue")
                .toList();
        private static final Map<String, Integer> ID_BY_FLUID = buildLookup();
        private static final int[] TETHER_RGB = {
                0xf5f4ee, 0xff8c33, 0xe060e0, 0x68c6ff,
                0xffe85c, 0x94ef48, 0xffa6d3, 0x6d747a,
                0xc5c8cd, 0x32cad6, 0x9e54eb, 0x4974f0,
                0xa16638, 0x5fb33b, 0xf04d4d, 0x2e2e36
        };
        private static final int[] COATING_RGB = {
                0xffffff, 0xff7a1a, 0xd846d8, 0x4ab8ff,
                0xffe033, 0x7ee62e, 0xff8fc7, 0x5b6166,
                0xb5b8bd, 0x1cb8c4, 0x8c3be0, 0x2f5ee6,
                0x8c552b, 0x4c9e2a, 0xe63535, 0x222228
        };

        private static Map<String, Integer> buildLookup() {
            var map = new HashMap<String, Integer>(COUNT * 2);
            for (int i = 0; i < COUNT; i++) {
                map.put(FLUID_IDS.get(i), i);
            }
            return Map.copyOf(map);
        }

        public static int clampId(int id) {
            return id >= 0 && id < COUNT ? id : 0;
        }

        public static String colorName(int id) {
            return NAMES.get(clampId(id));
        }

        public static String fluidId(int id) {
            return FLUID_IDS.get(clampId(id));
        }

        public static int colorIdOfBlockId(String id) {
            if (id == null) return 0;
            return ID_BY_FLUID.getOrDefault(id, 0);
        }

        public static boolean isGlueId(String id) {
            return id != null && ID_BY_FLUID.containsKey(id);
        }

        public static int tetherRgb(int id) {
            return TETHER_RGB[clampId(id)];
        }

        public static int coatingRgb(int id) {
            return COATING_RGB[clampId(id)];
        }

        public static int fluidArgb(int id) {
            return 0xff000000 | coatingRgb(id);
        }

        public static List<String> allFluidIds() {
            return FLUID_IDS;
        }

        private Pure() {}
    }

    public static String fluidId(DyeColor color) {
        return Pure.fluidId(color == null ? 0 : color.getId());
    }

    public static DyeColor colorOfBlockId(String id) {
        return byId(Pure.colorIdOfBlockId(id));
    }

    public static boolean isGlueId(String id) {
        return Pure.isGlueId(id);
    }

    public static DyeColor byId(int id) {
        return DyeColor.byId(Pure.clampId(id));
    }

    public static int tetherRgb(DyeColor color) {
        return Pure.tetherRgb(color == null ? 0 : color.getId());
    }

    public static int coatingRgb(DyeColor color) {
        return Pure.coatingRgb(color == null ? 0 : color.getId());
    }

    public static int fluidArgb(DyeColor color) {
        return Pure.fluidArgb(color == null ? 0 : color.getId());
    }

    public static final String BUCKET_COLOR_TAG = "GlueColor";

    public static boolean hasBucketColor(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.hasTag()
                && stack.getTag().contains(BUCKET_COLOR_TAG, Tag.TAG_ANY_NUMERIC);
    }

    public static DyeColor bucketColor(ItemStack stack) {
        if (!hasBucketColor(stack)) return DyeColor.WHITE;
        return byId(stack.getTag().getInt(BUCKET_COLOR_TAG));
    }

    public static ItemStack coloredBucket(DyeColor color) {
        ItemStack stack = new ItemStack(ModItems.byId("glue_bucket"));
        if (color != null && color != DyeColor.WHITE) {
            stack.getOrCreateTag().putInt(BUCKET_COLOR_TAG, color.getId());
        }
        return stack;
    }

    public static List<String> allFluidIds() {
        return Pure.allFluidIds();
    }

    private GlueColors() {}
}
