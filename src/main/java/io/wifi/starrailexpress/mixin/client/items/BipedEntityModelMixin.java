package io.wifi.starrailexpress.mixin.client.items;

import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.content.item.api.SREItemProperties.HeldLikeRevolver;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.AnimationUtils;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
public class BipedEntityModelMixin<T extends LivingEntity> {
    @Shadow
    @Final
    public ModelPart leftArm;

    @Shadow
    @Final
    public ModelPart rightArm;

    @Shadow
    @Final
    public ModelPart head;

    @Inject(method = "poseRightArm", at = @At("TAIL"))
    private void tmm$holdRevolverRightArm(T entity, CallbackInfo ci) {
        if (isHoldingTwoHandedRifle(entity)) {
            holdTwoHandedRifle(this.rightArm, this.leftArm, this.head, entity.getMainArm() == HumanoidArm.RIGHT);
            return;
        }
        if ((isHoldingGun(entity) || isShootingFrenzy(entity)) && entity.getMainArm() == HumanoidArm.RIGHT) {
            holdGun(this.rightArm, this.leftArm, this.head, true);
        } else if (entity.getMainArm() != HumanoidArm.RIGHT
                && (isGunLikeItem(entity.getOffhandItem()) || isShootingFrenzy(entity))) {
            holdGun(this.rightArm, this.leftArm, this.head, true);
        }
    }

    @Inject(method = "poseLeftArm", at = @At("TAIL"))
    private void tmm$tmm$holdRevolverLeftArm(T entity, CallbackInfo ci) {
        if (isHoldingTwoHandedRifle(entity)) {
            holdTwoHandedRifle(this.rightArm, this.leftArm, this.head, entity.getMainArm() == HumanoidArm.RIGHT);
            return;
        }
        if ((isHoldingGun(entity) || isShootingFrenzy(entity)) && entity.getMainArm() != HumanoidArm.RIGHT) {
            holdGun(this.rightArm, this.leftArm, this.head, false);
        } else if (entity.getMainArm() == HumanoidArm.RIGHT
                && (isGunLikeItem(entity.getOffhandItem()) || isShootingFrenzy(entity))) {
            holdGun(this.rightArm, this.leftArm, this.head, false);
        }
    }

    @Unique
    private boolean isHoldingTwoHandedRifle(T entity) {
        var localPlayer = Minecraft.getInstance().player;
        if (localPlayer != null) {
            ItemStack psychosisItemStack = SREPlayerMoodComponent.KEY.get(localPlayer)
                    .getPsychosisItems().get(entity.getUUID());
            if (psychosisItemStack != null) {
                return psychosisItemStack.is(TMMItems.XM_20);
            }
        }
        return entity.getMainHandItem().is(TMMItems.XM_20);
    }

    @Unique
    private static void holdTwoHandedRifle(ModelPart rightArm, ModelPart leftArm, ModelPart head, boolean rightArmed) {
        AnimationUtils.animateCrossbowHold(rightArm, leftArm, head, rightArmed);
    }

    @Unique
    private boolean isShootingFrenzy(T entity) {
        // 刺子手射击狂热：psycho type=1 期间双手渲染为左轮（见 InvisbleHandItem），姿势同步伸直
        if (!(entity instanceof net.minecraft.world.entity.player.Player player))
            return false;
        var psycho = SREPlayerPsychoComponent.KEY.get(player);
        return psycho.psychoTicks > 0 && psycho.type == 1;
    }

    @Unique
    private boolean isHoldingGun(T entity) {
        ItemStack psychosisItemStack = SREPlayerMoodComponent.KEY.get(Minecraft.getInstance().player)
                .getPsychosisItems().get(entity.getUUID());
        if (psychosisItemStack != null) {
            return isGunLikeItem(psychosisItemStack);
        } else
            return isGunLikeItem(entity.getMainHandItem());
    }

    @Unique
    private boolean isGunLikeItem(ItemStack stack) {
        if (stack.is(TMMItemTags.HELD_LIKE_GUNS_ITEMS))
            return true;
        if (stack.getItem() instanceof HeldLikeRevolver)
            return true;
        return io.wifi.starrailexpress.customitem.CustomItemLoader.isHeldLikeRevolver(stack);
    }

    @Unique
    private static void holdGun(ModelPart holdingArm, ModelPart otherArm, ModelPart head, boolean rightArmed) {
        ModelPart modelPart = rightArmed ? holdingArm : otherArm;
        modelPart.yRot = (rightArmed ? -0.3F : 0.3F) + head.yRot;
        modelPart.xRot = (float) (-Math.PI / 2) + head.xRot + 0.1F;
    }
}
