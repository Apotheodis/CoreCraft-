package dev.theosis.corecraft.client.renderer;

import dev.theosis.corecraft.client.model.AnimatedSoldierAnimator;
import dev.theosis.corecraft.entity.AnimatedSoldier;
import mod.azure.azurelib.common.render.entity.AzEntityRenderer;
import mod.azure.azurelib.common.render.entity.AzEntityRendererConfig;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

public final class AnimatedSoldierRenderer extends AzEntityRenderer<AnimatedSoldier> {
    private static final ResourceLocation GEO = ResourceLocation.fromNamespaceAndPath("corecraft", "geo/animated_soldier.geo.json");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("corecraft", "textures/entity/animated_soldier.png");

    @Override
    public ResourceLocation getTextureLocation(AnimatedSoldier entity) {
        return TEXTURE;
    }

    public AnimatedSoldierRenderer(EntityRendererProvider.Context context) {
        super(
            AzEntityRendererConfig.<AnimatedSoldier>builder(GEO, TEXTURE)
                .setAnimatorProvider(AnimatedSoldierAnimator::new)
                .setShadowRadius(0.5F)
                .build(),
            context
        );
    }
}
