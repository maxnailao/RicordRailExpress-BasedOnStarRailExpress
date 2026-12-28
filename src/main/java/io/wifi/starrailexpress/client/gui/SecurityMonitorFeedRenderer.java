/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.client.gui;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.ReporterTerminalClient;
import io.wifi.starrailexpress.client.SecurityCameraClientState;
import io.wifi.starrailexpress.compat.IrisHelper;
import io.wifi.starrailexpress.mixin.client.MinecraftRenderTargetAccessor;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/**
 * 监控台左上角小窗的实时画面：把「监控台本身」当成一台朝正面看的小摄像头。
 *
 * <p>主画面仍由 {@code SecurityCameraClientState} 接管主相机渲染当前选中的摄像头；
 * 这里在原版 {@code GameRenderer.renderLevel} 之前额外渲染一帧世界到离屏目标，
 * 渲染期间把 {@code Minecraft.mainRenderTarget} 临时换成离屏目标，
 * 因此 {@code LevelRenderer.renderLevel} 内部的辅助 RenderTarget（半透明、粒子、
 * 天气等）以及它们对主目标的深度拷贝都会自动落在离屏目标上，不需要改写世界渲染管线。
 *
 * <p>离屏目标与主渲染目标保持同样尺寸，避免辅助缓冲做深度 blit 时尺寸不匹配；
 * 小窗只是把这张全尺寸纹理缩放显示。两处视角共用区块渲染器，远距离切换
 * 会反复重排区块，因此只在用户主动开启时限频抓帧。
 */
public final class SecurityMonitorFeedRenderer {

    private static final long CAPTURE_INTERVAL_NS = 200_000_000L;
    private static final long SLOW_CAPTURE_NS = 100_000_000L;

    private static TextureTarget feedTarget;
    private static boolean hasFrame;
    private static boolean capturing;
    private static long lastCaptureNs;
    private static boolean suspended;

    private SecurityMonitorFeedRenderer() {
    }

    /** 离屏渲染进行中：相机接管逻辑据此改用监控台自身视角。 */
    public static boolean isCapturing() {
        return capturing;
    }

    /**
     * 在原版世界渲染之前抓一帧「监控台视角」。
     * 失败时只放弃小窗画面，绝不抛异常中断主画面渲染。
     */
    public static void capture(DeltaTracker deltaTracker) {
        if (capturing || suspended) {
            return;
        }
        boolean securityMode = SecurityCameraClientState.isInSecurityMode();
        boolean reporterMode = ReporterTerminalClient.isActive();
        if (!securityMode && !reporterMode) {
            return;
        }
        SREClientConfig config = SREClientConfig.instance();
        if (!config.enableSecurityCameraHUD || !config.enableSecurityMonitorFeed
                || config.ultraPerfMode || IrisHelper.isIrisShaderPackInUse()) {
            if (feedTarget != null) {
                close();
            }
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null || minecraft.options.hideGui
                || OpeningPresentationCoordinator.shouldSuppressGameplayHud()
                || (securityMode && SecurityCameraClientState.getCurrentCameraPos() == null)
                || (reporterMode && ReporterTerminalClient.targetCount() == 0)) {
            return;
        }
        long start = System.nanoTime();
        if (lastCaptureNs != 0 && start - lastCaptureNs < CAPTURE_INTERVAL_NS) {
            return;
        }

        RenderTarget original = minecraft.getMainRenderTarget();
        if (original == null || original.width <= 0 || original.height <= 0) {
            return;
        }
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting sorting = RenderSystem.getVertexSorting();
        RenderSystem.getModelViewStack().pushMatrix();
        capturing = true;
        // 世界渲染会改动 shader / 混合 / 深度 / 纹理槽等大量全局状态，整段包起来恢复，
        // 否则紧接着的摄像头主画面和后处理会用到小窗残留的状态。
        try (RenderState ignored = new RenderState()) {
            if (feedTarget == null) {
                feedTarget = new TextureTarget(original.width, original.height, true, Minecraft.ON_OSX);
                feedTarget.setClearColor(0.0F, 0.0F, 0.0F, 1.0F);
                feedTarget.setFilterMode(GL11.GL_LINEAR);
            } else if (feedTarget.width != original.width || feedTarget.height != original.height) {
                feedTarget.resize(original.width, original.height, Minecraft.ON_OSX);
            }
            ((MinecraftRenderTargetAccessor) minecraft).sre$setMainRenderTarget(feedTarget);
            feedTarget.clear(Minecraft.ON_OSX);
            feedTarget.bindWrite(true);
            // 内部会重新 setup 相机，CameraPositionMixin 在 capturing 期间使用监控台视角。
            minecraft.gameRenderer.renderLevel(deltaTracker);
            hasFrame = true;
        } catch (RuntimeException error) {
            suspended = true;
            SRE.LOGGER.warn("监控小窗渲染失败，本次查看期间已停用小窗", error);
        } finally {
            capturing = false;
            ((MinecraftRenderTargetAccessor) minecraft).sre$setMainRenderTarget(original);
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(projection, sorting);
            // 恢复主目标（顺带恢复 viewport），原版紧接着会往它上面渲染摄像头画面。
            original.bindWrite(true);
        }
        lastCaptureNs = System.nanoTime();
        long elapsed = lastCaptureNs - start;
        if (!suspended && elapsed >= SLOW_CAPTURE_NS) {
            suspended = true;
            SRE.LOGGER.warn("监控小窗单帧耗时 {} ms，本次查看期间已停用小窗", elapsed / 1_000_000L);
        }
        if (suspended) {
            releaseTarget();
        }
    }

