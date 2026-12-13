package com.mfqm.morefunquicksandmod.client;

import java.util.Arrays;
import static com.mfqm.morefunquicksandmod.client.YsmGeometry.STRIDE;

/**
 * A contact on a rigid YSM quad is a straight cut in its own (s,t) coordinates.
 * Four signed distances retain sub-texel detail, including on mirrored or tiny UVs.
 * Crossing cuts need separate patches: a wet toe and heel can leave a dry middle.
 */
final class YsmFaceMask {
    private static final int MAX_CUTS = 6;
    static final int MAX_POINTS = 4 + MAX_CUTS;
    private final float[] cut = new float[4], chord = new float[4];
    private final int[] edge = new int[MAX_POINTS];
    private final float[] first = new float[MAX_POINTS * 2];
    private final float[] second = new float[MAX_POINTS * 2];

    // Arrays belong to the face. All clipping scratch is shared across the current draw.
    float[] touch(float[] saved, float[] vertices, int offset, float height) {
        float min = Float.POSITIVE_INFINITY, max = Float.NEGATIVE_INFINITY;
        for (int k = 0; k < 4; k++) {
            float d = vertices[offset + k * STRIDE + 1] - height;
            min = Math.min(min, d);
            max = Math.max(max, d);
            cut[k] = d;
        }
        if (min >= -YsmGeometry.PLANE_EPSILON && max <= YsmGeometry.PLANE_EPSILON) {
            Arrays.fill(cut, 0);
        } else if (min >= 0) {
            return saved;
        }
        if (saved == null) return cut.clone();
        // Repeated frames at the same level and changes in immersion with no rotation
        // normally need just one cut. Do not let camera roundoff create new layers.
        int replace = -1;
        for (int i = 0; i < saved.length; i += 4) {
            boolean contained = true, contains = true, full = true;
            for (int k = 0; k < 4; k++) {
                float old = saved[i+k];
                contained &= cut[k] >= old - YsmGeometry.PLANE_EPSILON;
                contains &= cut[k] <= old;
                full &= old <= 0;
            }
            if (contained || full && !contains) return saved;
            if (contains) replace = i;
        }
        if (replace >= 0) {
            System.arraycopy(cut, 0, saved, replace, 4);
            return saved;
        }
        // Only add a boundary that actually exposes a new part of the face.
        int n = remaining(saved, saved.length);
        if (n < 3) return saved;
        boolean adds = max <= YsmGeometry.PLANE_EPSILON;
        for (int j = 0; j < n; j++) {
            if (distance(cut, 0, first[2*j], first[2*j+1]) < -YsmGeometry.PLANE_EPSILON) {
                adds = true;
                break;
            }
        }
        if (!adds) return saved;
        if (saved.length < MAX_CUTS * 4) {
            saved = Arrays.copyOf(saved, saved.length + 4);
            System.arraycopy(cut, 0, saved, saved.length - 4, 4);
        } else {
            // The untouched region is convex. Retire a redundant boundary or
            // remove its smallest corner, never flood the dry centre of a rolling shoe.
            int slot = compact(saved, n);
            if (slot >= 0) System.arraycopy(cut, 0, saved, slot, 4);
        }
        return saved;
    }

