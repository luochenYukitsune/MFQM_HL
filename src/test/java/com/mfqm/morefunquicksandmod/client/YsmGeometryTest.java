package com.mfqm.morefunquicksandmod.client;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipFile;
import org.joml.Matrix4f;

public final class YsmGeometryTest {
    private static final List<String> ARTICULATED_STRUGGLE_BONES = List.of(
            "AllBody", "UpBody", "Head",
            "RightArm", "RightForeArm", "RightHand",
            "LeftArm", "LeftForeArm", "LeftHand",
            "RightLeg", "RightLowerLeg", "RightFoot",
            "LeftLeg", "LeftLowerLeg", "LeftFoot");
    private static int checks;

    public static void main(String[] args) throws Exception {
        for (int stride : new int[]{36, 56}) readQuad(stride);
        float[] quad = {0,0,0,0,0, 1,0,0,1,0, 1,1,0,1,1, 0,1,0,0,1};
        float[] clipped = new float[30];
        check(YsmGeometry.clip(quad, 0, -.01f, clipped) == 0, "dry");
        check(YsmGeometry.clip(quad, 0, 1, clipped) == 4, "coplanar edge");
        check(YsmGeometry.clip(quad, 0, .25f, clipped) == 4, "half plane");
        check(clipped[1] == .25f && clipped[4] == .25f && clipped[19] == .25f, "UV interpolation");
        quad[16] = 0;
        check(YsmGeometry.clip(quad, 0, .25f, clipped) == 5, "one corner above");
        quad[16] = quad[6] = 1;
        check(YsmGeometry.clip(quad, 0, .25f, clipped) == 3, "one corner below");
        check(YsmGeometry.validFoot(new Matrix4f().translation(.15f,.2f,-.1f)), "foot");
        check(!YsmGeometry.validFoot(new Matrix4f().scale(0)), "hidden");
        check(!YsmGeometry.validFoot(new Matrix4f().translation(Float.NaN,0,0)), "invalid transform");
        check(!YsmGeometry.validFoot(new Matrix4f().translation(3,0,0)), "remote pivot");
        check(YsmGeometry.shinOffset(2.5f, 11.7f) == 0, "normal ankle preserved");
        check(Float.isNaN(YsmGeometry.shinOffset(-32, -4)), "no usable shin");
        check(Float.isNaN(YsmGeometry.shinOffset(Float.NaN, 5)), "invalid ankle");
        float lift = YsmGeometry.shinOffset(-33.14026f, 3.6342f);
        var mini = new Matrix4f().translation(.16f, 3.6342f / 16, 0).translate(0, lift, 0);
        check(mini.m31() == 1 / 16f && YsmGeometry.validFoot(mini), "shoe attached to the lower leg");
        mini.rotationX((float) Math.PI / 2).translate(0, lift, 0);
        check(Math.abs(mini.m32() - lift) < 1e-6, "animated shin axis");
        var names = Map.of("Root", 1, "DownBody", 2, "LeftLeg", 3, "LeftLowerLeg", 4, "LeftFoot", 5);
        check(YsmGeometry.chain(names, "Left").equals(List.of(1,2,3,4,5)), "ordered path");
        check(YsmGeometry.chain(names, "Right").isEmpty(), "missing limb");
        coplanar();
        adhesion();
        movingContact();
        overlappingContacts();
        visibility();
        materials();
        String ysmJar = args.length > 0 ? args[0] : System.getProperty("ysmJar");
        if (ysmJar != null && !ysmJar.isBlank()) presets(ysmJar);
        System.out.println("YSM geometry checks: " + checks);
    }

    private static void coplanar() {
        float height = .36f;
        // The 2.6.5 fixture previously produced a six-vertex polygon, which was discarded.
        float[] horizontal = {0,.36000007f,0,0,0, 1,.35999963f,0,1,0,
                1,.3600001f,1,1,1, 0,.35999984f,1,0,1};
        float[] out = new float[30];
        check(YsmGeometry.clip(horizontal, 0, height, out) == 4, "camera round-trip");
        check(java.util.Arrays.equals(horizontal, 0, 20, out, 0, 20), "coplanar UV and position");
        for (int i = 1; i < 20; i+=5) horizontal[i] = height + .0001f;
        check(YsmGeometry.clip(horizontal, 0, height, out) == 0, "truly dry plane");
        horizontal[1] = horizontal[6] = height - .0001f;
        check(YsmGeometry.clip(horizontal, 0, height, out) == 4 && out[1] == height,
                "shallow slope still clips");
    }

