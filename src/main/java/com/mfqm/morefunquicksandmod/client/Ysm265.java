package com.mfqm.morefunquicksandmod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.capabilities.Capability;
import org.joml.Matrix4f;

/** Reflection confined to the public members of the 2.6.5 Forge release. No YSM types in signatures. */
final class Ysm265 {
    static final String PREFIX = "com.elfmcys.yesstevemodel.";
    private static final String FIRST = "Oo0Oo0o00O00Oo0OOoOOoooo";
    private static final String THIRD = "O00OOOooOoooOoo0o0o0oO0O";
    private static final String FOURTH = "oOOOo0OOO0ooooo0O00OO0o0";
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
        hideHands = flag(config, "OOOOo0O0oO0OOo0O0O0Oo0O0");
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
}
