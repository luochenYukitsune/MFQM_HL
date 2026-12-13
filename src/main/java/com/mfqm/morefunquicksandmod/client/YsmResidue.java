package com.mfqm.morefunquicksandmod.client;

import java.util.Arrays;
import java.util.BitSet;
import static com.mfqm.morefunquicksandmod.client.YsmGeometry.STRIDE;

/**
 * A stain is an edge fraction on a posed quad, not a point in the world.
 * Keep only the local wet patches and UV identities. Native culling and first
 * person can change the visible set of faces even within a single step.
 */
final class YsmResidue {
    private static final int FACE = 4 * STRIDE;
    private static final int MAX_FACES = YsmGeometry.MAX_VERTICES / 4;
    private static final float[] DRY = new float[0];
    private final YsmFaceMask mask = new YsmFaceMask();
    // UVs initially seen on a single limb may turn out to be shared after a camera change.
    private final BitSet shared = new BitSet();
    private long[] keys = new long[0];
    private float[][] contact = new float[0][];
    private int[] index = new int[0], remapped = new int[0], seen = new int[0];
    private int count, layoutSize, previousLevel;
    private float plane;
    private boolean measured;

    // Boards report the contact as sticky_board, but apply a level-one glue coat.
    static double contactDepth(String material, String coating, int level, double depth) {
        if (!Double.isFinite(depth) || depth <= 0) return 0;
        if (material.equals(coating)) return depth;
        return level == 1 && material.equals("sticky_board") && coating.equals("glue") ? depth : 0;
    }

    static float surface(int level, float standing, double depth) {
        float tier = Math.min(10, level) * standing / 10;
        // A shallow re-entry must not erase a deeper coat retained by the server.
        if (!Double.isFinite(depth) || depth <= 0 || (level > 1 && depth + 1e-5 < tier)) return tier;
        return (float) Math.min(depth, standing * 2);
    }

    void prepare(float[] vertices, int size, int level, float height, boolean touching) {
        prepare(vertices, size, level, height, touching ? height : 0, null);
    }

    void prepare(float[] vertices, int size, int level, float height, float depth, byte[] alpha) {
        int faces = size / FACE;
        boolean touching = depth > 0;
        // If the model first became visible on land, replace the tier estimate once
        // we can observe real contact. A shallower re-entry must keep the deeper coat.
        boolean start = count == 0 || (!measured && touching && depth >= height);
        if (start) {
            Arrays.fill(contact, 0, count, null);
            Arrays.fill(index, 0);
            shared.clear();
            count = 0;
            layoutSize = faces;
            plane = height;
        } else if (level < previousLevel && height < plane) {
            float drop = plane - height;
            for (int q = 0; q < count; q++) {
                float[] cuts = contact[q];
                if (cuts == null) continue;
                for (int k = 0; k < cuts.length; k++) cuts[k] += drop;
            }
            plane = height;
        }
        boolean estimate = level > previousLevel && depth < height;
        if (estimate) plane = Math.max(plane, height);
        if (touching) plane = Math.max(plane, depth);
        previousLevel = level;
        measured |= touching;

        ensureCapacity(Math.max(count, faces));
        if (start) {
            for (int q = 0; q < faces; q++) add(key(vertices, q * FACE));
        }
        boolean same = faces == layoutSize;
        for (int q = 0; same && q < faces; q++) same = keys[q] == key(vertices, q * FACE);
        if (same) {
            for (int q = 0; q < faces; q++) remapped[q] = q;
        } else {
            remap(vertices, faces);
        }

        for (int q = 0; q < faces; q++) {
            int id = remapped[q];
            if (id < 0) continue;
            if (alpha != null && alpha[q] == 0) {
                if (contact[id] == null) contact[id] = DRY;
                continue;
            }
            // When turning the camera reveals a previously culled face on land,
            // estimate it once. Never keep painting a dry hand as it swings down.
            float[] old = contact[id];
            if (!touching && !estimate && old != null) continue;
            float limit = estimate ? height : touching ? depth : plane;
            float[] next = mask.touch(old == DRY ? null : old, vertices, q * FACE, limit);
            contact[id] = next == null ? DRY : next;
        }
    }