    private static void movingContact() {
        float[] front = {0,0,0,0,0, 1,0,0,1,0, 1,1,0,1,1, 0,1,0,0,1};
        float[] back = front.clone();
        for (int i = 3; i < 20; i += 5) back[i] += 2;
        var stain = new YsmResidue();
        float[] out = new float[30];
        stain.prepare(front, 20, 1, .125f, true);
        for (int i = 1; i < 20; i += 5) front[i] += 1;
        stain.prepare(front, 20, 1, .125f, true);
        check(stain.clip(front, 0, 0, out) == 4 && out[1] == 1.125f && out[4] == .125f,
                "lifting a shoe while the other still touches must preserve its wet UV edge");
        // YSM can hide the entire front of a shoe when the camera turns around.
        stain.prepare(back, 20, 1, .125f, true);
        for (int i = 1; i < 20; i += 5) back[i] += 2;
        stain.prepare(back, 20, 1, .18f, false);
        check(stain.clip(back, 0, 0, out) == 4 && out[1] == 2.125f && out[4] == .125f,
                "a face first seen after the initial contact can pick up residue");
        stain.prepare(front, 20, 1, .18f, false);
        check(stain.clip(front, 0, 0, out) == 4 && out[1] == 1.125f,
                "a hidden face retains its earlier contact");
    }

    private static void overlappingContacts() {
        float[] face = {0,0,0,0,0, 1,0,0,1,0, 1,1,0,1,1, 0,1,0,0,1};
        var stain = new YsmResidue();
        stain.prepare(face, 20, 1, .25f, true);
        for (int i = 1; i < 20; i += 5) face[i] = 1 - face[i];
        stain.prepare(face, 20, 1, .25f, true);
        float[] out = new float[YsmFaceMask.MAX_POINTS * 5];
        check(stain.layers(0) == 2 && area(stain, face, out) == .5,
                "opposite contacts leave the middle dry");
        for (int i = 1; i < 20; i += 5) face[i] = face[i+2];
        stain.prepare(face, 20, 1, .25f, true);
        check(area(stain, face, out) == .625, "overlap is shaded only once");
        for (int i = 1; i < 20; i += 5) face[i] = .25f;
        stain.prepare(face, 20, 1, .25f, true);
        check(area(stain, face, out) == 1, "a flat landing fills the remaining gap");
        var rolling = new YsmResidue();
        double last = 0;
        for (int k = 0; k <= 80; k++) {
            double angle = k * Math.PI / 40;
            for (int i = 1; i < 20; i += 5) {
                face[i] = (float) (.7 + (face[i+2] - .5) * Math.cos(angle) + (face[i+3] - .5) * Math.sin(angle));
            }
            rolling.prepare(face, 20, 1, .25f, true);
            double next = area(rolling, face, out);
            check(next + 1e-6 >= last && next <= 1.000001 && rolling.layers(0) <= 6,
                    "a rolling contact is bounded, monotone and never double shaded");
            last = next;
        }
        check(last > .35 && last < .6, "a full rotation leaves the dry centre intact");
    }

    private static double area(YsmResidue stain, float[] face, float[] out) {
        double sum = 0;
        for (int layer = 0; layer < stain.layers(0); layer++) {
            int n = stain.clip(face, 0, layer, out);
            double signed = 0;
            for (int i = 0; i < n; i++) {
                int a = i * 5 + 3, b = (i + 1) % n * 5 + 3;
                signed += (double) out[a] * out[b+1] - (double) out[a+1] * out[b];
            }
            sum += Math.abs(signed) / 2;
        }
        return sum;
    }

    private static void visibility() {
        float[] face = {0,0,0,0,0, 1,0,0,1,0, 1,1,0,1,1, 0,1,0,0,1};
        var stain = new YsmResidue();
        stain.prepare(face, 20, 1, .125f, .125f, new byte[]{0});
        stain.prepare(face, 20, 1, .18f, 0, new byte[]{-1});
        check(stain.layers(0) == 0, "invisible parts never pick up a mark");
        stain.prepare(face, 20, 3, .625f, true);
        float[] extra = java.util.Arrays.copyOf(face, 40);
        System.arraycopy(face, 0, extra, 20, 20);
        for (int i = 23; i < 40; i += 5) extra[i] += 2;
        stain.prepare(extra, 40, 3, .54f, .125f, null);
        float[] out = new float[YsmFaceMask.MAX_POINTS * 5];
        check(stain.clip(extra, 0, 0, out) == 4 && out[4] == .625f, "re-entry keeps old depth");
        check(stain.clip(extra, 20, 0, out) == 4 && out[4] == .125f, "new face uses real shallow depth");
        System.arraycopy(face, 0, extra, 20, 20);
        for (int i = 21; i < 40; i += 5) extra[i] += 2;
        stain.prepare(extra, 40, 3, .54f, false);
        check(stain.clip(extra, 20, 0, out) == 0, "new duplicate cannot copy another limb's stain");
        extra[3] += 4;
        stain.prepare(extra, 40, 3, .54f, false);
        check(stain.clip(extra, 20, 0, out) == 0, "culling one copy does not make shared UVs unique");
    }

