package com.mfqm.morefunquicksandmod.client;

/** Neutral texture in NativeImage order, vertex tint in ARGB. */
final class YsmSurface {
    // Some entity shaders sample texture alpha but discard vertex alpha.
    static int intensity(int alpha) {
        return alpha == 0 ? 0 : Math.max(1, Math.round(alpha * (32f / 255)));
    }

    static int maskPixel(int alpha, int x, int y, boolean granular, int intensity) {
        alpha = (alpha * intensity + 16) / 32;
        if (alpha == 0) return 0;
        int hash = x * 0x1f1f1f1f ^ y * 0x9e3779b9;
        hash ^= hash >>> 16;
        hash *= 0x85ebca6b;
        hash ^= hash >>> 13;
        int shade = granular ? 192 + (hash & 63) : 244 + (hash & 7);
        return (alpha << 24) | (shade * 0x010101);
    }

    // A small wet glint follows the view-space normal. Keep alpha and dye character.
    static int sheen(int argb, float x, float y, float z) {
        float facing = x * -.38f + y * .52f + z * .76f;
        if (facing < .65f) return argb;
        float t = Math.min(1, (facing - .65f) / .35f);
        float gloss = .26f * t * t * t;
        int r = (argb >> 16) & 255, g = (argb >> 8) & 255, b = argb & 255;
        return (argb & 0xff000000) | (int) (r + (255-r)*gloss) << 16
                | (int) (g + (255-g)*gloss) << 8 | (int) (b + (255-b)*gloss);
    }

    private YsmSurface() {}
}
