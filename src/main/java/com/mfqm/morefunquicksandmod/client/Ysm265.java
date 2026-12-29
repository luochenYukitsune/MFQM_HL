package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.CompatMath;
import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.capabilities.Capability;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Reflection confined to the public members of the 2.6.5 Forge release. No YSM types in signatures. */
final class Ysm265 {
    static final String PREFIX = "com.elfmcys.yesstevemodel.";
    private static final String FIRST = "Oo0Oo0o00O00Oo0OOoOOoooo";
    private static final String SECOND = "o0OOooo0o0OO00OoOOOo0o0O";
    private static final String THIRD = "O00OOOooOoooOoo0o0o0oO0O";
    private static final String FOURTH = "oOOOo0OOO0ooooo0O00OO0o0";
    private static final String FIFTH = "OOOOo0O0oO0OOo0O0O0Oo0O0";
    private final Capability<?> key;
    private final Method available, active;
    private final ForgeConfigSpec.BooleanValue hideSelf, hideOthers, hideHands;

    Ysm265() throws ReflectiveOperationException {
        available = type("YesSteveModel").getMethod("isAvailable");
        key = (Capability<?>) type("O0OooOo0oOOoOoOoOooO000o").getField(FIRST).get(null);
        active = type("o0OOO0o0o0OOo000oO00o00O").getMethod("o0ooooOo0o000OOo0oO00OoO");
        Class<?> config = type("OoOoOOoOOoOo0OooOOoO00Oo");
        hideSelf = flag(config, THIRD);
        hideOthers = flag(config, FOURTH);
        hideHands = flag(config, FIFTH);
    }

    private static Class<?> type(String name) throws ClassNotFoundException {
        return Class.forName(PREFIX + name, false, Ysm265.class.getClassLoader());
    }

    private static ForgeConfigSpec.BooleanValue flag(Class<?> config, String name) throws ReflectiveOperationException {
        return (ForgeConfigSpec.BooleanValue) config.getField(name).get(null);
    }

    Object model(AbstractClientPlayer player, boolean self, boolean hands) throws ReflectiveOperationException {
        if (!(boolean) available.invoke(null) || (self ? hideSelf : hideOthers).get()
                || (hands && hideHands.get())) return null;
        Object capability = player.getCapability(key).orElse(null);
        return capability != null && (boolean) active.invoke(capability) ? capability : null;
    }

    record Body(Object state, Object mesh, ResourceLocation texture) {}

    // Resolve the mesh, bone helpers and player detection independently.
    static final class BodyAccess {
        private final Method state, mesh, texture;

        BodyAccess() throws ReflectiveOperationException {
            Class<?> model = type("o0OOO0o0o0OOo000oO00o00O");
            state = model.getMethod("OOOoOO000000o0o0oOooo0o0");
            texture = model.getMethod("b_");
            mesh = state.getReturnType().getMethod(FOURTH);
        }

        Body body(Object model) throws ReflectiveOperationException {
            Object pose = state.invoke(model);
            return pose == null ? null : new Body(pose, mesh.invoke(pose), (ResourceLocation) texture.invoke(model));
        }
    }

    static final class Skeleton {
        private final Method bones, name, pivotY, apply;
        private final Map<Object, Legs> paths = new WeakHashMap<>();
        private record Leg(List<Object> path, float offset) {}
        private record Legs(Leg right, Leg left) {}

        Skeleton(BodyAccess access) throws ReflectiveOperationException {
            bones = access.state.getReturnType().getMethod(THIRD);
            var bone = type("Oo0o00oOOo0OO000000O0oO0");
            name = bone.getMethod("oOOo0Ooo0oOoo0O0OOOOo0oo");
            pivotY = bone.getMethod("O0OooOo0oOOoOoOoOooO000o");
            apply = type("o000OO00oooOo00000ooo0Oo").getMethod(FIRST, PoseStack.class, List.class);
        }

