package dev.theosis.corecraft.client.model;

import dev.theosis.corecraft.entity.AnimatedSoldier;
import mod.azure.azurelib.model.GeoModel;
import net.minecraft.resources.ResourceLocation;

public class AnimatedSoldierModel extends GeoModel<AnimatedSoldier> {
    @Override
    public ResourceLocation getModelResource(AnimatedSoldier object) {
        return new ResourceLocation("corecraft", "geo/animated_soldier.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(AnimatedSoldier object) {
        return new ResourceLocation("corecraft", "textures/entity/animated_soldier.png");
    }

    @Override
    public ResourceLocation getAnimationResource(AnimatedSoldier object) {
        return new ResourceLocation("corecraft", "animations/animated_soldier.animation.json");
    }
}
