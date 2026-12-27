package dev.theosis.corecraft.client.renderer;

import dev.theosis.corecraft.client.BedrockEntityAssets;
import mod.azure.azurelib.common.simple.AzSimple;
import mod.azure.azurelib.common.simple.AzSimpleConfig;
import mod.azure.azurelib.common.simple.AzSimpleEntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/**
 * AzureLib renderer for source-derived Bedrock geometry, textures, and animation definitions.
 * Only direct animation aliases are exposed; Bedrock render-controller/Molang scripts remain metadata.
 */
public final class BedrockEntityRenderer<T extends Entity> extends AzSimpleEntityRenderer<T> {
    public BedrockEntityRenderer(EntityRendererProvider.Context context, String entityId) {
        super(context, createConfig(entityId));
    }

    private static <T extends Entity> AzSimpleConfig.EntityBuilder<T> createConfig(String entityId) {
        BedrockEntityAssets.Asset asset = BedrockEntityAssets.getAsset(entityId);
        AzSimpleConfig.EntityBuilder<T> builder = AzSimple.<T>entity(ResourceLocation.fromNamespaceAndPath("corecraft", entityId))
            .model(BedrockEntityAssets::modelLocation)
            .texture(BedrockEntityAssets::textureLocation)
            .shadow(0.5F);

        if (!asset.animationFiles().isEmpty()) {
            builder.animations(asset.animationFiles().get(0));
            if (asset.animationFiles().size() > 1) {
                ResourceLocation[] additional = asset.animationFiles().subList(1, asset.animationFiles().size())
                    .toArray(ResourceLocation[]::new);
                builder.additionalAnimations(additional);
            }
        }
        if (asset.idleAnimation() != null) {
            builder.idle(asset.idleAnimation());
        }
        if (asset.walkAnimation() != null) {
            builder.walk(asset.walkAnimation());
        }
        if (asset.deathAnimation() != null) {
            builder.death(asset.deathAnimation());
        }
        for (String animationName : asset.animationNames()) {
            builder.animation(animationName);
        }
        return builder;
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return BedrockEntityAssets.textureLocation(entity);
    }
}
