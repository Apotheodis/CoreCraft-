package dev.theosis.corecraft.client.renderer;

import dev.theosis.corecraft.entity.CoreCraftEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

/**
 * Safe fallback renderer for generic catalog entities: vanilla humanoid model +
 * player texture, so a missing custom texture/model cannot crash the client.
 */
public final class CoreCraftEntityRenderer extends HumanoidMobRenderer<CoreCraftEntity, HumanoidModel<CoreCraftEntity>> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("minecraft", "textures/entity/player/wide/steve.png");

    public CoreCraftEntityRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
    }

    @Override
    public ResourceLocation getTextureLocation(CoreCraftEntity entity) {
        return TEXTURE;
    }
}