        // The Java pose exposes named bones but not arbitrary parent links. Only use the
        // humanoid chains present in the distributed presets. Never guess missing limbs.
        private Legs resolve(Object pose) throws ReflectiveOperationException {
            var map = (Map<?, ?>) bones.invoke(pose);
            if (map.size() > 4096) return new Legs(null, null);
            var named = new HashMap<String, Object>();
            for (Object bone : map.values()) named.put((String) name.invoke(bone), bone);
            return new Legs(leg(named, "Right"), leg(named, "Left"));
        }

        private Leg leg(Map<String, Object> named, String side) throws ReflectiveOperationException {
            var path = YsmGeometry.chain(named, side);
            if (path.isEmpty()) return null;
            int last = path.size() - 1;
            float foot = (float) pivotY.invoke(path.get(last));
            float knee = (float) pivotY.invoke(path.get(last - 1));
            float offset = YsmGeometry.shinOffset(foot, knee);
            if (!Float.isFinite(offset)) return null;
            return offset == 0 ? new Leg(path, 0) : new Leg(path.subList(0, last), offset);
        }

        Matrix4f[] feet(Body body, Matrix4f modelToPlayer) throws ReflectiveOperationException {
            Legs legs = paths.get(body.state());
            if (legs == null) {
                legs = resolve(body.state());
                paths.put(body.state(), legs);
            }
            if (legs.right() == null || legs.left() == null) return null;
            Matrix4f[] frames = new Matrix4f[2];
            for (int side = 0; side < 2; side++) {
                PoseStack pose = new PoseStack();
                Leg leg = side == 0 ? legs.right() : legs.left();
                if ((boolean) apply.invoke(null, pose, leg.path())) return null;
                frames[side] = new Matrix4f(modelToPlayer).mul(pose.last().pose());
                if (leg.offset() != 0) frames[side].translate(0, leg.offset(), 0);
                if (!YsmGeometry.validFoot(frames[side])) return null;
            }
            return frames;
        }
    }

    static final class SavedPose {
        private record Entry(Object bone, float rotX, float rotY, float rotZ, float posY) {}

        private final BoneRig rig;
        private final Entry[] entries;
        private boolean restored;

        private SavedPose(BoneRig rig, List<Entry> entries) {
            this.rig = rig;
            this.entries = entries.toArray(new Entry[0]);
        }

        void restore() throws ReflectiveOperationException {
            if (restored) return;
            restored = true;
            ReflectiveOperationException firstReflective = null;
            RuntimeException firstRuntime = null;
            for (Entry entry : entries) {
                try {
                    rig.writeBone(entry.bone(), entry.rotX(), entry.rotY(), entry.rotZ(), entry.posY());
                } catch (ReflectiveOperationException failure) {
                    if (firstReflective == null) firstReflective = failure;
                } catch (RuntimeException failure) {
                    if (firstRuntime == null) firstRuntime = failure;
                }
            }
            if (firstReflective != null) throw firstReflective;
            if (firstRuntime != null) throw firstRuntime;
        }
    }

