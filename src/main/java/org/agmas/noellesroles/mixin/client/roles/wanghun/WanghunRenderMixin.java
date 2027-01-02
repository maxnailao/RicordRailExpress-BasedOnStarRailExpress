package org.agmas.noellesroles.mixin.client.roles.wanghun;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunClient;
import org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunWorldEffects;
import org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunPullRender;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 完整跳过不可见亡魂的身体、装备、阴影与名牌渲染。 */
@Mixin(EntityRenderDispatcher.class)
public abstract class WanghunRenderMixin {
    @WrapMethod(method="render")
    private void wanghun$pull(Entity entity,double x,double y,double z,float yaw,float partial,
                             PoseStack poses,MultiBufferSource buffers,int light,Operation<Void> original) {
        if(WanghunWorldEffects.visualBody(entity)){original.call(entity,x,y,z,yaw,partial,poses,buffers,light);return;}
        var pull=WanghunWorldEffects.pullPose(entity.getUUID(),partial);
        if(pull!=null) {
            var camera=Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            var n=pull.normal();var at=pull.portal().subtract(camera);
            var plane=new org.joml.Vector4f((float)n.x,(float)n.y,(float)n.z,(float)-n.dot(at));
            var clipped=new WanghunPullRender(buffers,poses.last().pose(),plane);
            var delta=pull.feet().subtract(entity.getPosition(partial));
            try {original.call(entity,x+delta.x,y+delta.y,z+delta.z,yaw,partial,poses,clipped,light);}
            finally {clipped.finish();}
            return;
        }
        double sink=WanghunWorldEffects.sink(entity.getUUID(),partial);
        if(sink<=0){original.call(entity,x,y,z,yaw,partial,poses,buffers,light);return;}
        var clipped=new WanghunPullRender(buffers,poses.last().pose(),WanghunWorldEffects.clipHeight(entity.getUUID())
                -Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().y);
        try {original.call(entity,x,y-sink,z,yaw,partial,poses,clipped,light);}
        finally {clipped.finish();}
    }
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void wanghun$hide(Entity entity, double x, double y, double z, float yaw, float partial,
                              PoseStack poses, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (WanghunClient.hidden(entity)||WanghunWorldEffects.hideOriginal(entity)) ci.cancel();
    }
}
