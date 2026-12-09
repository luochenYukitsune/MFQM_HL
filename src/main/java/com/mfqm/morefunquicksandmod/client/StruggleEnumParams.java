package com.mfqm.morefunquicksandmod.client;

import net.minecraft.client.model.HumanoidModel;

/** Client-only ArmPose extension; the common entry point never loads model classes. */
public final class StruggleEnumParams {
    public static final HumanoidModel.ArmPose STRUGGLE = HumanoidModel.ArmPose.create(
            "MFQM_STRUGGLE", false, (model, entity, arm) -> StruggleClient.apply(model, entity));

    private StruggleEnumParams() {}
}