    static final class BoneRig {
        private static final String[] ALL_BODY_ALIASES = {"AllBody", "MAllBody", "MAllbody", "RootAll"};
        private static final String[] UP_BODY_FALLBACK_ALIASES = {"Body", "Torso", "Waist"};
        private static final String[] UPPER_BODY_ALIASES = {"UpperBody", "UpperTorso"};
        private static final String[] HEAD_ALIASES = {"Head", "MHead", "AllHead"};
        private static final String[] RIGHT_ARM_ALIASES = {"RightArm", "right_arm", "ArmRight", "RightUpperArm"};
        private static final String[] RIGHT_FOREARM_ALIASES = {
                "RightForeArm", "right_forearm", "RightArmLower", "RightLowerArm", "RightElbow"
        };
        private static final String[] RIGHT_HAND_ALIASES = {"RightHand", "right_hand", "RightWrist"};
        private static final String[] LEFT_ARM_ALIASES = {"LeftArm", "left_arm", "ArmLeft", "LeftUpperArm"};
        private static final String[] LEFT_FOREARM_ALIASES = {
                "LeftForeArm", "left_forearm", "LeftArmLower", "LeftLowerArm", "LeftElbow"
        };
        private static final String[] LEFT_HAND_ALIASES = {"LeftHand", "left_hand", "LeftWrist"};
        private static final String[] RIGHT_LEG_ALIASES = {
                "RightLeg", "right_leg", "LegRight", "RightThigh", "RightUpperLeg"
        };
        private static final String[] RIGHT_LOWER_LEG_ALIASES = {
                "RightLowerLeg", "right_lower_leg", "RightLegLower", "RightShin", "RightCalf", "RightKnee"
        };
        private static final String[] RIGHT_FOOT_ALIASES = {"RightFoot", "right_foot", "RightShoe", "RightAnkle"};
        private static final String[] LEFT_LEG_ALIASES = {
                "LeftLeg", "left_leg", "LegLeft", "LeftThigh", "LeftUpperLeg"
        };
        private static final String[] LEFT_LOWER_LEG_ALIASES = {
                "LeftLowerLeg", "left_lower_leg", "LeftLegLower", "LeftShin", "LeftCalf", "LeftKnee"
        };
        private static final String[] LEFT_FOOT_ALIASES = {"LeftFoot", "left_foot", "LeftShoe", "LeftAnkle"};

        private final Method bones, name, getRotX, setRotX, getRotY, setRotY, getRotZ, setRotZ, getPosY, setPosY, bindRot;
        private final Map<Object, Rig> rigs = new WeakHashMap<>();

        private record Rig(
                Object allBody,
                Object upBody,
                Object upperBody,
                Object head,
                Object rightArm,
                Object rightForeArm,
                Object rightHand,
                Object leftArm,
                Object leftForeArm,
                Object leftHand,
                Object rightLeg,
                Object rightLowerLeg,
                Object rightFoot,
                Object leftLeg,
                Object leftLowerLeg,
                Object leftFoot
        ) {
            private static final Rig EMPTY = new Rig(
                    null, null, null, null,
                    null, null, null, null, null, null,
                    null, null, null, null, null, null
            );

            boolean supported() {
                return rightArm != null && leftArm != null && rightLeg != null && leftLeg != null;
            }
        }

        BoneRig(BodyAccess access) throws ReflectiveOperationException {
            bones = access.state.getReturnType().getMethod(THIRD);
            Class<?> bone = type("Oo0o00oOOo0OO000000O0oO0");
            name = bone.getMethod("oOOo0Ooo0oOoo0O0OOOOo0oo");
            getRotX = bone.getMethod(FIRST);
            setRotX = bone.getMethod(FIRST, float.class);
            getRotY = bone.getMethod(SECOND);
            setRotY = bone.getMethod(SECOND, float.class);
            getRotZ = bone.getMethod(THIRD);
            setRotZ = bone.getMethod(THIRD, float.class);
            getPosY = bone.getMethod(FIFTH);
            setPosY = bone.getMethod(FIFTH, float.class);
            bindRot = bone.getMethod("OO0ooO00OoO00o0OO0OOooO0");
        }

        boolean supports(Body body) throws ReflectiveOperationException {
            if (body == null || body.state() == null) return false;
            return rig(body).supported();
        }

        SavedPose apply(Body body, YsmBonePose.Frame frame, boolean preserveArms) throws ReflectiveOperationException {
            double armScale = preserveArms ? 0.0 : 1.0;
            return apply(body, frame, armScale, armScale);
        }

