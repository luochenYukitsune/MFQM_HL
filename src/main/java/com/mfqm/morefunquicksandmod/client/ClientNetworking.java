package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.network.ModNetworking;

/** Packet sending remains in the client package, which the dedicated server never loads. */
public final class ClientNetworking {
    public static void sendInput(boolean jump, boolean sneak, boolean moving) {
        ModNetworking.sendToServer(new ModNetworking.InputPayload(jump, sneak, moving));
    }

    public static void sendStruggle() {
        ModNetworking.sendToServer(new ModNetworking.StrugglePayload());
    }

    public static void sendControl(int entityId, int action) {
        ModNetworking.sendToServer(new ModNetworking.ControlPayload(entityId, action));
    }

    private ClientNetworking() {}
}