    /**
     * 把离屏画面贴进 HUD 的小窗区域。
     *
     * @return 是否真的画出了画面；false 时调用方仅显示编号和时间。
     */
    public static boolean draw(GuiGraphics graphics, int x, int y, int width, int height) {
        if (!hasFrame || feedTarget == null || width <= 0 || height <= 0) {
            return false;
        }
        graphics.flush();
        try (RenderState ignored = new RenderState()) {
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.setShader(GameRenderer::getPositionTexShader);
            RenderSystem.setShaderTexture(0, feedTarget.getColorTextureId());

            Matrix4f pose = graphics.pose().last().pose();
            BufferBuilder builder = Tesselator.getInstance()
                    .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            // RenderTarget 的纹理原点在左下，GUI 原点在左上，v 需要翻转。
            builder.addVertex(pose, (float) x, (float) (y + height), 0.0F).setUv(0.0F, 0.0F);
            builder.addVertex(pose, (float) (x + width), (float) (y + height), 0.0F).setUv(1.0F, 0.0F);
            builder.addVertex(pose, (float) (x + width), (float) y, 0.0F).setUv(1.0F, 1.0F);
            builder.addVertex(pose, (float) x, (float) y, 0.0F).setUv(0.0F, 1.0F);
            BufferUploader.drawWithShader(builder.buildOrThrow());
        }
        return true;
    }

    /** 切换监控台时清掉旧画面，保留本次查看的停用状态。 */
    public static void reset() {
        hasFrame = false;
    }

    /** 退出监控模式时释放离屏缓冲；GL 资源只能在渲染线程销毁。 */
    public static void close() {
        if (feedTarget != null && !RenderSystem.isOnRenderThread()) {
            RenderSystem.recordRenderCall(SecurityMonitorFeedRenderer::close);
            return;
        }
        suspended = false;
        lastCaptureNs = 0;
        releaseTarget();
    }

    private static void releaseTarget() {
        if (feedTarget != null) {
            // destroyBuffers 会解绑当前帧缓冲。小窗可能在主画面即将绘制时停用。
            int drawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
            int readFbo = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
            feedTarget.destroyBuffers();
            feedTarget = null;
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFbo);
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFbo);
        }
        reset();
    }

    /** 在最终 GUI 合成点保存实际 GL 状态，同时通过 RenderSystem 恢复其状态缓存。 */
    private static final class RenderState implements AutoCloseable {
        private final boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST), blend = GL11.glIsEnabled(GL11.GL_BLEND),
                cull = GL11.glIsEnabled(GL11.GL_CULL_FACE), scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST),
                depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        private final int depthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC),
                srcRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), dstRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB),
                srcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), dstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA),
                drawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING),
                readFbo = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING),
                program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM), activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        private final int[] viewport = new int[4], scissorBox = new int[4], bindings = new int[4], shaderTextures = new int[4];
        private final float[] color = RenderSystem.getShaderColor().clone();
        private final ShaderInstance shader = RenderSystem.getShader();
        private static final java.nio.ByteBuffer MASK_SCRATCH = org.lwjgl.BufferUtils.createByteBuffer(4);
        private final int blendEquationRgb = GL11.glGetInteger(GL20.GL_BLEND_EQUATION_RGB),
                blendEquationAlpha = GL11.glGetInteger(GL20.GL_BLEND_EQUATION_ALPHA);
        private final boolean maskR, maskG, maskB, maskA;

        private RenderState() {
            GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport); GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, scissorBox);
            MASK_SCRATCH.clear();
            GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, MASK_SCRATCH);
            maskR = MASK_SCRATCH.get(0) != 0; maskG = MASK_SCRATCH.get(1) != 0;
            maskB = MASK_SCRATCH.get(2) != 0; maskA = MASK_SCRATCH.get(3) != 0;
            for (int i = 0; i < bindings.length; i++) {
                RenderSystem.activeTexture(GL13.GL_TEXTURE0 + i);
                bindings[i] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
                shaderTextures[i] = RenderSystem.getShaderTexture(i);
            }
            RenderSystem.activeTexture(activeTexture);
        }

        @Override public void close() {
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFbo);
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFbo);
            RenderSystem.viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            if (depth) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            RenderSystem.depthMask(depthMask); RenderSystem.depthFunc(depthFunc);
            if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
            RenderSystem.blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
            GL20.glBlendEquationSeparate(blendEquationRgb, blendEquationAlpha);
            if (cull) RenderSystem.enableCull(); else RenderSystem.disableCull();
            if (scissor) RenderSystem.enableScissor(scissorBox[0], scissorBox[1], scissorBox[2], scissorBox[3]);
            else RenderSystem.disableScissor();
            RenderSystem.colorMask(maskR, maskG, maskB, maskA);
            RenderSystem.setShaderColor(color[0], color[1], color[2], color[3]);
            RenderSystem.setShader(() -> shader);
            for (int i = 0; i < bindings.length; i++) {
                RenderSystem.setShaderTexture(i, shaderTextures[i]);
                RenderSystem.activeTexture(GL13.GL_TEXTURE0 + i); RenderSystem.bindTexture(bindings[i]);
            }
            RenderSystem.activeTexture(activeTexture); GlStateManager._glUseProgram(program);
        }
    }
}