    private int compact(float[] saved, int n) {
        int used = 0;
        for (int j = 0; j < n; j++) {
            int a = 2*j, b = 2*((j+1) % n);
            int id = edge[j] = boundary(saved, first[a], first[a+1], first[b], first[b+1]);
            if (id >= 0) used |= 1 << (id / 4);
        }
        for (int i = 0; i < MAX_CUTS; i++) {
            if ((used & (1 << i)) == 0) return 4*i;
        }

        // All cuts are active. At most four sides belong to the original square,
        // so at least two neighbouring sides must both be contact boundaries.
        float best = Float.POSITIVE_INFINITY;
        int replace = -1, merge = -1;
        for (int j = 0; j < n; j++) {
            int left = edge[j], right = edge[(j+1) % n];
            if (left < 0 || right < 0 || left == right) continue;
            int a = 2*j, b = 2*((j+1) % n), c = 2*((j+2) % n);
            float x = first[a], y = first[a+1], dx = first[c]-x, dy = first[c+1]-y;
            float area = Math.abs(dx*(first[b+1]-y) - dy*(first[b]-x));
            if (area >= best) continue;
            best = area;
            replace = right;
            // The chord through a and c trims only triangle abc. Preserve the
            // contact's distance units so washing still lowers the new edge.
            float p = distance(saved, left, first[c], first[c+1]);
            float q = distance(saved, right, x, y);
            float t = p + q > 0 ? p/(p+q) : .5f;
            for (int k = 0; k < 4; k++) {
                chord[k] = (1-t) * saved[left+k] + t * saved[right+k] - t*q;
            }
            merge = left;
        }
        if (merge >= 0) System.arraycopy(chord, 0, saved, merge, 4);
        return replace;
    }

    private static int boundary(float[] saved, float x, float y, float u, float v) {
        if ((x == u && (x == 0 || x == 1)) || (y == v && (y == 0 || y == 1))) return -1;
        float best = Float.POSITIVE_INFINITY;
        int id = -1;
        for (int i = 0; i < saved.length; i += 4) {
            float error = Math.abs(distance(saved, i, x, y)) + Math.abs(distance(saved, i, u, v));
            if (error < best) {
                best = error;
                id = i;
            }
        }
        return id;
    }

    // Emit only the part of this cut outside all earlier cuts. Drawing overlapping
    // translucent polygons twice would make a darker seam wherever the ankle bends.
    int clip(float[] src, int offset, float[] saved, int layer, float[] out) {
        if (layer == 0) return YsmGeometry.clip(src, offset, 0, saved, 0, out);
        int at = layer * 4;
        int n = remaining(saved, at);
        if (n < 3) return 0;
        n = trim(first, n, second, saved, at, 1);
        for (int i = 0; i < n; i++) {
            float s = second[2*i], t = second[2*i+1];
            for (int k = 0; k < STRIDE; k++) {
                int a = offset + k;
                float low = (1-s) * src[a] + s * src[a+STRIDE];
                float high = (1-s) * src[a+3*STRIDE] + s * src[a+2*STRIDE];
                out[i*STRIDE+k] = (1-t)*low + t*high;
            }
        }
        return n;
    }

    private int remaining(float[] saved, int end) {
        first[0] = first[1] = first[3] = first[6] = 0;
        first[2] = first[4] = first[5] = first[7] = 1;
        int n = 4;
        for (int i = 0; i < end; i += 4) {
            if (saved[i] <= 0 && saved[i+1] <= 0 && saved[i+2] <= 0 && saved[i+3] <= 0) return 0;
            n = trim(first, n, second, saved, i, -1);
            if (n < 3) return 0;
            System.arraycopy(second, 0, first, 0, 2*n);
        }
        return n;
    }

    private static float distance(float[] d, int at, float s, float t) {
        return (1-t)*((1-s)*d[at] + s*d[at+1]) + t*((1-s)*d[at+3] + s*d[at+2]);
    }

    private static int trim(float[] in, int n, float[] out, float[] d, int at, int sign) {
        int a = 2*n - 2, size = 0;
        float da = sign * distance(d, at, in[a], in[a+1]);
        for (int b = 0; b < 2*n; b += 2) {
            float db = sign * distance(d, at, in[b], in[b+1]);
            if (da < 0 && db > 0 || da > 0 && db < 0) {
                if (size == out.length) return 0;
                float f = da / (da - db);
                out[size++] = in[a] + f*(in[b] - in[a]);
                out[size++] = in[a+1] + f*(in[b+1] - in[a+1]);
            }
            if (db <= 0) {
                if (size == out.length) return 0;
                out[size++] = in[b];
                out[size++] = in[b+1];
            }
            a = b;
            da = db;
        }
        return size / 2;
    }
}