    // A blink or a hidden first-person head must not invalidate both mirrored legs.
    // Unique UVs anchor a run. Reuse intervening duplicates only if the entire run
    // matches at the same relative offsets, never by absolute draw order alone.
    private void remap(float[] vertices, int faces) {
        Arrays.fill(seen, 0, count, -1);
        for (int q = 0; q < faces; q++) {
            long key = key(vertices, q * FACE);
            int slot = slot(key);
            int entry = slot < 0 ? -1 : index[slot];
            int id = entry > 0 ? entry - 1 : -1;
            if (entry == 0 && count < MAX_FACES) {
                ensureCapacity(count + 1);
                id = add(key);
                seen[id] = -1;
            }
            if (id >= 0) {
                if (seen[id] >= 0) {
                    shared.set(id);
                    remapped[seen[id]] = -1;
                    id = -1;
                } else {
                    seen[id] = q;
                }
            }
            remapped[q] = id;
        }
        int previous = -1, anchor = -1;
        for (int q = 0; q < faces; q++) {
            int match = remapped[q];
            if (match >= 0 && shared.get(match)) {
                remapped[q] = -1;
                continue;
            }
            if (match < 0 || match >= layoutSize) continue;
            if (match - anchor == q - previous) {
                bridge(vertices, previous + 1, q, match - q);
            }
            previous = q;
            anchor = match;
        }
        if (previous >= 0 && layoutSize - anchor == faces - previous) {
            bridge(vertices, previous + 1, faces, layoutSize - faces);
        }
    }

    private void bridge(float[] vertices, int from, int to, int delta) {
        for (int q = from; q < to; q++) {
            if (keys[q + delta] != key(vertices, q * FACE)) return;
        }
        for (int q = from; q < to; q++) remapped[q] = q + delta;
    }

    int layers(int offset) {
        int id = remapped[offset / FACE];
        if (id < 0) return 1;
        return contact[id] == null ? 0 : contact[id].length / 4;
    }

    int clip(float[] vertices, int offset, int layer, float[] polygon) {
        int id = remapped[offset / FACE];
        // Repeated UVs without a reliable anchor cannot safely share a stain.
        if (id < 0) return YsmGeometry.clip(vertices, offset, plane, polygon);
        if (contact[id] == null || contact[id] == DRY) return 0;
        return mask.clip(vertices, offset, contact[id], layer, polygon);
    }

    private void ensureCapacity(int required) {
        if (required <= keys.length) return;
        int capacity = Integer.highestOneBit(2 * required - 1);
        keys = Arrays.copyOf(keys, capacity);
        contact = Arrays.copyOf(contact, capacity);
        remapped = Arrays.copyOf(remapped, capacity);
        seen = Arrays.copyOf(seen, capacity);
        index = new int[2 * capacity];
        for (int q = 0; q < count; q++) insert(q);
    }

    private int add(long key) {
        int id = count++;
        keys[id] = key;
        insert(id);
        return id;
    }

    private void insert(int id) {
        int slot = slot(keys[id]);
        if (slot < 0) return;
        index[slot] = index[slot] == 0 ? id + 1 : -Math.abs(index[slot]);
    }

    // Bound CPU time even for a pathological model. Negative entries identify duplicate UVs.
    private int slot(long key) {
        int mask = index.length - 1;
        int slot = (int) (key ^ key >>> 32) & mask;
        for (int i = 0; i < 32; i++, slot = (slot + 1) & mask) {
            int entry = index[slot];
            if (entry == 0 || keys[Math.abs(entry) - 1] == key) return slot;
        }
        return -1;
    }

    private static long key(float[] vertices, int at) {
        long h = 0xcbf29ce484222325L;
        for (int k = 0; k < 4; k++, at += STRIDE) {
            h = (h ^ Float.floatToIntBits(vertices[at + 3])) * 0x100000001b3L;
            h = (h ^ Float.floatToIntBits(vertices[at + 4])) * 0x100000001b3L;
        }
        return h;
    }
}
