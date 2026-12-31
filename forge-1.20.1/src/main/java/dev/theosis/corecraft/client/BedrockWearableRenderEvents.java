package dev.theosis.corecraft.client;

import java.util.HashMap;
import java.util.Map;
import mod.azure.azurelib.model.AzBakedModel;
import mod.azure.azurelib.model.AzBone;
import mod.azure.azurelib.render.armor.AzArmorRenderer;
import mod.azure.azurelib.render.armor.AzArmorRendererConfig;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Player-only visual bridge for the source pack's geo armor and offhand backpacks. */
@Mod.EventBusSubscriber(modid = "corecraft", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class BedrockWearableRenderEvents {
    private static final BedrockArmorBoneProvider BONE_PROVIDER = new BedrockArmorBoneProvider();
    private static final Map<String, AzArmorRenderer> RENDERERS = new HashMap<>();

    private BedrockWearableRenderEvents() {}

    @SubscribeEvent
    public static void onPlayerRender(RenderPlayerEvent.Post event) {
        Player player = event.getEntity();
        HumanoidModel<?> baseModel = event.getRenderer().getModel();

        renderArmor(event, player, baseModel, EquipmentSlot.HEAD);
        renderArmor(event, player, baseModel, EquipmentSlot.CHEST);
        renderArmor(event, player, baseModel, EquipmentSlot.LEGS);
        renderArmor(event, player, baseModel, EquipmentSlot.FEET);

        renderBackpack(event, player, baseModel);
    }

    private static void renderArmor(
        RenderPlayerEvent.Post event, Player player, HumanoidModel<?> baseModel, EquipmentSlot slot
    ) {
        ItemStack stack = player.getItemBySlot(slot);
        if (stack.isEmpty() || !(stack.getItem() instanceof ArmorItem)) return;
        BedrockWearableAssets.Asset asset = asset(stack);
        if (asset == null) return;

        if (asset.runtimeArmorSupported() && asset.model() != null && asset.texture() != null) {
            renderGeo(event, player, stack, slot, baseModel, asset.model(), asset.texture(), asset.parentBones());
        } else if (asset.runtimeArmorOverlaySupported()
            && asset.overlayModel() != null && asset.overlayTexture() != null) {
            renderGeo(event, player, stack, slot, baseModel, asset.overlayModel(),
                asset.overlayTexture(), asset.overlayParentBones());
        }
    }

    private static void renderBackpack(RenderPlayerEvent.Post event, Player player, HumanoidModel<?> baseModel) {
        ItemStack stack = player.getOffhandItem();
        if (stack.isEmpty()) return;
        BedrockWearableAssets.Asset asset = asset(stack);
        if (asset == null || !asset.runtimeBackpackSupported()
            || asset.model() == null || asset.texture() == null) return;
        // Bedrock offhand backpacks use the chest/body transform in third person.
        renderGeo(event, player, stack, EquipmentSlot.CHEST, baseModel,
            asset.model(), asset.texture(), asset.parentBones());
    }

    private static BedrockWearableAssets.Asset asset(ItemStack stack) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id == null || !"corecraft".equals(id.getNamespace())) return null;
        return BedrockWearableAssets.get(id.getPath());
    }

    private static void renderGeo(
        RenderPlayerEvent.Post event,
        Player player,
        ItemStack stack,
        EquipmentSlot slot,
        HumanoidModel<?> baseModel,
        ResourceLocation model,
        ResourceLocation texture,
        Iterable<String> parentBones
    ) {
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        String cacheKey = itemId + "|" + model + "|" + texture;
        AzArmorRenderer renderer = RENDERERS.computeIfAbsent(cacheKey, ignored ->
            new AzArmorRenderer(AzArmorRendererConfig.builder(model, texture)
                .setBoneProvider(BONE_PROVIDER)
                .build()));

        renderer.prepForRender(player, stack, slot, baseModel);
        AzBakedModel bakedModel = renderer.provider().provideBakedModel(player, stack);
        for (String parentName : parentBones) {
            AzBone parent = bakedModel.getBoneOrNull(parentName);
            if (parent != null) parent.setHidden(false);
        }

        event.getPoseStack().pushPose();
        try {
            renderer.rendererPipeline().armorModel().renderToBuffer(
                event.getPoseStack(), null, event.getPackedLight(), OverlayTexture.NO_OVERLAY,
                1.0F, 1.0F, 1.0F, 1.0F);
        } finally {
            event.getPoseStack().popPose();
        }
    }
}