        SavedPose apply(Body body, YsmBonePose.Frame frame, double rightArmScale, double leftArmScale)
                throws ReflectiveOperationException {
            if (body == null || body.state() == null || frame == null || frame.isZero()) return null;
            Rig rig = rig(body);
            if (!rig.supported()) return null;

            double weight = CompatMath.clamp(frame.weight(), 0.0, 1.0);
            double rightArmWeight = weight * clampArmScale(rightArmScale);
            double leftArmWeight = weight * clampArmScale(leftArmScale);
            List<SavedPose.Entry> saved = new ArrayList<>(16);
            try {
                if (rig.allBody != null && Double.isFinite(frame.allBodyPosY())) {
                    float rawCurPosY = (float) getPosY.invoke(rig.allBody);
                    float safeCurPosY = finiteOrZero(rawCurPosY);
                    if (Math.abs(frame.allBodyPosY()) > 1.0e-7
                            || (weight > 1.0e-4 && Math.abs(safeCurPosY) > 1.0e-4)) {
                        SavedPose.Entry cur = snapshot(rig.allBody, saved);
                        float blendedPosY = YsmBonePose.blendPosY(cur.posY(), frame.allBodyPosY(), weight);
                        setPosY.invoke(rig.allBody, safeFloat(blendedPosY, cur.posY()));
                    }
                }

                if (rig.upperBody != null) {
                    if (rig.upBody != null) {
                        applyTarget(rig.upBody, frame.upBody(), weight, saved);
                        applyTarget(rig.upperBody, frame.upperBody(), weight, saved);
                    } else {
                        applyCombinedTarget(rig.upperBody, frame.upBody(), frame.upperBody(), weight, saved);
                    }
                } else if (rig.upBody != null) {
                    applyCombinedTarget(rig.upBody, frame.upBody(), frame.upperBody(), weight, saved);
                }

                applyAdditive(rig.head, frame.headAdditive(), weight, saved);

                if (rightArmWeight > 1.0e-4) {
                    applyShoulder(rig.rightArm, frame.rightArm(), rightArmWeight, saved);
                    applyTarget(rig.rightForeArm, frame.rightForeArm(), rightArmWeight, saved);
                    applyTarget(rig.rightHand, frame.rightHand(), rightArmWeight, saved);
                }
                if (leftArmWeight > 1.0e-4) {
                    applyShoulder(rig.leftArm, frame.leftArm(), leftArmWeight, saved);
                    applyTarget(rig.leftForeArm, frame.leftForeArm(), leftArmWeight, saved);
                    applyTarget(rig.leftHand, frame.leftHand(), leftArmWeight, saved);
                }

                applyTarget(rig.rightLeg, frame.rightLeg(), weight, saved);
                applyTarget(rig.rightLowerLeg, frame.rightLowerLeg(), weight, saved);
                applyTarget(rig.rightFoot, frame.rightFoot(), weight, saved);
                applyTarget(rig.leftLeg, frame.leftLeg(), weight, saved);
                applyTarget(rig.leftLowerLeg, frame.leftLowerLeg(), weight, saved);
                applyTarget(rig.leftFoot, frame.leftFoot(), weight, saved);

                return saved.isEmpty() ? null : new SavedPose(this, saved);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
                if (!saved.isEmpty()) {
                    try {
                        new SavedPose(this, saved).restore();
                    } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                        // Best-effort rollback of partially mutated bones before propagating failure.
                    }
                }
                throw failure;
            }
        }

        private static double clampArmScale(double scale) {
            return Double.isFinite(scale) ? CompatMath.clamp(scale, 0.0, 1.0) : 0.0;
        }

        private Rig rig(Body body) throws ReflectiveOperationException {
            Object state = body.state();
            Rig rig = rigs.get(state);
            if (rig == null) {
                rig = resolve(state);
                rigs.put(state, rig);
            }
            return rig;
        }