    private static void adhesion() {
        var stain = new YsmResidue();
        float[] out = new float[30];
        float[] faces = {0,0,0,0,0, 1,0,0,1,0, 1,1,0,1,1, 0,1,0,0,1,
                         0,2,0,2,0, 1,2,0,3,0, 1,3,0,3,1, 0,3,0,2,1};
        double board = YsmResidue.contactDepth("sticky_board", "glue", 1, .08);
        check(YsmResidue.surface(1, 1.8f, board) == .08f, "board depth applies to sole glue");
        check(YsmResidue.contactDepth("sticky_board", "glue", 3, .08) == 0, "deeper retained coating");
        check(YsmResidue.contactDepth("sticky_board", "mud", 1, .08) == 0, "unrelated residue");
        check(YsmResidue.contactDepth("glue", "glue", 1, Double.NaN) == 0, "invalid depth");
        check(YsmResidue.contactDepth("glue", "glue", 2, .42) == .42, "same medium");
        check(YsmResidue.surface(1, 1.8f, .06) == .06f, "shallow contact uses the actual surface");
        check(YsmResidue.surface(3, 1.8f, .625) == .625f, "continuous depth within a tier");
        check(YsmResidue.surface(3, 1.8f, Double.NaN) == 1.8f * 3 / 10, "missing depth");
        check(YsmResidue.surface(3, 1.8f, .2) == 1.8f * 3 / 10, "shallower re-entry");
        stain.prepare(faces, faces.length, 3, .625f, true);
        check(stain.clip(faces, 0, 0, out) == 4 && out[1] == .625f, "in pool");
        for (int i = 1; i < 20; i += 5) {
            faces[i] += 1;       // Lift a stained foot.
            faces[i+20] -= 2;    // Lower an uncoated hand.
        }
        stain.prepare(faces, faces.length, 3, .54f, false);
        check(stain.clip(faces, 0, 0, out) == 4 && out[1] == 1.625f && out[4] == .625f,
                "fractions follow animated geometry");
        check(stain.clip(faces, 20, 0, out) == 0, "dry hand stays clean");
        float[] reordered = new float[40];
        System.arraycopy(faces, 20, reordered, 0, 20);
        System.arraycopy(faces, 0, reordered, 20, 20);
        stain.prepare(reordered, reordered.length, 3, .54f, false);
        check(stain.clip(reordered, 0, 0, out) == 0 && stain.clip(reordered, 20, 0, out) == 4,
                "native reorder");
        stain.prepare(faces, 20, 3, .54f, false);
        check(stain.clip(faces, 0, 0, out) == 4 && out[1] == 1.625f, "first-person subset");
        stain.prepare(faces, 20, 1, .125f, false);
        check(stain.clip(faces, 0, 0, out) == 4 && out[1] == 1.125f, "wash lowers the mark");
        stain.prepare(faces, faces.length, 5, 1.25f, true);
        check(stain.clip(faces, 20, 0, out) == 4, "deeper new contact");
        for (int i = 3; i < 20; i+=5) faces[i+20] = faces[i];
        var repeated = new YsmResidue();
        repeated.prepare(faces, faces.length, 1, .125f, true);
        repeated.prepare(faces, faces.length, 1, .125f, false);
        check(repeated.clip(faces, 0, 0, out) == 0 && repeated.clip(faces, 20, 0, out) == 4,
                "mirrored UVs in the same layout");
        repeated.prepare(faces, 20, 1, .125f, false);
        check(repeated.clip(faces, 0, 0, out) == 0, "ambiguous subset falls back to current height");
        // Removing the head changes the layout. Both mirrored shoes still have the
        // same pair of unique UV neighbours, so the stain must follow the raised one.
        var anchored = new YsmResidue();
        float[] five = new float[5 * 20];
        for (int q = 0; q < 5; q++) {
            System.arraycopy(faces, 20, five, q * 20, 20);
            for (int k = 0; k < 4; k++) five[q*20 + k*5+3] += q == 3 ? 2 : q;
        }
        anchored.prepare(five, five.length, 1, .125f, true);
        float[] four = java.util.Arrays.copyOfRange(five, 20, 100);
        for (int k = 0; k < 4; k++) four[21 + k*5] += 1;
        anchored.prepare(four, four.length, 1, .125f, false);
        check(anchored.clip(four, 20, 0, out) == 4 && out[1] == 1.125f, "anchored pair");
        four[43] += 3;
        anchored.prepare(four, four.length, 1, .125f, false);
        check(anchored.clip(four, 20, 0, out) == 0, "unrelated neighbour invalidates run");
    }

