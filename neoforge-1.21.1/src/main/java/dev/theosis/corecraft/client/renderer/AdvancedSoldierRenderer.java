package dev.theosis.corecraft.client.renderer;

import dev.theosis.corecraft.entity.AdvancedSoldier;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

/**
 * Temporary humanoid renderer until the Bedrock soldier model is converted.
 * Uses the vanilla player texture so a missing custom texture cannot crash the client.
 */
public final class AdvancedSoldierRenderer extends HumanoidMobRenderer<AdvancedSoldier, HumanoidModel<AdvancedSoldier>> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("minecraft", "textures/entity/player/wide/steve.png");

    public AdvancedSoldierRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
    }

    @Override
    public ResourceLocation getTextureLocation(AdvancedSoldier entity) {
        return TEXTURE;
    }
}
