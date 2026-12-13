package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import java.lang.ref.WeakReference;
import java.util.BitSet;
import java.util.LinkedHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL21;

/** Render-thread cache of neutral film masks. Never change a YSM texture or its sampler. */
final class YsmFilmTextures {
    // A single 2048 x 2048 skin can use the entire 16 MiB RGBA texture budget.
    private static final int BUDGET = 2048 * 2048;
    private static final int MAX_ENTRIES = 24;
    private static final LinkedHashMap<Key, Entry> CACHE = new LinkedHashMap<>(16, .75f, true);
    private static final BitSet SLOTS = new BitSet(MAX_ENTRIES);
    private static long frame;
    private static int pixels, requested;
    private static boolean warned;

    private record Key(ResourceLocation source, boolean granular, int intensity) {}
    private record Cutout(int width, int height, byte[] alpha) {}

    private static final class Entry {
        final WeakReference<AbstractTexture> source;
        final int glId, slot;
        final ResourceLocation mask;
        final Cutout cutout;
        long used = frame;

        Entry(AbstractTexture texture, int glId, Cutout cutout) {
            source = new WeakReference<>(texture);
            this.glId = glId;
            this.cutout = cutout;
            slot = cutout == null ? -1 : SLOTS.nextClearBit(0);
            // Bound RenderType's memoized keys as well as the resident images.
            mask = cutout == null ? null : MFQM.id("dynamic/ysm_film_" + slot);
        }

        void release() {
            if (mask == null) return;
            Minecraft.getInstance().getTextureManager().release(mask);
            SLOTS.clear(slot);
            pixels -= cutout.alpha.length;
        }
    }

    static void beginFrame() {
        frame++;
        // Never evict a texture still referenced by a deferred entity batch.
        var it = CACHE.values().iterator();
        while (it.hasNext()) {
            Entry entry = it.next();
            if (frame - entry.used <= 2) break;
            if (pixels + requested <= BUDGET && CACHE.size() < MAX_ENTRIES
                    && frame - entry.used < 300 && entry.source.get() != null) break;
            entry.release();
            it.remove();
        }
        requested = 0;
    }

    static void clear() {
        CACHE.values().forEach(Entry::release);
        CACHE.clear();
        requested = 0;
        warned = false;
    }

    static ResourceLocation mask(ResourceLocation id, boolean granular, int opacity) {
        var manager = Minecraft.getInstance().getTextureManager();
        AbstractTexture source = manager.getTexture(id, null);
        if (source == null) return id;
        int glId = source.getId();
        Key key = new Key(id, granular, YsmSurface.intensity(opacity));
        var old = CACHE.get(key);
        if (old != null) {
            if (old.source.get() == source && old.glId == glId) {
                old.used = frame;
                return old.mask != null ? old.mask : id;
            }
            if (frame - old.used <= 1) return id;
            old.release();
            CACHE.remove(key);
        }
        if (CACHE.size() >= MAX_ENTRIES) return id;
        Cutout known = null;
        for (var entry : CACHE.values()) {
            if (entry.glId == glId && entry.source.get() == source) {
                if (entry.cutout == null) return id;
                known = entry.cutout;
                break;
            }
        }
        Entry entry;
        try {
            entry = create(source, glId, key, known);
        } catch (RuntimeException | LinkageError failure) {
            if (!warned) {
                warned = true;
                MFQM.LOGGER.warn("YSM alpha mask unavailable, using the original texture", failure);
            }
            entry = new Entry(source, glId, null);
        }
        if (entry == null) return id;
        CACHE.put(key, entry);
        if (entry.cutout != null) pixels += entry.cutout.alpha.length;
        return entry.mask == null ? id : entry.mask;
    }

    private static boolean fits(int area) {
        if (pixels + area <= BUDGET) return true;
        // Evict only at a frame boundary. A large skin may take a few frames to
        // replace the outgoing model. Never evict another player in the same batch.
        requested = Math.max(requested, area);
        return false;
    }

    private static Entry create(AbstractTexture source, int glId, Key key, Cutout known) {
        // YSM uploads natively. Only sample an already-loaded 2D skin on a cache miss.
        // Skip foreign pixel transfer state (particularly PBOs and non-zero row offsets).
        if (glId <= 0 || !GL11.glIsTexture(glId)
                || GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING) != 0
                || GL11.glGetInteger(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING) != 0
                || GL11.glGetInteger(GL11.GL_PACK_ROW_LENGTH) != 0
                || GL11.glGetInteger(GL11.GL_PACK_SKIP_ROWS) != 0
                || GL11.glGetInteger(GL11.GL_PACK_SKIP_PIXELS) != 0) return null;
        int binding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int pack = GL11.glGetInteger(GL11.GL_PACK_ALIGNMENT);
        int unpack = GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT);
        int row = GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH);
        int skipRows = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS);
        int skipPixels = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS);
        NativeImage image = null;
        try {
            if (known == null) {
                GlStateManager._bindTexture(glId);
                int width = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
                int height = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
                if (width <= 0 || height <= 0) return null;
                if ((long) width * height > BUDGET) return new Entry(source, glId, null);
                if (!fits(width * height)) return null;
                image = new NativeImage(width, height, false);
                image.downloadTexture(0, false);
                byte[] alpha = new byte[width * height];
                for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
                    alpha[y * width + x] = (byte) (image.getPixelRGBA(x, y) >>> 24);
                }
                known = new Cutout(width, height, alpha);
            } else {
                if (!fits(known.alpha.length)) return null;
                image = new NativeImage(known.width, known.height, false);
            }
            for (int y = 0; y < known.height; y++) for (int x = 0; x < known.width; x++) {
                int alpha = known.alpha[y * known.width + x] & 255;
                image.setPixelRGBA(x, y, YsmSurface.maskPixel(alpha, x, y, key.granular, key.intensity));
            }
            Entry entry = new Entry(source, glId, known);
            var dynamic = new DynamicTexture(image);
            image = null; // Owned by the new DynamicTexture from here on.
            try {
                Minecraft.getInstance().getTextureManager().register(entry.mask, dynamic);
            } catch (RuntimeException | LinkageError failure) {
                dynamic.close();
                throw failure;
            }
            SLOTS.set(entry.slot);
            return entry;
        } finally {
            if (image != null) image.close();
            GlStateManager._bindTexture(binding);
            GlStateManager._pixelStore(GL11.GL_PACK_ALIGNMENT, pack);
            GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, unpack);
            GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, row);
            GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, skipRows);
            GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, skipPixels);
        }
    }

    private YsmFilmTextures() {}
}
