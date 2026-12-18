package com.github.tartaricacid.touhoulittlemaid.compat.slashblade;

import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.BedrockModel;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.animated.ILocationModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.util.RenderUtils;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import mods.flammpfeil.slashblade.capability.slashblade.CapabilitySlashBlade;
import mods.flammpfeil.slashblade.client.renderer.model.BladeModelManager;
import mods.flammpfeil.slashblade.client.renderer.model.obj.WavefrontObject;
import mods.flammpfeil.slashblade.client.renderer.util.BladeRenderState;
import mods.flammpfeil.slashblade.item.ItemSlashBlade;
import mods.flammpfeil.slashblade.registry.ComboStateRegistry;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class SlashBladeRender {
    private static final ResourceLocation RESOURCE_DEFAULT_MODEL = new ResourceLocation("slashblade", "model/blade.obj");
    private static final ResourceLocation RESOURCE_DEFAULT_TEXTURE = new ResourceLocation("slashblade", "model/blade.png");

    public static void renderSlashBlade(PoseStack matrixStack, MultiBufferSource bufferIn, int lightIn, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        stack.getCapability(CapabilitySlashBlade.BLADESTATE).ifPresent(bladeState -> {
            ResourceLocation texture = bladeState.getTexture().orElse(RESOURCE_DEFAULT_TEXTURE);
            WavefrontObject obj = BladeModelManager.getInstance().getModel(bladeState.getModel().orElse(null));
            String part;
            if (bladeState.isBroken()) {
                part = "blade_damaged";
            } else {
                part = "blade";
            }
            BladeRenderState.renderOverrided(stack, obj, part, texture, matrixStack, bufferIn, lightIn);
            BladeRenderState.renderOverridedLuminous(stack, obj, part + "_luminous", texture, matrixStack, bufferIn, lightIn);
            BladeRenderState.renderOverrided(stack, obj, "sheath", texture, matrixStack, bufferIn, lightIn);
            BladeRenderState.renderOverridedLuminous(stack, obj, "sheath_luminous", texture, matrixStack, bufferIn, lightIn);
        });
    }

    public static void renderMaidBackSlashBlade(PoseStack matrixStack, MultiBufferSource bufferIn, int lightIn, ItemStack stack) {
        matrixStack.translate(0.9, -0.25, 0.05);
        matrixStack.mulPose(Axis.ZN.rotationDegrees(15));
        matrixStack.scale(0.007F, 0.007F, 0.007F);
        renderSlashBlade(matrixStack, bufferIn, lightIn, stack);
    }

    public static void renderGeckoMaidBackSlashBlade(PoseStack matrixStack, MultiBufferSource bufferIn, int lightIn, ItemStack stack) {
        matrixStack.translate(1.25, -0.25, 0);
        matrixStack.mulPose(Axis.ZN.rotationDegrees(15));
        matrixStack.scale(0.01F, 0.01F, 0.01F);
        renderSlashBlade(matrixStack, bufferIn, lightIn, stack);
    }

    public static void renderMaidMainhandSlashBlade(Mob maid, BedrockModel<Mob> model, PoseStack matrixStack, MultiBufferSource bufferIn, int lightIn, ItemStack stack, float partialTicks) {
        if (stack.isEmpty() || !(stack.getItem() instanceof ItemSlashBlade)) {
            return;
        }
        matrixStack.pushPose();
        // 主手的刀渲染在左边
        if (model.hasWaistPositioningModel(HumanoidArm.LEFT)) {
            model.translateToPositioningWaist(HumanoidArm.LEFT, matrixStack);
        } else {
            matrixStack.translate(0.25, 0.85, 0);
            matrixStack.mulPose(Axis.XP.rotationDegrees(-20));
        }
        matrixStack.translate(0, 0, -0.5);
        matrixStack.scale(0.007F, 0.007F, 0.007F);
        matrixStack.mulPose(Axis.YP.rotationDegrees(90));
        stack.getCapability(CapabilitySlashBlade.BLADESTATE).ifPresent(bladeState -> {
            ResourceLocation texture = bladeState.getTexture().orElse(RESOURCE_DEFAULT_TEXTURE);
            WavefrontObject obj = BladeModelManager.getInstance().getModel(bladeState.getModel().orElse(RESOURCE_DEFAULT_MODEL));
            String part = bladeState.isBroken() ? "blade_damaged" : "blade";
            BladeRenderState.renderOverrided(stack, obj, "sheath", texture, matrixStack, bufferIn, lightIn);
            BladeRenderState.renderOverridedLuminous(stack, obj, "sheath_luminous", texture, matrixStack, bufferIn, lightIn);
            long time = getSwingElapsedTicks(maid);
            if (time >= 0 && time < 5) {
                float i = time + partialTicks;
                matrixStack.translate(0, 0, -0.5 / 0.007);
                matrixStack.mulPose(Axis.YP.rotationDegrees(60 + i * 48));
                matrixStack.mulPose(Axis.XP.rotationDegrees(90));
            }
            BladeRenderState.renderOverrided(stack, obj, part, texture, matrixStack, bufferIn, lightIn);
            BladeRenderState.renderOverridedLuminous(stack, obj, part + "_luminous", texture, matrixStack, bufferIn, lightIn);
        });
        matrixStack.popPose();
    }

    public static void renderMaidMainhandSlashBlade(LivingEntity maid, ILocationModel model, PoseStack matrixStack, MultiBufferSource bufferIn, int lightIn, ItemStack stack, float partialTicks) {
        if (stack.isEmpty() || !(stack.getItem() instanceof ItemSlashBlade)) {
            return;
        }
        stack.getCapability(CapabilitySlashBlade.BLADESTATE).ifPresent(bladeState -> {
            ResourceLocation texture = bladeState.getTexture().orElse(RESOURCE_DEFAULT_TEXTURE);
            WavefrontObject obj = BladeModelManager.getInstance().getModel(bladeState.getModel().orElse(RESOURCE_DEFAULT_MODEL));
            String part = bladeState.isBroken() ? "blade_damaged" : "blade";

            // 装了 True POWER of Maid 时由它自己的图层按招式画刀，TLM 保持腰间渲染路径不争抢
            if (SlashBladeCompat.isTruePowerOfMaidLoaded()) {
                renderGeckoWaistBladeAndSheath(maid, model, matrixStack, bufferIn, lightIn, stack, partialTicks, obj, texture, part, true);
                return;
            }

            // 1. 渲染刀鞘：优先 sheathBones()，否则挂左腰
            if (!model.sheathBones().isEmpty()) {
                matrixStack.pushPose();
                if (!RenderUtils.prepMatrixForLocator(matrixStack, model.sheathBones())) {
                    matrixStack.scale(0.01F, 0.01F, 0.01F);
                    matrixStack.mulPose(Axis.YP.rotationDegrees(-90));
                    matrixStack.mulPose(Axis.ZP.rotationDegrees(180));
                    BladeRenderState.renderOverrided(stack, obj, "sheath", texture, matrixStack, bufferIn, lightIn);
                    BladeRenderState.renderOverridedLuminous(stack, obj, "sheath_luminous", texture, matrixStack, bufferIn, lightIn);
                }
                matrixStack.popPose();
            } else {
                matrixStack.pushPose();
                applyGeckoLeftWaistTransform(model, matrixStack);
                BladeRenderState.renderOverrided(stack, obj, "sheath", texture, matrixStack, bufferIn, lightIn);
                BladeRenderState.renderOverridedLuminous(stack, obj, "sheath_luminous", texture, matrixStack, bufferIn, lightIn);
                matrixStack.popPose();
            }

            // 2. 渲染刀身：优先 bladeBones()；拿不到骨骼时若招式进行中退化到 rightHandBones()；待机时归鞘于腰间
            boolean inCombo = !ComboStateRegistry.NONE.getId().equals(bladeState.getComboSeq());
            if (!model.bladeBones().isEmpty()) {
                matrixStack.pushPose();
                if (!RenderUtils.prepMatrixForLocator(matrixStack, model.bladeBones())) {
                    matrixStack.scale(0.01F, 0.01F, 0.01F);
                    matrixStack.mulPose(Axis.YP.rotationDegrees(-90));
                    matrixStack.mulPose(Axis.ZP.rotationDegrees(180));
                    BladeRenderState.renderOverrided(stack, obj, part, texture, matrixStack, bufferIn, lightIn);
                    BladeRenderState.renderOverridedLuminous(stack, obj, part + "_luminous", texture, matrixStack, bufferIn, lightIn);
                }
                matrixStack.popPose();
            } else if (inCombo && !model.rightHandBones().isEmpty()) {
                matrixStack.pushPose();
                if (!RenderUtils.prepMatrixForLocator(matrixStack, model.rightHandBones())) {
                    matrixStack.translate(0, -0.0625, -0.1);
                    matrixStack.scale(0.01F, 0.01F, 0.01F);
                    matrixStack.mulPose(Axis.YP.rotationDegrees(-90));
                    BladeRenderState.renderOverrided(stack, obj, part, texture, matrixStack, bufferIn, lightIn);
                    BladeRenderState.renderOverridedLuminous(stack, obj, part + "_luminous", texture, matrixStack, bufferIn, lightIn);
                }
                matrixStack.popPose();
            } else if (!model.sheathBones().isEmpty()) {
                matrixStack.pushPose();
                if (!RenderUtils.prepMatrixForLocator(matrixStack, model.sheathBones())) {
                    matrixStack.scale(0.01F, 0.01F, 0.01F);
                    matrixStack.mulPose(Axis.YP.rotationDegrees(-90));
                    matrixStack.mulPose(Axis.ZP.rotationDegrees(180));
                    BladeRenderState.renderOverrided(stack, obj, part, texture, matrixStack, bufferIn, lightIn);
                    BladeRenderState.renderOverridedLuminous(stack, obj, part + "_luminous", texture, matrixStack, bufferIn, lightIn);
                }
                matrixStack.popPose();
            } else {
                renderGeckoWaistBladeAndSheath(maid, model, matrixStack, bufferIn, lightIn, stack, partialTicks, obj, texture, part, false);
            }
        });
    }

    private static void renderGeckoWaistBladeAndSheath(LivingEntity maid, ILocationModel model, PoseStack matrixStack,
                                                       MultiBufferSource bufferIn, int lightIn, ItemStack stack,
                                                       float partialTicks, WavefrontObject obj, ResourceLocation texture,
                                                       String part, boolean renderSheath) {
        matrixStack.pushPose();
        applyGeckoLeftWaistTransform(model, matrixStack);
        if (renderSheath) {
            BladeRenderState.renderOverrided(stack, obj, "sheath", texture, matrixStack, bufferIn, lightIn);
            BladeRenderState.renderOverridedLuminous(stack, obj, "sheath_luminous", texture, matrixStack, bufferIn, lightIn);
        }
        long time = getSwingElapsedTicks(maid);
        if (time >= 0 && time < 5) {
            float i = time + partialTicks;
            matrixStack.translate(0, 0, -0.5 / 0.007);
            matrixStack.mulPose(Axis.YP.rotationDegrees(60 + i * 48));
            matrixStack.mulPose(Axis.XP.rotationDegrees(90));
        }
        BladeRenderState.renderOverrided(stack, obj, part, texture, matrixStack, bufferIn, lightIn);
        BladeRenderState.renderOverridedLuminous(stack, obj, part + "_luminous", texture, matrixStack, bufferIn, lightIn);
        matrixStack.popPose();
    }

    private static void applyGeckoLeftWaistTransform(ILocationModel model, PoseStack matrixStack) {
        // 主手的刀渲染在左边
        if (!model.leftWaistBones().isEmpty()) {
            translateToWaist(HumanoidArm.LEFT, matrixStack, model);
        } else {
            matrixStack.translate(-0.25, 1.25, 0);
            matrixStack.mulPose(Axis.XP.rotationDegrees(20));
        }
        matrixStack.translate(0, 0, -0.7);
        matrixStack.scale(0.01F, 0.01F, 0.01F);
        matrixStack.mulPose(Axis.YP.rotationDegrees(-90));
        matrixStack.mulPose(Axis.ZP.rotationDegrees(180));
    }

    private static long getSwingElapsedTicks(LivingEntity maid) {
        if (maid instanceof EntityMaid entityMaid) {
            long swingTime = entityMaid.getSlashBladeClientSwingTime();
            if (swingTime < 0) {
                return -1;
            }
            return maid.level.getGameTime() - swingTime;
        }
        return -1;
    }

    public static void renderMaidOffhandSlashBlade(BedrockModel<?> model, PoseStack matrixStack, MultiBufferSource bufferIn, int lightIn, ItemStack stack) {
        if (stack.getItem() instanceof ItemSlashBlade) {
            matrixStack.pushPose();
            // 副手的刀渲染在右边
            if (model.hasWaistPositioningModel(HumanoidArm.RIGHT)) {
                model.translateToPositioningWaist(HumanoidArm.RIGHT, matrixStack);
            } else {
                matrixStack.translate(-0.25, 0.85, 0);
                matrixStack.mulPose(Axis.XP.rotationDegrees(-5));
            }
            matrixStack.translate(0, 0, -0.5);
            matrixStack.scale(0.007F, 0.007F, 0.007F);
            matrixStack.mulPose(Axis.YP.rotationDegrees(90));
            SlashBladeRender.renderSlashBlade(matrixStack, bufferIn, lightIn, stack);
            matrixStack.popPose();
        }
    }

    public static void renderMaidOffhandSlashBlade(ILocationModel model, PoseStack matrixStack, MultiBufferSource bufferIn, int lightIn, ItemStack stack) {
        if (stack.getItem() instanceof ItemSlashBlade) {
            matrixStack.pushPose();
            // 副手的刀渲染在右边
            if (!model.rightWaistBones().isEmpty()) {
                translateToWaist(HumanoidArm.RIGHT, matrixStack, model);
            } else {
                matrixStack.translate(0.25, 1.25, 0);
                matrixStack.mulPose(Axis.XP.rotationDegrees(5));
            }
            matrixStack.translate(0, 0, -0.7);
            matrixStack.scale(0.01F, 0.01F, 0.01F);
            matrixStack.mulPose(Axis.YP.rotationDegrees(-90));
            matrixStack.mulPose(Axis.ZP.rotationDegrees(180));
            SlashBladeRender.renderSlashBlade(matrixStack, bufferIn, lightIn, stack);
            matrixStack.popPose();
        }
    }

    private static void translateToWaist(HumanoidArm arm, PoseStack poseStack, ILocationModel geoModel) {
        if (arm == HumanoidArm.LEFT) {
            RenderUtils.prepMatrixForLocator(poseStack, geoModel.leftWaistBones());
        } else {
            RenderUtils.prepMatrixForLocator(poseStack, geoModel.rightWaistBones());
        }
    }
}
