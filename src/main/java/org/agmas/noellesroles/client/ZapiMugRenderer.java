package org.agmas.noellesroles.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** 使用方块单位的玻璃杯、琥珀色酒液、杯耳和溢出的泡沫。 */
public final class ZapiMugRenderer {
    private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("textures/block/white_concrete.png");
    private static final int GLASS = 0xA8D9E1, EDGE = 0xE2FBFF, FOAM = 0xFFFCE6;
    private final VertexConsumer out;
    private final PoseStack.Pose pose;
    private final int light;

    private ZapiMugRenderer(PoseStack stack, MultiBufferSource buffers, int light) {
        pose = stack.last();
        out = buffers.getBuffer(RenderType.entityCutoutNoCull(WHITE));
        this.light = light;
    }

    public static void render(AbstractClientPlayer player, float delta, PoseStack stack,
                              MultiBufferSource buffers, int light) {
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(delta, player.yBodyRotO, player.yBodyRot)));
        float scale = Math.min(1f, player.getBbHeight() / 1.75f);
        stack.scale(scale, scale, scale);
        new ZapiMugRenderer(stack, buffers, light).draw();
        stack.popPose();
    }

    private void draw() {
        // 杯底、深浅两层酒液、杯口。
        box(-.5f, 0, -.5f, .5f, .13f, .5f, GLASS);
        box(-.51f, .08f, -.51f, .51f, .15f, .51f, EDGE);
        box(-.48f, .15f, -.48f, .48f, .42f, .48f, 0xE47711);
        box(-.48f, .42f, -.48f, .48f, 1.31f, .48f, 0xFFB51E);
        box(-.51f, 1.31f, -.51f, .51f, 1.39f, .51f, EDGE);
        for (int side = -1; side <= 1; side += 2) {
            float x = side * .46f;
            for (int corner = -1; corner <= 1; corner += 2) {
                float z = corner * .46f;
                box(x - .04f, .15f, z - .04f, x + .04f, 1.31f, z + .04f, GLASS);
            }
            // 杯壁高光和气泡，正背面都能看到。
            float z = side * .484f;
            box(-.36f, .29f, z - .004f, -.29f, 1.23f, z + .004f, 0xFFF4B8);
            box(.24f, .22f, z - .004f, .29f, 1.26f, z + .004f, 0xFFDA61);
            for (int i = 0; i < 5; i++) {
                float x0 = -.2f + (i * 7 % 5) * .09f;
                float y0 = .35f + .18f * i;
                box(x0, y0, z - .003f, x0 + .046f, y0 + .05f, z + .003f, 0xFFF4A0);
            }
        }
        box(.48f, .27f, -.12f, .83f, .42f, .12f, GLASS);
        box(.48f, 1.07f, -.12f, .83f, 1.22f, .12f, EDGE);
        box(.76f, .35f, -.12f, .91f, 1.14f, .12f, GLASS);
        box(.88f, .45f, -.125f, .92f, 1.04f, .125f, EDGE);
        box(-.53f, 1.39f, -.53f, .53f, 1.54f, .53f, FOAM);
        box(-.44f, 1.54f, -.39f, -.06f, 1.69f, .34f, 0xFFFFFF);
        box(-.06f, 1.54f, -.29f, .34f, 1.76f, .19f, FOAM);
        box(.08f, 1.54f, .19f, .46f, 1.63f, .45f, 0xFFFFFF);
        box(-.22f, 1.08f, .49f, -.05f, 1.47f, .56f, FOAM);
        box(.1f, 1.19f, -.55f, .34f, 1.48f, -.49f, FOAM);
        box(-.56f, 1.16f, -.29f, -.49f, 1.46f, -.08f, FOAM);
    }

    private void box(float x, float y, float z, float X, float Y, float Z, int rgb) {
        quad(x,y,Z, X,y,Z, X,Y,Z, x,Y,Z, 0,0,1,rgb);
        quad(X,y,z, x,y,z, x,Y,z, X,Y,z, 0,0,-1,rgb);
        quad(x,y,z, x,y,Z, x,Y,Z, x,Y,z, -1,0,0,rgb);
        quad(X,y,Z, X,y,z, X,Y,z, X,Y,Z, 1,0,0,rgb);
        quad(x,Y,Z, X,Y,Z, X,Y,z, x,Y,z, 0,1,0,rgb);
        quad(x,y,z, X,y,z, X,y,Z, x,y,Z, 0,-1,0,rgb);
    }

    private void quad(float ax,float ay,float az, float bx,float by,float bz,
                      float cx,float cy,float cz, float dx,float dy,float dz,
                      int nx,int ny,int nz,int rgb) {
        vertex(ax,ay,az, 0,1,nx,ny,nz,rgb);
        vertex(bx,by,bz, 1,1,nx,ny,nz,rgb);
        vertex(cx,cy,cz, 1,0,nx,ny,nz,rgb);
        vertex(dx,dy,dz, 0,0,nx,ny,nz,rgb);
    }

    private void vertex(float x,float y,float z, float u,float v, int nx,int ny,int nz,int rgb) {
        out.addVertex(pose, x,y,z).setColor(0xFF000000 | rgb).setUv(u,v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,nx,ny,nz);
    }
}