        private Rig resolve(Object pose) throws ReflectiveOperationException {
            var map = (Map<?, ?>) bones.invoke(pose);
            if (map == null || map.size() > 4096) return Rig.EMPTY;
            var exact = new HashMap<String, Object>(map.size());
            var normalized = new HashMap<String, Object>(map.size());
            for (Object bone : map.values()) {
                if (bone == null) continue;
                String boneName = (String) name.invoke(bone);
                if (boneName == null || boneName.isEmpty() || isIgnoredBoneName(boneName)) continue;
                exact.putIfAbsent(boneName, bone);
                String key = normalizeBoneName(boneName);
                if (!key.isEmpty()) normalized.putIfAbsent(key, bone);
            }
            Object standardUpBody = findBone(exact, normalized, "UpBody");
            Object upBody = standardUpBody != null ? standardUpBody : findBone(exact, normalized, UP_BODY_FALLBACK_ALIASES);
            // Skip "Chest" on standard single-torso UpBody models where it is often decorative/bust geometry.
            Object upperBody = findBone(exact, normalized, UPPER_BODY_ALIASES);
            if (upperBody == null && standardUpBody == null) {
                upperBody = findBone(exact, normalized, "Chest");
            }
            return new Rig(
                    findBone(exact, normalized, ALL_BODY_ALIASES),
                    upBody,
                    upperBody,
                    findBone(exact, normalized, HEAD_ALIASES),
                    findBone(exact, normalized, RIGHT_ARM_ALIASES),
                    findBone(exact, normalized, RIGHT_FOREARM_ALIASES),
                    findBone(exact, normalized, RIGHT_HAND_ALIASES),
                    findBone(exact, normalized, LEFT_ARM_ALIASES),
                    findBone(exact, normalized, LEFT_FOREARM_ALIASES),
                    findBone(exact, normalized, LEFT_HAND_ALIASES),
                    findBone(exact, normalized, RIGHT_LEG_ALIASES),
                    findBone(exact, normalized, RIGHT_LOWER_LEG_ALIASES),
                    findBone(exact, normalized, RIGHT_FOOT_ALIASES),
                    findBone(exact, normalized, LEFT_LEG_ALIASES),
                    findBone(exact, normalized, LEFT_LOWER_LEG_ALIASES),
                    findBone(exact, normalized, LEFT_FOOT_ALIASES)
            );
        }

        private static Object findBone(Map<String, Object> exact, Map<String, Object> normalized, String... aliases) {
            for (String alias : aliases) {
                Object direct = exact.get(alias);
                if (direct != null) return direct;
                Object folded = normalized.get(normalizeBoneName(alias));
                if (folded != null) return folded;
            }
            return null;
        }

        private static boolean isIgnoredBoneName(String boneName) {
            if (boneName.endsWith("2")) return true;
            return boneName.toLowerCase(Locale.ROOT).contains("locator");
        }

        private static String normalizeBoneName(String boneName) {
            String lower = boneName.toLowerCase(Locale.ROOT);
            StringBuilder sb = new StringBuilder(lower.length());
            for (int i = 0; i < lower.length(); i++) {
                char c = lower.charAt(i);
                if (c == '_' || c == '-' || Character.isWhitespace(c)) continue;
                sb.append(c);
            }
            return sb.toString();
        }

        private SavedPose.Entry snapshot(Object bone, List<SavedPose.Entry> saved) throws ReflectiveOperationException {
            float rotX = (float) getRotX.invoke(bone);
            float rotY = (float) getRotY.invoke(bone);
            float rotZ = (float) getRotZ.invoke(bone);
            float posY = (float) getPosY.invoke(bone);
            SavedPose.Entry entry = new SavedPose.Entry(bone, rotX, rotY, rotZ, posY);
            saved.add(entry);
            return entry;
        }

        private Vector3f readBindRot(Object bone) throws ReflectiveOperationException {
            Object raw = bindRot.invoke(bone);
            return raw instanceof Vector3f v ? v : null;
        }

        private void applyCombinedTarget(Object bone, YsmBonePose.Vec3 first, YsmBonePose.Vec3 second,
                                         double weight, List<SavedPose.Entry> saved) throws ReflectiveOperationException {
            double x = (first != null ? first.x() : 0.0) + (second != null ? second.x() : 0.0);
            double y = (first != null ? first.y() : 0.0) + (second != null ? second.y() : 0.0);
            double z = (first != null ? first.z() : 0.0) + (second != null ? second.z() : 0.0);
            applyTarget(bone, x, y, z, weight, saved);
        }

