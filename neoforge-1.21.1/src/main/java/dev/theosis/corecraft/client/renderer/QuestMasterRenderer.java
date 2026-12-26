package dev.theosis.corecraft.client.renderer;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.VillagerRenderer;

/**
 * Quest Master renderer. Uses the vanilla villager model and textures (profession/biome layers)
 * until the Bedrock Quest Master model is converted from the source pack.
 */
public final class QuestMasterRenderer extends VillagerRenderer {
    public QuestMasterRenderer(EntityRendererProvider.Context context) {
        super(context);
    }
}
