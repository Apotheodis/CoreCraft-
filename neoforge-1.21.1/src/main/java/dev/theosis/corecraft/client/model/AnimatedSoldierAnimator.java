package dev.theosis.corecraft.client.model;

import dev.theosis.corecraft.entity.AnimatedSoldier;
import mod.azure.azurelib.common.animation.controller.AzAnimationController;
import mod.azure.azurelib.common.animation.controller.AzAnimationControllerContainer;
import mod.azure.azurelib.common.animation.impl.AzEntityAnimator;
import net.minecraft.resources.ResourceLocation;

public final class AnimatedSoldierAnimator extends AzEntityAnimator<AnimatedSoldier> {
    private static final ResourceLocation ANIMATIONS = ResourceLocation.fromNamespaceAndPath("corecraft", "animations/animated_soldier.animation.json");

    @Override
    public void registerControllers(AzAnimationControllerContainer<AnimatedSoldier> controllers) {
        controllers.add(AzAnimationController.builder(this, "base_controller").build());
    }

    @Override
    public ResourceLocation getAnimationLocation(AnimatedSoldier animatable) {
        return ANIMATIONS;
    }
}
