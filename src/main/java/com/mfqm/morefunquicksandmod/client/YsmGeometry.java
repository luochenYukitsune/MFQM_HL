package com.mfqm.morefunquicksandmod.client;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Player-relative coordinates, independent of the camera and of the texture resolution. */
final class YsmGeometry {
    private static final List<String> PARENTS = List.of("GuiRoot", "Player_Size", "RootAll", "AllRoot",
            "MRoot", "Root", "CarRoot", "PlaneRoot", "MAllBody", "MAllbody", "AllBody",
            "MUpBody", "DownBody", "Leg", "Legs");
    // The largest 2.6.5 preset has 4,533 cubes. Bound the reusable scratch array at 2.5 MiB.
    static final int MAX_VERTICES = 131072;
    static final int STRIDE = 5; // XYZ UV
    private YsmGeometry() {}

    static <T> List<T> chain(Map<String, T> bones, String side) {
        if (!bones.containsKey("Root") || !bones.containsKey("DownBody")) return List.of();
        List<T> path = new ArrayList<>();
        for (String key : PARENTS) {
            // The alternate leg rig belongs to a second body in dual-body presets.
            if (key.equals("Leg") && bones.containsKey("DownBody2")) continue;
            if (key.equals("MUpBody") && !(bones.containsKey("GuiRoot") && bones.containsKey("MAllBody"))) continue;
            if (bones.containsKey(key)) path.add(bones.get(key));
        }
        if (bones.containsKey(side + "Leg_size")) path.add(bones.get(side + "Leg_size"));
        for (String suffix : List.of("Leg", "LowerLeg", "Foot")) {
            T bone = bones.get(side + suffix);
            if (bone == null) return List.of();
            path.add(bone);
        }
        return List.copyOf(path);
    }

    // Some short models attach the shoe to the shin and park an empty Foot bone
    // far underground. Use the bind-pose knee height (pixels) along its animated
    // local axis. Keep valid pivots intact even during jumps and leg raises.
    static float shinOffset(float footY, float kneeY) {
        if (!Float.isFinite(footY)) return Float.NaN;
        if (footY >= -12) return 0;
        return kneeY > 1 && kneeY <= 16 ? (1 - kneeY) / 16 : Float.NaN;
    }

    static boolean validFoot(Matrix4f m) {
        if (!m.isFinite() || m.m30()*m.m30() + m.m32()*m.m32() > 2.25f
                || m.m31() < -.75f || m.m31() > 1.75f) return false;
        float determinant = Math.abs(m.determinant3x3());
        return determinant > .0001f && determinant < 64;
    }

    // Copy only new, complete entity quads. Never keep a borrowed buffer across getBuffer/endBatch.
    static boolean copy(ByteBuffer source, int start, int count, int bytes, int uv,
                        Matrix4f inverse, float[] out) {
        if (count <= 0 || count > MAX_VERTICES || count % 4 != 0 || out.length < count * STRIDE
                || start < 0 || bytes < 20 || bytes > 256 || uv < 12 || uv > bytes - 8
                || (long) start + count * bytes > source.limit()) return false;
        Vector3f p = new Vector3f();
        for (int i = 0; i < count; i++) {
            int a = start + i * bytes;
            inverse.transformPosition(p.set(source.getFloat(a), source.getFloat(a+4), source.getFloat(a+8)));
            float u = source.getFloat(a+uv), v = source.getFloat(a+uv+4);
            if (!p.isFinite() || p.lengthSquared() > 1024 || !Float.isFinite(u) || !Float.isFinite(v)) return false;
            int offset = i * STRIDE;
            out[offset] = p.x;
            out[offset+1] = p.y;
            out[offset+2] = p.z;
            out[offset+3] = u;
            out[offset+4] = v;
        }
        return true;
    }

    // The inverse view transform can put opposite corners of a horizontal face on
    // alternating sides of the plane. Only snap when the *entire* face is coplanar.
    static final float PLANE_EPSILON = .00003125f;

    static int clip(float[] src, int offset, float height, float[] out) {
        return clip(src, offset, height, null, 0, out);
    }

    // Samples from contact determine edge fractions. Positions and UVs always come
    // from the current pose, including when a stained foot swings above the plane.
    static int clip(float[] src, int offset, float height, float[] contact, int at, float[] out) {
        float yA = contact == null ? src[offset+1] : contact[at];
        float yB = contact == null ? src[offset+6] : contact[at+1];
        float yC = contact == null ? src[offset+11] : contact[at+2];
        float yD = contact == null ? src[offset+16] : contact[at+3];
        float min = Math.min(Math.min(yA, yB), Math.min(yC, yD));
        float max = Math.max(Math.max(yA, yB), Math.max(yC, yD));
        if (max <= height || (min >= height - PLANE_EPSILON && max <= height + PLANE_EPSILON)) {
            System.arraycopy(src, offset, out, 0, 4 * STRIDE);
            return 4;
        }
        if (min >= height) return 0;
        int size = 0;
        int a = offset + 3 * STRIDE;
        float y0 = yD;
        for (int b = offset, k = 0; k < 4; b += STRIDE, k++) {
            float y1 = contact == null ? src[b+1] : contact[at+k];
            if ((y0 < height && y1 > height) || (y0 > height && y1 < height)) {
                float t = (height - y0) / (y1 - y0);
                for (int j = 0; j < STRIDE; j++) out[size+j] = src[a+j] + t * (src[b+j] - src[a+j]);
                if (contact == null) out[size+1] = height;
                size += STRIDE;
            }
            if (y1 <= height) {
                System.arraycopy(src, b, out, size, STRIDE);
                size += STRIDE;
            }
            a = b;
            y0 = y1;
        }
        return size / STRIDE;
    }
}
