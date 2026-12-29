package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.CompatMath;
import com.mfqm.morefunquicksandmod.network.ModNetworking;

/** Packet sending remains in the client package, which the dedicated server never loads. */
public final class ClientNetworking {
    public static void sendInput(boolean jump, boolean sneak, boolean moving) {
        sendInput(jump, sneak, moving, moving ? 1 : 0, 0, false);
    }

    public static void sendInput(boolean jump, boolean sneak, boolean moving, int moveForward, int moveStrafe, boolean sprint) {
        ModNetworking.sendToServer(new ModNetworking.InputPayload(
                jump,
                sneak,
                moving,
                (byte) CompatMath.clamp(moveForward, -1, 1),
                (byte) CompatMath.clamp(moveStrafe, -1, 1),
                sprint
        ));
    }

    public static void sendStruggle() {
        ModNetworking.sendToServer(new ModNetworking.StrugglePayload());
    }

    public static void sendControl(int entityId, int action) {
        ModNetworking.sendToServer(new ModNetworking.ControlPayload(entityId, action));
    }

    private ClientNetworking() {}
}
