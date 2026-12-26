package dev.theosis.corecraft.client.model;

import dev.theosis.corecraft.entity.AnimatedSoldier;
import mod.azure.azurelib.animation.controller.AzAnimationController;
import mod.azure.azurelib.animation.controller.AzAnimationControllerContainer;
import mod.azure.azurelib.animation.impl.AzEntityAnimator;
import net.minecraft.resources.ResourceLocation;

public final class AnimatedSoldierAnimator extends AzEntityAnimator<AnimatedSoldier> {
    private static final ResourceLocation ANIMATIONS = new ResourceLocation("corecraft", "animations/animated_soldier.animation.json");

    @Override
    public void registerControllers(AzAnimationControllerContainer<AnimatedSoldier> controllers) {
        controllers.add(AzAnimationController.builder(this, "base_controller").build());
    }

    @Override
    public ResourceLocation getAnimationLocation(AnimatedSoldier animatable) {
        return ANIMATIONS;
    }
}
