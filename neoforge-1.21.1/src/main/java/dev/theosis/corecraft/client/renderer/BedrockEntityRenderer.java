package dev.theosis.corecraft.client.renderer;

import dev.theosis.corecraft.client.BedrockEntityAssets;
import mod.azure.azurelib.common.render.entity.AzEntityRenderer;
import mod.azure.azurelib.common.render.entity.AzEntityRendererConfig;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/** AzureLib renderer for geometry and textures exported from Core Craft's Bedrock RP. */
public final class BedrockEntityRenderer<T extends Entity> extends AzEntityRenderer<T> {
    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return BedrockEntityAssets.textureLocation(entity);
    }

    public BedrockEntityRenderer(EntityRendererProvider.Context context) {
        super(
            AzEntityRendererConfig.<T>builder(
                BedrockEntityAssets::modelLocation,
                BedrockEntityAssets::textureLocation
            ).setShadowRadius(0.5F).build(),
            context
        );
    }
}