        private void applyTarget(Object bone, YsmBonePose.Vec3 target, double weight,
                                 List<SavedPose.Entry> saved) throws ReflectiveOperationException {
            if (bone == null || target == null) return;
            applyTarget(bone, target.x(), target.y(), target.z(), weight, saved);
        }

        private void applyTarget(Object bone, double targetX, double targetY, double targetZ,
                                 double weight, List<SavedPose.Entry> saved) throws ReflectiveOperationException {
            if (bone == null) return;
            SavedPose.Entry cur = snapshot(bone, saved);
            Vector3f bind = readBindRot(bone);
            float bindX = bind != null ? finiteOrZero(bind.x) : 0.0F;
            float bindY = bind != null ? finiteOrZero(bind.y) : 0.0F;
            float bindZ = bind != null ? finiteOrZero(bind.z) : 0.0F;
            setRotX.invoke(bone, safeFloat(YsmBonePose.blendToTarget(cur.rotX(), bindX, targetX, weight), cur.rotX()));
            setRotY.invoke(bone, safeFloat(YsmBonePose.blendToTarget(cur.rotY(), bindY, targetY, weight), cur.rotY()));
            setRotZ.invoke(bone, safeFloat(YsmBonePose.blendToTarget(cur.rotZ(), bindZ, targetZ, weight), cur.rotZ()));
        }

        private void applyShoulder(Object bone, YsmBonePose.Vec3 target, double weight,
                                   List<SavedPose.Entry> saved) throws ReflectiveOperationException {
            if (bone == null || target == null) return;
            SavedPose.Entry cur = snapshot(bone, saved);
            Vector3f bind = readBindRot(bone);
            float bindX = bind != null ? finiteOrZero(bind.x) : 0.0F;
            float bindY = bind != null ? finiteOrZero(bind.y) : 0.0F;
            float bindZ = bind != null ? finiteOrZero(bind.z) : 0.0F;
            float nextX = safeFloat(YsmBonePose.blendToTarget(cur.rotX(), bindX, target.x(), weight), cur.rotX());
            float nextY = safeFloat(YsmBonePose.blendToTarget(cur.rotY(), bindY, target.y(), weight), cur.rotY());
            float nextZ = safeFloat(
                    YsmBonePose.blendShoulderZ(cur.rotZ(), bindZ, bindX + target.x(), target.z(), weight),
                    cur.rotZ());
            setRotX.invoke(bone, nextX);
            setRotY.invoke(bone, nextY);
            setRotZ.invoke(bone, nextZ);
        }

        private void applyAdditive(Object bone, YsmBonePose.Vec3 delta, double weight,
                                   List<SavedPose.Entry> saved) throws ReflectiveOperationException {
            if (bone == null || delta == null) return;
            SavedPose.Entry cur = snapshot(bone, saved);
            setRotX.invoke(bone, safeFloat(YsmBonePose.blendAdditive(cur.rotX(), delta.x(), weight), cur.rotX()));
            setRotY.invoke(bone, safeFloat(YsmBonePose.blendAdditive(cur.rotY(), delta.y(), weight), cur.rotY()));
            setRotZ.invoke(bone, safeFloat(YsmBonePose.blendAdditive(cur.rotZ(), delta.z(), weight), cur.rotZ()));
        }

        private void writeBone(Object bone, float rotX, float rotY, float rotZ, float posY)
                throws ReflectiveOperationException {
            setRotX.invoke(bone, rotX);
            setRotY.invoke(bone, rotY);
            setRotZ.invoke(bone, rotZ);
            setPosY.invoke(bone, posY);
        }

        private static float finiteOrZero(float value) {
            return Float.isFinite(value) ? value : 0.0F;
        }

        private static float safeFloat(float candidate, float fallback) {
            return Float.isFinite(candidate) ? candidate : fallback;
        }
    }
}