    private static void materials() {
        check(YsmSurface.maskPixel(0, 5, 10, true, 32) == 0, "transparent cutout");
        check(YsmSurface.maskPixel(100, 5, 10, false, 32) >>> 24 == 100, "skin translucency");
        check(YsmSurface.maskPixel(100, 5, 10, true, 16) >>> 24 == 50, "intensity baked once");
        check(YsmSurface.intensity(0) == 0 && YsmSurface.intensity(255) == 32, "intensity endpoints");
        int previous = -1;
        for (int a = 0; a <= 255; a++) {
            int value = YsmSurface.maskPixel(255, 1, 2, false, YsmSurface.intensity(a)) >>> 24;
            if (value < previous || value > 255) throw new AssertionError("non-monotonic fade");
            previous = value;
        }
        check(previous == 255, "fade progression");
        check(YsmSurface.sheen(0x80406080, 0, 0, -1) == 0x80406080, "unlit normal");
        int wet = YsmSurface.sheen(0x80406080, -.38f, .52f, .76f);
        check((wet >>> 24) == 128 && (wet & 255) > 128, "wet glint preserves alpha");
    }

    private static void readQuad(int stride) {
        int start = 3 * stride;
        ByteBuffer source = ByteBuffer.allocate(7 * stride).order(ByteOrder.nativeOrder());
        for (int i = 0; i < 4; i++) {
            int a = start + i * stride;
            source.putFloat(a, 5 + i).putFloat(a+4, 2).putFloat(a+8, -4);
            source.putFloat(a+16, .5f).putFloat(a+20, i);
        }
        var inverse = new Matrix4f().translation(-5,-2,4);
        float[] out = new float[20];
        check(YsmGeometry.copy(source, start, 4, stride, 16, inverse, out), "entity batch");
        check(source.position() == 0 && out[0] == 0 && out[15] == 3 && out[16] == 0
                && out[17] == 0 && out[18] == .5f && out[19] == 3, "offset, inverse and UV");
        check(!YsmGeometry.copy(source, start, 3, stride, 16, inverse, out), "partial face");
        check(!YsmGeometry.copy(source, start+1, 4, stride, 16, inverse, out), "truncated");
        check(!YsmGeometry.copy(source, start, 4, stride, stride-4, inverse, out), "bad UV");
        source.putFloat(start, Float.NaN);
        check(!YsmGeometry.copy(source, start, 4, stride, 16, inverse, out), "bad position");
    }

    // Optional local fixture. Only parse published model JSON, never execute the mod.
    private static void presets(String path) throws Exception {
        int models = 0;
        int articulatedModels = 0;
        int wineFoxModels = 0;
        try (ZipFile jar = new ZipFile(path)) {
            for (var entry : jar.stream().filter(e -> e.getName().startsWith("assets/yes_steve_model/builtin/")
                    && e.getName().endsWith("/models/main.json")).toList()) {
                int cubes = 0;
                var bones = new HashMap<String, String>();
                var parents = new HashMap<String, String>();
                try (var reader = new InputStreamReader(jar.getInputStream(entry), StandardCharsets.UTF_8)) {
                    var geometry = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("minecraft:geometry");
                    for (var bone : geometry.get(0).getAsJsonObject().getAsJsonArray("bones")) {
                        var obj = bone.getAsJsonObject();
                        String name = obj.get("name").getAsString();
                        if (obj.has("cubes")) cubes += obj.getAsJsonArray("cubes").size();
                        bones.put(name, name);
                        if (obj.has("parent")) parents.put(name, obj.get("parent").getAsString());
                    }
                }
                for (String side : List.of("Right", "Left")) {
                    var expected = new ArrayList<String>();
                    for (String key = side + "Foot"; key != null; key = parents.get(key)) {
                        if (expected.contains(key)) throw new AssertionError("cyclic bones");
                        expected.add(0, key);
                    }
                    check(YsmGeometry.chain(bones, side).equals(expected), entry.getName() + " " + side);
                }
                for (String required : ARTICULATED_STRUGGLE_BONES) {
                    check(bones.containsKey(required),
                            "missing articulated struggle core bone " + required + ": " + entry.getName());
                }
                articulatedModels++;
                if (entry.getName().startsWith("assets/yes_steve_model/builtin/wine_fox/")) {
                    wineFoxModels++;
                }
                check(cubes > 0 && cubes * 24L <= YsmGeometry.MAX_VERTICES, "mesh budget: " + entry.getName());
                models++;
            }
        }
        check(models == 27, "2.6.5 built-in models");
        check(wineFoxModels == 22, "2.6.5 wine_fox built-in models");
        check(articulatedModels == models, "100% articulated struggle core bone coverage");
        System.out.println("YSM 2.6.5 preset paths: " + models * 2);
        System.out.println("YSM 2.6.5 articulated struggle presets: " + articulatedModels + "/" + models
                + " (" + ARTICULATED_STRUGGLE_BONES.size() + " core bones)");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
        checks++;
    }
}
