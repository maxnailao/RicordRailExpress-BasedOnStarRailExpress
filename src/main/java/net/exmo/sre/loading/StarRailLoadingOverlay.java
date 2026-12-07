package net.exmo.sre.loading;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.server.packs.resources.ReloadInstance;
import net.minecraft.util.Mth;

import java.util.Optional;
import java.util.function.Consumer;

import static org.lwjgl.opengl.GL32C.*;

public class StarRailLoadingOverlay extends Overlay {
    private static final float OPEN_SECONDS = 0.52F;
    private static final float SURGE_SECONDS = 0.20F;
    private final Minecraft minecraft;
    private final ReloadInstance reload;
    private final Consumer<Optional<Throwable>> onFinish;
    private final boolean fadeIn;
    private final LoadingFx.FrameClock clock = new LoadingFx.FrameClock();
    private float progress;
    private float finishedAt = -1;
    private float surgeStart;
    private int exteriorTexture, exteriorWidth, exteriorHeight;

    public StarRailLoadingOverlay(Minecraft minecraft, ReloadInstance reload,
                                  Consumer<Optional<Throwable>> onFinish, boolean fadeIn) {
        this.minecraft = minecraft;
        this.reload = reload;
        this.onFinish = onFinish;
        this.fadeIn = fadeIn;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        float dt = clock.tick(), time = clock.elapsed();
        int width = graphics.guiWidth(), height = graphics.guiHeight();
        if (finishedAt < 0 && reload.isDone()) {
            finishedAt = time;
            surgeStart = progress;
            Optional<Throwable> failure;
            try {
                reload.checkExceptions();
                failure = Optional.empty();
            } catch (Throwable error) {
                failure = Optional.of(error);
            }
            onFinish.accept(failure);
            if (minecraft.getOverlay() != this) return;
            if (minecraft.screen != null) minecraft.screen.init(minecraft, width, height);
        }
        float finishTime = finishedAt < 0 ? 0 : time - finishedAt;
        if (finishedAt < 0) {
            progress = Mth.lerp(Math.min(1, dt * 12), progress, Mth.clamp(reload.getActualProgress(), 0, 0.99F));
        } else {
            progress = Mth.lerp(LoadingFx.easeOutCubic(LoadingFx.clamp01(finishTime / SURGE_SECONDS)), surgeStart, 1);
        }
        float opening = LoadingFx.smoothstep(LoadingFx.clamp01((finishTime - SURGE_SECONDS) / OPEN_SECONDS));
        if (opening <= 0) {
            renderExterior(graphics, time, fadeIn ? LoadingFx.smoothstep(time / 0.27F) : 1, 0);
        } else if (minecraft.screen != null) {
            if (opening < 1) {
                renderExterior(graphics, time, 1 - opening, opening);
                captureExterior(graphics);
            }
            minecraft.screen.renderWithTooltip(graphics, mouseX, mouseY, delta);
            if (opening < 1 && exteriorTexture != 0) drawExteriorCapture(graphics, 1 - opening);
            TrainLoadingPresentation.letterbox(graphics, opening);
        } else if (opening < 1) {
            int inset = Math.round(height * opening / 2);
            graphics.enableScissor(0, inset, width, height - inset);
            try {
                renderExterior(graphics, time, 1 - opening, opening);
            } finally {
                graphics.disableScissor();
            }
        }
        if (opening >= 1) minecraft.setOverlay(null);
    }

    private void renderExterior(GuiGraphics graphics, float time, float alpha, float opening) {
        TrainVoxelScene.shared().renderExterior(graphics);
        if (opening <= 0) TrainLoadingPresentation.letterbox(graphics, 0);
        TrainLoadingPresentation.foreground(graphics, time, progress, alpha, "");
    }

    private void captureExterior(GuiGraphics graphics) {
        graphics.flush();
        int width = minecraft.getMainRenderTarget().viewWidth, height = minecraft.getMainRenderTarget().viewHeight;
        if (width <= 0 || height <= 0) return;
        int previousTexture = glGetInteger(GL_TEXTURE_BINDING_2D);
        int readBuffer = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        if (exteriorTexture == 0) exteriorTexture = glGenTextures();
        try {
            glBindFramebuffer(GL_READ_FRAMEBUFFER, glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING));
            glBindTexture(GL_TEXTURE_2D, exteriorTexture);
            if (exteriorWidth != width || exteriorHeight != height) {
                exteriorWidth = width;
                exteriorHeight = height;
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, 0L);
            }
            glCopyTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height);
        } finally {
            glBindTexture(GL_TEXTURE_2D, previousTexture);
            glBindFramebuffer(GL_READ_FRAMEBUFFER, readBuffer);
        }
    }

    private void drawExteriorCapture(GuiGraphics graphics, float alpha) {
        graphics.flush();
        var shader = RenderSystem.getShader();
        int texture = RenderSystem.getShaderTexture(0);
        boolean depth = glIsEnabled(GL_DEPTH_TEST), blend = glIsEnabled(GL_BLEND);
        int source = glGetInteger(GL_BLEND_SRC_RGB), destination = glGetInteger(GL_BLEND_DST_RGB);
        int sourceAlpha = glGetInteger(GL_BLEND_SRC_ALPHA), destinationAlpha = glGetInteger(GL_BLEND_DST_ALPHA);
        try {
            RenderSystem.disableDepthTest();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, exteriorTexture);
            var position = graphics.pose().last().pose();
            int w = graphics.guiWidth(), h = graphics.guiHeight(), opacity = Math.round(alpha * 255);
            var quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            quad.addVertex(position, 0, h, 0).setUv(0, 0).setColor(255, 255, 255, opacity);
            quad.addVertex(position, w, h, 0).setUv(1, 0).setColor(255, 255, 255, opacity);
            quad.addVertex(position, w, 0, 0).setUv(1, 1).setColor(255, 255, 255, opacity);
            quad.addVertex(position, 0, 0, 0).setUv(0, 1).setColor(255, 255, 255, opacity);
            BufferUploader.drawWithShader(quad.buildOrThrow());
        } finally {
            RenderSystem.setShaderTexture(0, texture);
            RenderSystem.setShader(() -> shader);
            GlStateManager._blendFuncSeparate(source, destination, sourceAlpha, destinationAlpha);
            if (depth) RenderSystem.enableDepthTest();
            if (!blend) RenderSystem.disableBlend();
        }
    }

    public void releaseCapture() {
        if (exteriorTexture == 0) return;
        int texture = exteriorTexture;
        exteriorTexture = 0;
        if (RenderSystem.isOnRenderThread()) GlStateManager._deleteTexture(texture);
        else RenderSystem.recordRenderCall(() -> GlStateManager._deleteTexture(texture));
    }

    @Override
    public boolean isPauseScreen() { return true; }
}
