package com.github.tartaricacid.touhoulittlemaid.compat.slashblade;

import com.github.tartaricacid.touhoulittlemaid.api.entity.IMaid;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.BedrockModel;
import com.github.tartaricacid.touhoulittlemaid.compat.ysm.YsmCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.processor.ILocationBone;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.animated.AnimatedGeoModel;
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

import java.util.List;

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

            // TLM 自身的 Gecko 模型没有拔刀剑连招动画控制器，且内置模型中的 BladeLocator / SheathLocator 默认缩放为 1，
            // 仅对 YSM 接管渲染的模型启用三段骨骼缩放与右手出鞘回退；TLM 自带 Gecko 模型保持左腰合体 + 挥手横扫渲染
            if (!isYsmRenderModel(maid, model)) {
                renderGeckoLeftWaistDefault(maid, model, matrixStack, bufferIn, lightIn, stack, partialTicks, obj, texture, part);
                return;
            }

            List<? extends ILocationBone> leftWaistBones = model.leftWaistBones();
            List<? extends ILocationBone> bladeBones = model.bladeBones();
            List<? extends ILocationBone> sheathBones = model.sheathBones();

            boolean hasLeftWaist = !leftWaistBones.isEmpty();
            boolean hasBladeBones = !bladeBones.isEmpty();
            boolean hasSheathBones = !sheathBones.isEmpty();
            boolean inCombo = !ComboStateRegistry.NONE.getId().equals(bladeState.getComboSeq());

            // 按 YSM 约定做三段独立判断：腰间合体、独立刀身、独立刀鞘各自按定位点缩放决定是否渲染
            boolean leftWaistTerminalZero = hasLeftWaist && isBoneScaleZero(leftWaistBones.get(leftWaistBones.size() - 1));

            // 1. 腰间合体（鞘 + 刀）：连招期间由 YSM 招式动画驱动（含 A1、A2、次元斩等带鞘动作），不叠加硬编码横扫；
            // 非连招普通挥手（如畜牧任务）或无腰部定位骨骼的普通 YSM 模型保留挥手横扫反馈
            if (hasLeftWaist) {
                if (!isLocatorHidden(leftWaistBones)) {
                    matrixStack.pushPose();
                    RenderUtils.prepMatrixForLocator(matrixStack, leftWaistBones);
                    applyGeckoWaistOffset(matrixStack);
                    renderWaistCombined(maid, matrixStack, bufferIn, lightIn, stack, partialTicks, obj, texture, part, !inCombo);
                    matrixStack.popPose();
                }
            } else if (!hasBladeBones && !hasSheathBones) {
                matrixStack.pushPose();
                matrixStack.translate(-0.25, 1.25, 0);
                matrixStack.mulPose(Axis.XP.rotationDegrees(20));
                applyGeckoWaistOffset(matrixStack);
                renderWaistCombined(maid, matrixStack, bufferIn, lightIn, stack, partialTicks, obj, texture, part, true);
                matrixStack.popPose();
            }

            // 2. 独立刀身：有 bladeBones() 时按其自身缩放渲染；
            // 现网 YSM 未覆写 bladeBones()/sheathBones() 时，出鞘阶段（inCombo 且 leftWaistBones 末端缩为 0）刀身回退到 rightHandBones()，刀鞘暂隐
            if (hasBladeBones) {
                if (!isLocatorHidden(bladeBones)) {
                    renderUnsheathedBladeOnBones(bladeBones, matrixStack, bufferIn, lightIn, stack, obj, texture, part);
                }
            } else if (leftWaistTerminalZero && inCombo) {
                List<? extends ILocationBone> rightHandBones = model.rightHandBones();
                if (!rightHandBones.isEmpty() && !isLocatorHidden(rightHandBones)) {
                    renderUnsheathedBladeOnBones(rightHandBones, matrixStack, bufferIn, lightIn, stack, obj, texture, part);
                }
            }

            // 3. 独立刀鞘：有 sheathBones() 时按其自身缩放渲染
            if (hasSheathBones && !isLocatorHidden(sheathBones)) {
                matrixStack.pushPose();
                RenderUtils.prepMatrixForLocator(matrixStack, sheathBones);
                matrixStack.translate(0, 0.025, -0.6);
                matrixStack.scale(0.01F, 0.01F, 0.01F);
                matrixStack.mulPose(Axis.YP.rotationDegrees(-90));
                matrixStack.mulPose(Axis.ZP.rotationDegrees(180));
                BladeRenderState.renderOverrided(stack, obj, "sheath", texture, matrixStack, bufferIn, lightIn);
                BladeRenderState.renderOverridedLuminous(stack, obj, "sheath_luminous", texture, matrixStack, bufferIn, lightIn);
                matrixStack.popPose();
            }
        });
    }

    private static boolean isYsmRenderModel(LivingEntity entity, ILocationModel model) {
        if (model instanceof AnimatedGeoModel || !YsmCompat.isInstalled() || !(entity instanceof Mob mob)) {
            return false;
        }
        IMaid maid = IMaid.convert(mob);
        return maid != null && maid.isYsmModel();
    }

    private static void renderGeckoLeftWaistDefault(LivingEntity maid, ILocationModel model, PoseStack matrixStack,
                                                    MultiBufferSource bufferIn, int lightIn, ItemStack stack,
                                                    float partialTicks, WavefrontObject obj, ResourceLocation texture,
                                                    String part) {
        List<? extends ILocationBone> leftWaistBones = model.leftWaistBones();
        matrixStack.pushPose();
        if (!leftWaistBones.isEmpty()) {
            if (isLocatorHidden(leftWaistBones)) {
                matrixStack.popPose();
                return;
            }
            RenderUtils.prepMatrixForLocator(matrixStack, leftWaistBones);
        } else {
            matrixStack.translate(-0.25, 1.25, 0);
            matrixStack.mulPose(Axis.XP.rotationDegrees(20));
        }
        applyGeckoWaistOffset(matrixStack);
        renderWaistCombined(maid, matrixStack, bufferIn, lightIn, stack, partialTicks, obj, texture, part, true);
        matrixStack.popPose();
    }

    private static void applyGeckoWaistOffset(PoseStack matrixStack) {
        matrixStack.translate(0, 0, -0.7);
        matrixStack.scale(0.01F, 0.01F, 0.01F);
        matrixStack.mulPose(Axis.YP.rotationDegrees(-90));
        matrixStack.mulPose(Axis.ZP.rotationDegrees(180));
    }

    private static void renderWaistCombined(LivingEntity maid, PoseStack matrixStack, MultiBufferSource bufferIn,
                                            int lightIn, ItemStack stack, float partialTicks, WavefrontObject obj,
                                            ResourceLocation texture, String part, boolean allowSwingSweep) {
        BladeRenderState.renderOverrided(stack, obj, "sheath", texture, matrixStack, bufferIn, lightIn);
        BladeRenderState.renderOverridedLuminous(stack, obj, "sheath_luminous", texture, matrixStack, bufferIn, lightIn);
        if (allowSwingSweep) {
            long time = getSwingElapsedTicks(maid);
            if (time >= 0 && time < 5) {
                float i = time + partialTicks;
                matrixStack.translate(0, 0, -0.5 / 0.007);
                matrixStack.mulPose(Axis.YP.rotationDegrees(60 + i * 48));
                matrixStack.mulPose(Axis.XP.rotationDegrees(90));
            }
        }
        BladeRenderState.renderOverrided(stack, obj, part, texture, matrixStack, bufferIn, lightIn);
        BladeRenderState.renderOverridedLuminous(stack, obj, part + "_luminous", texture, matrixStack, bufferIn, lightIn);
    }

    private static void renderUnsheathedBladeOnBones(List<? extends ILocationBone> bones, PoseStack matrixStack,
                                                     MultiBufferSource bufferIn, int lightIn, ItemStack stack,
                                                     WavefrontObject obj, ResourceLocation texture, String part) {
        matrixStack.pushPose();
        RenderUtils.prepMatrixForLocator(matrixStack, bones);
        matrixStack.translate(0, 0.035, 0);
        matrixStack.scale(0.01F, 0.01F, 0.01F);
        matrixStack.mulPose(Axis.YP.rotationDegrees(-90));
        matrixStack.mulPose(Axis.XP.rotationDegrees(180));
        BladeRenderState.renderOverrided(stack, obj, part, texture, matrixStack, bufferIn, lightIn);
        BladeRenderState.renderOverridedLuminous(stack, obj, part + "_luminous", texture, matrixStack, bufferIn, lightIn);
        matrixStack.popPose();
    }

    private static boolean isBoneScaleZero(ILocationBone bone) {
        return Math.abs(bone.getScaleX()) <= 1e-4F
                && Math.abs(bone.getScaleY()) <= 1e-4F
                && Math.abs(bone.getScaleZ()) <= 1e-4F;
    }

    private static boolean isLocatorHidden(List<? extends ILocationBone> bones) {
        for (ILocationBone bone : bones) {
            if (isBoneScaleZero(bone)) {
                return true;
            }
        }
        return false;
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
