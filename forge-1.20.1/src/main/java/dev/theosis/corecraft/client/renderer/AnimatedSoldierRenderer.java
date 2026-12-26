package dev.theosis.corecraft.client.renderer;

import dev.theosis.corecraft.entity.AnimatedSoldier;
import mod.azure.azurelib.renderer.GeoEntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;

public class AnimatedSoldierRenderer extends GeoEntityRenderer<AnimatedSoldier> {
    public AnimatedSoldierRenderer(EntityRendererProvider.Context context) {
        super(context, new AnimatedSoldierModel()); // implement model class next
    }
}
