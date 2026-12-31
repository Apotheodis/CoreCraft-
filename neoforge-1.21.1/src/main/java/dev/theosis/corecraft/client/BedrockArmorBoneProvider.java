package dev.theosis.corecraft.client;

import mod.azure.azurelib.common.model.AzBakedModel;
import mod.azure.azurelib.common.model.AzBone;
import mod.azure.azurelib.common.render.armor.bone.AzArmorBoneProvider;

/** Maps the source pack's humanoid bone names onto AzureLib's armor slots. */
public final class BedrockArmorBoneProvider implements AzArmorBoneProvider {
    private static AzBone bone(AzBakedModel model, String name) {
        return model.getBoneOrNull(name).orElse(null);
    }

    @Override public AzBone getHeadBone(AzBakedModel model) { return bone(model, "head"); }
    @Override public AzBone getBodyBone(AzBakedModel model) { return bone(model, "body"); }
    @Override public AzBone getRightArmBone(AzBakedModel model) { return bone(model, "rightArm"); }
    @Override public AzBone getLeftArmBone(AzBakedModel model) { return bone(model, "leftArm"); }
    @Override public AzBone getRightLegBone(AzBakedModel model) { return bone(model, "rightLeg"); }
    @Override public AzBone getLeftLegBone(AzBakedModel model) { return bone(model, "leftLeg"); }
    @Override public AzBone getRightBootBone(AzBakedModel model) { return bone(model, "rightLeg"); }
    @Override public AzBone getLeftBootBone(AzBakedModel model) { return bone(model, "leftLeg"); }
    @Override public AzBone getWaistBone(AzBakedModel model) { return bone(model, "waist"); }
}
