package net.exmo.sre.loading;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

import static org.lwjgl.opengl.GL11C.*;

// GUI buffer switches can draw before GuiGraphics.flush disables depth testing.
public final class CinemaLayer extends RenderType {
    static final CinemaLayer QUADS = new CinemaLayer(VertexFormat.Mode.QUADS, false, null);
    static final CinemaLayer TRIANGLES = new CinemaLayer(VertexFormat.Mode.TRIANGLES, false, null);
    static final CinemaLayer ADDITIVE = new CinemaLayer(VertexFormat.Mode.QUADS, true, null);
    static final CinemaLayer LIGHT = new CinemaLayer(VertexFormat.Mode.TRIANGLES, true, null);

    public CinemaLayer(ResourceLocation texture) {
        this(VertexFormat.Mode.QUADS, false, texture);
    }

    public CinemaLayer(ResourceLocation texture, boolean additive) {
        this(VertexFormat.Mode.QUADS, additive, texture);
    }

    private CinemaLayer(VertexFormat.Mode mode, boolean additive, ResourceLocation texture) {
        super("sre_cinema", texture == null ? DefaultVertexFormat.POSITION_COLOR : DefaultVertexFormat.POSITION_TEX_COLOR,
                mode, 4096, false, false, () -> {
                    beginBlend(additive);
                    if (texture != null) {
                        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                        RenderSystem.setShaderTexture(0, texture);
                    }
                }, CinemaLayer::endBlend);
    }

    static void beginBlend(boolean additive) {
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GL_SRC_ALPHA, additive ? GL_ONE : GL_ONE_MINUS_SRC_ALPHA,
                GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
    }

    static void endBlend() {
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }
}
