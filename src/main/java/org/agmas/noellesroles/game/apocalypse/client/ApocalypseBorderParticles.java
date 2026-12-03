package org.agmas.noellesroles.game.apocalypse.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Renders a layered Minecraft-native particle flow strictly inside the outer screen border band:
 * - Pure noise-free multi-knight silk rim glow + corner convergence glow
 * - 3 parallax depth layers (edge mist/specters, crisp core vanilla sprites, micro stardust)
 * - Rounded-corner perimeter streaming so particles bank smoothly around all 4 corners
 * - Delicate pixel-art trailing embers/wisps on fast luminous sprites
 * - Awakening surge acceleration burst & 4-seal golden apocalyptic glints
 */
final class ApocalypseBorderParticles {
    private static final int[] TARGET_COUNTS = { 0, 58, 84, 108, 122 };
    private static final int FOUR_SEAL_GLINT_TARGET = 14;
    private static final int TRAIL_SAMPLES = 3;
    private static final float TRAIL_INTERVAL = 0.042F;

    private static final int[] KNIGHT_RIM_COLORS = {
            0x44EB64, // White: plague emerald
            0xFF3A28, // Red: war crimson
            0x9A3DFF, // Black: void violet
            0x3CE4FA  // Pale: frost cyan
    };

    private static final ResourceLocation[] WHITE_EFFECT = seq("effect", 8);
    private static final ResourceLocation[] WHITE_SPELL = seq("spell", 8);
    private static final ResourceLocation[] WHITE_GLITTER = seq("glitter", 8);
    private static final ResourceLocation[] WHITE_MIST = seq("big_smoke", 12);

    private static final ResourceLocation[] RED_FLAME = { single("flame") };
    private static final ResourceLocation[] RED_LAVA = { single("lava") };
    private static final ResourceLocation[] RED_SPARK = seq("spark", 8);
    private static final ResourceLocation[] RED_TRIAL = seq("trial_spawner_detection", 5);
    private static final ResourceLocation[] RED_HAZE = seq("big_smoke", 12);

    private static final ResourceLocation[] BLACK_VOID = seq("generic", 8);
    private static final ResourceLocation[] BLACK_SMOKE = seq("big_smoke", 12);
    private static final ResourceLocation[] BLACK_GLYPH = sgaGlyphs();

    private static final ResourceLocation[] PALE_SOUL_FLAME = { single("soul_fire_flame") };
    private static final ResourceLocation[] PALE_SOUL = seq("soul", 11);
    private static final ResourceLocation[] PALE_SCULK = seq("sculk_soul", 11);
    private static final ResourceLocation[] PALE_GLOW = { single("glow") };

    private static final ResourceLocation[] GOLD_GLINT = { single("glint") };
    private static final ResourceLocation[] GOLD_SPARK = seq("spark", 8);

    private static final List<BorderParticle> PARTICLES = new ArrayList<>(160);
    private static final Random RNG = new Random();
    private static final float[] POS_OUT = new float[2];

    private static long lastFrameNanos = -1L;
    private static float spawnCarry = 0F;
    private static float surgeStrength = 0F;
    private static int surgeKnight = -1;
    private static float rimPhase = 0F;
    private static int lastWidth = 0;
    private static int lastHeight = 0;

    private ApocalypseBorderParticles() { }

    static void clear() {
        PARTICLES.clear();
        lastFrameNanos = -1L;
        spawnCarry = 0F;
        surgeStrength = 0F;
        surgeKnight = -1;
        rimPhase = 0F;
        lastWidth = 0;
        lastHeight = 0;
    }

    static void onKnightAwakened(int knightOrdinal) {
        if (knightOrdinal < 0 || knightOrdinal > 3) return;
        surgeStrength = 1.0F;
        surgeKnight = knightOrdinal;
        if (lastWidth <= 0 || lastHeight <= 0) return;
        float band = borderBand(lastWidth, lastHeight);
        for (int i = 0; i < 24; i++) {
            int layer = i < 4 ? 0 : (i < 16 ? 1 : 2);
            BorderParticle p = createParticle(knightOrdinal, layer, lastWidth, lastHeight, band);
            // Distribute evenly around all 4 edges with tiny stagger so the surge blooms smoothly as shockwave hits rim
            p.u = ((i / 24F) + RNG.nextFloat() * 0.04F) % 1F;
            p.age = -i * 0.012F;
            p.speedMul *= 1.35F;
            sampleRoundedRect(p.u, p.baseDepth, lastWidth, lastHeight, band, POS_OUT);
            p.initPos(POS_OUT[0], POS_OUT[1]);
            PARTICLES.add(p);
        }
    }

    static void render(GuiGraphics graphics, Minecraft client, int revealedMask, float ambientOpacity) {
        int mask = revealedMask & 15;
        if (mask == 0 || ambientOpacity <= 0.01F) {
            if (!PARTICLES.isEmpty() || surgeStrength > 0F) clear();
            return;
        }
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        if (width < 48 || height < 48) return;

        lastWidth = width;
        lastHeight = height;

        long now = Util.getNanos();
        float dt = lastFrameNanos < 0L ? 0.016F : Mth.clamp((now - lastFrameNanos) / 1_000_000_000F, 0F, 0.05F);
        lastFrameNanos = now;

        float band = borderBand(width, height);
        int sealCount = Mth.clamp(Integer.bitCount(mask), 1, 4);
        int targetCount = TARGET_COUNTS[sealCount] + (sealCount == 4 ? FOUR_SEAL_GLINT_TARGET : 0);

        if (!client.isPaused()) {
            rimPhase += dt * 0.14F;
            if (surgeStrength > 0.001F) {
                surgeStrength *= (float) Math.exp(-dt * 1.45);
                if (surgeStrength < 0.002F) surgeStrength = 0F;
            }
            stepParticles(dt, width, height, band, mask, sealCount);
            refillParticles(dt, width, height, band, mask, sealCount, targetCount);
        }

        float globalAlpha = Mth.clamp(ambientOpacity / 0.72F, 0F, 1F);
        if (globalAlpha <= 0.01F) return;

        // Flush pending GUI batches so our noise-free silk rim glow sits cleanly underneath all particles
        graphics.flush();
        drawSilkRimGlow(graphics, width, height, band, mask, sealCount, globalAlpha);

        if (PARTICLES.isEmpty()) return;

        RenderSystem.enableBlend();

        // Pass 1: Background & core alpha-blended particles (edge mist, void smoke, potion swirls, phantom souls)
        RenderSystem.defaultBlendFunc();
        drawPass(graphics, width, height, band, globalAlpha, false);

        // Pass 2: Luminous additive particles + curved pixel trails (flames, embers, spores, soul fire, runes, gold glints)
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        drawPass(graphics, width, height, band, globalAlpha, true);

        RenderSystem.defaultBlendFunc();
        graphics.setColor(1F, 1F, 1F, 1F);
    }

    /**
     * Pure linear-gradient silk rim backing + 4-corner convergence glow (100% noise-free, zero jitter).
     */
    private static void drawSilkRimGlow(GuiGraphics graphics, int width, int height, float band,
                                        int mask, int sealCount, float globalAlpha) {
        int[] cornerColors = resolveCornerColors(mask, sealCount);
        float surgeBoost = surgeStrength * surgeStrength;
        int surgeRgb = surgeKnight >= 0 && surgeKnight < 4 ? KNIGHT_RIM_COLORS[surgeKnight] : cornerColors[0];

        float rimDepth = band * (0.86F + 0.06F * (sealCount - 1) / 3F);
        float baseEdgeAlpha = (0.14F + 0.03F * (sealCount - 1) + 0.14F * surgeBoost) * globalAlpha;
        float cornerAlpha = (0.16F + 0.035F * (sealCount - 1) + 0.12F * surgeBoost) * globalAlpha;

        int cTL = blendRgb(cornerColors[0], surgeRgb, surgeBoost * 0.65F);
        int cTR = blendRgb(cornerColors[1], surgeRgb, surgeBoost * 0.65F);
        int cBR = blendRgb(cornerColors[2], surgeRgb, surgeBoost * 0.65F);
        int cBL = blendRgb(cornerColors[3], surgeRgb, surgeBoost * 0.65F);

        Matrix4f mat = graphics.pose().last().pose();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float w = width;
        float h = height;
        float d = rimDepth;

        // 4 seamless mitered edge ribbons (outer edge = silk glow, inner margin = 0 alpha)
        // Top strip
        addQuad(buf, mat, 0F, 0F, cTL, baseEdgeAlpha,
                w, 0F, cTR, baseEdgeAlpha,
                w - d, d, cTR, 0F,
                d, d, cTL, 0F);
        // Right strip
        addQuad(buf, mat, w, 0F, cTR, baseEdgeAlpha,
                w, h, cBR, baseEdgeAlpha,
                w - d, h - d, cBR, 0F,
                w - d, d, cTR, 0F);
        // Bottom strip
        addQuad(buf, mat, w, h, cBR, baseEdgeAlpha,
                0F, h, cBL, baseEdgeAlpha,
                d, h - d, cBL, 0F,
                w - d, h - d, cBR, 0F);
        // Left strip
        addQuad(buf, mat, 0F, h, cBL, baseEdgeAlpha,
                0F, 0F, cTL, baseEdgeAlpha,
                d, d, cTL, 0F,
                d, h - d, cBL, 0F);

        // 4 subtle luminous corner pockets (golden-kissed when all 4 seals are open)
        float cw = band * 2.1F;
        float ch = band * 1.9F;
        int gold = 0xFFE394;
        float goldMix = sealCount == 4 ? 0.22F : 0F;
        addCornerPocket(buf, mat, 0F, 0F, cw, ch, blendRgb(cTL, gold, goldMix), cornerAlpha);
        addCornerPocket(buf, mat, w, 0F, -cw, ch, blendRgb(cTR, gold, goldMix), cornerAlpha);
        addCornerPocket(buf, mat, w, h, -cw, -ch, blendRgb(cBR, gold, goldMix), cornerAlpha);
        addCornerPocket(buf, mat, 0F, h, cw, -ch, blendRgb(cBL, gold, goldMix), cornerAlpha);

        BufferUploader.drawWithShader(buf.buildOrThrow());
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
    }

    private static int[] resolveCornerColors(int mask, int sealCount) {
        int[] active = new int[4];
        int count = 0;
        for (int i = 0; i < 4; i++) {
            if ((mask & (1 << i)) != 0) active[count++] = KNIGHT_RIM_COLORS[i];
        }
        if (count == 0) return new int[] { KNIGHT_RIM_COLORS[0], KNIGHT_RIM_COLORS[0], KNIGHT_RIM_COLORS[0], KNIGHT_RIM_COLORS[0] };
        int[] out = new int[4];
        if (count == 1) {
            for (int c = 0; c < 4; c++) out[c] = active[0];
            return out;
        }
        // Smoothly cycle active Horsemen colors around the 4 corners at a serene pace (zero snaps)
        for (int c = 0; c < 4; c++) {
            float pos = ((c * (count / 4F)) + rimPhase * 0.25F) % count;
            if (pos < 0F) pos += count;
            int idx0 = ((int) Math.floor(pos)) % count;
            int idx1 = (idx0 + 1) % count;
            float frac = pos - (float) Math.floor(pos);
            float smooth = frac * frac * (3F - 2F * frac);
            out[c] = blendRgb(active[idx0], active[idx1], smooth);
        }
        return out;
    }

    private static void addCornerPocket(BufferBuilder buf, Matrix4f mat, float cx, float cy,
                                        float dx, float dy, int rgb, float alpha) {
        addQuad(buf, mat,
                cx, cy, rgb, alpha,
                cx + dx, cy, rgb, 0F,
                cx + dx, cy + dy, rgb, 0F,
                cx, cy + dy, rgb, 0F);
    }

    private static void addQuad(BufferBuilder buf, Matrix4f mat,
                                float x0, float y0, int c0, float a0,
                                float x1, float y1, int c1, float a1,
                                float x2, float y2, int c2, float a2,
                                float x3, float y3, int c3, float a3) {
        putVertex(buf, mat, x0, y0, c0, a0);
        putVertex(buf, mat, x1, y1, c1, a1);
        putVertex(buf, mat, x2, y2, c2, a2);
        putVertex(buf, mat, x3, y3, c3, a3);
    }

    private static void putVertex(BufferBuilder buf, Matrix4f mat, float x, float y, int rgb, float alpha) {
        buf.addVertex(mat, x, y, 0F).setColor(
                ((rgb >> 16) & 255) / 255F,
                ((rgb >> 8) & 255) / 255F,
                (rgb & 255) / 255F,
                Mth.clamp(alpha, 0F, 1F));
    }

    private static void stepParticles(float dt, int width, int height, float band, int mask, int sealCount) {
        float perimeter = Math.max(200F, 2F * (width + height));
        float surgeSpeedMul = 1.0F + 2.1F * surgeStrength * surgeStrength;

        Iterator<BorderParticle> it = PARTICLES.iterator();
        while (it.hasNext()) {
            BorderParticle p = it.next();
            p.age += dt;
            if (p.age < 0F) continue;
            boolean stillValid = p.knight == 4 ? sealCount == 4 : (mask & (1 << p.knight)) != 0;
            if (p.age >= p.lifetime || !stillValid) {
                it.remove();
                continue;
            }

            float pxSpeed = p.tangentSpeed * p.speedMul * surgeSpeedMul;
            p.u += (pxSpeed * dt) / perimeter;
            p.u = p.u - (float) Math.floor(p.u);
            p.angle += p.angularSpeed * dt;

            // Gentle radial weave strictly inside the border band
            float currentDepth = Mth.clamp(
                    p.baseDepth + Mth.sin(p.age * p.waveFreq + p.phase) * p.waveAmp + p.depthDrift * p.age,
                    2.5F, band * 1.05F);
            sampleRoundedRect(p.u, currentDepth, width, height, band, POS_OUT);
            p.x = POS_OUT[0];
            p.y = POS_OUT[1];

            // Record smooth framerate-independent trail history for curved comet tails
            if (p.hasTrail) {
                p.trailTimer += dt;
                if (p.trailTimer >= TRAIL_INTERVAL) {
                    p.trailTimer -= TRAIL_INTERVAL;
                    p.pushTrail(p.x, p.y);
                }
            }
        }
    }

    private static void refillParticles(float dt, int width, int height, float band, int mask, int sealCount, int targetCount) {
        if (PARTICLES.isEmpty()) {
            int seedCount = Math.min(targetCount, 42);
            for (int i = 0; i < seedCount; i++) {
                int knight = pickSeedKnight(mask, sealCount, i);
                int layer = pickLayer(knight);
                BorderParticle p = createParticle(knight, layer, width, height, band);
                p.age = RNG.nextFloat() * p.lifetime * 0.65F;
                sampleRoundedRect(p.u, p.baseDepth, width, height, band, POS_OUT);
                p.initPos(POS_OUT[0], POS_OUT[1]);
                PARTICLES.add(p);
            }
            return;
        }
        int deficit = targetCount - PARTICLES.size();
        if (deficit <= 0) return;

        float rate = Math.max(16F, deficit * 2.8F);
        spawnCarry += rate * dt;
        int toSpawn = Math.min(deficit, Math.min(8, (int) spawnCarry));
        spawnCarry -= toSpawn;
        for (int i = 0; i < toSpawn; i++) {
            int knight = pickBalancedKnight(mask, sealCount);
            int layer = pickLayer(knight);
            BorderParticle p = createParticle(knight, layer, width, height, band);
            sampleRoundedRect(p.u, p.baseDepth, width, height, band, POS_OUT);
            p.initPos(POS_OUT[0], POS_OUT[1]);
            PARTICLES.add(p);
        }
    }

    private static void drawPass(GuiGraphics graphics, int width, int height, float band, float globalAlpha, boolean additive) {
        var pose = graphics.pose();
        for (BorderParticle p : PARTICLES) {
            if (p.additive != additive || p.age < 0F) continue;
            float life = Mth.clamp(p.age / p.lifetime, 0F, 1F);
            float fadeIn = smoothstep(0F, 0.18F, life);
            float fadeOut = 1F - smoothstep(0.72F, 1F, life);

            float distEdge = Math.min(Math.min(p.x, width - p.x), Math.min(p.y, height - p.y));
            float innerFade = 1F - smoothstep(band * 0.68F, band * 1.16F, distEdge);
            float alpha = p.baseAlpha * fadeIn * fadeOut * innerFade * globalAlpha;
            if (alpha <= 0.015F) continue;

            ResourceLocation texture = p.frameTexture(life);
            float drawSize = p.size * (p.scaleStart + (p.scaleEnd - p.scaleStart) * life);
            if (drawSize < 1.8F) continue;

            // Draw trailing embers/wisps first (progressively smaller & softer along curved path)
            if (p.hasTrail && p.trailCount > 0) {
                for (int t = p.trailCount - 1; t >= 0; t--) {
                    float frac = (t + 1F) / (TRAIL_SAMPLES + 1F);
                    float tAlpha = alpha * (0.44F * (1F - frac));
                    if (tAlpha <= 0.012F) continue;
                    float tSize = drawSize * (0.72F - 0.16F * t);
                    drawSprite(graphics, pose, texture, p.trailX[t], p.trailY[t], p.angle, tSize, p.r, p.g, p.b, tAlpha);
                }
            }

            drawSprite(graphics, pose, texture, p.x, p.y, p.angle, drawSize, p.r, p.g, p.b, alpha);
        }
    }

    private static void drawSprite(GuiGraphics graphics, com.mojang.blaze3d.vertex.PoseStack pose,
                                   ResourceLocation texture, float x, float y, float angle, float drawSize,
                                   float r, float g, float b, float alpha) {
        pose.pushPose();
        pose.translate(x, y, 0F);
        if (angle != 0F) {
            pose.mulPose(Axis.ZP.rotation(angle));
        }
        float unitScale = drawSize / 16F;
        pose.scale(unitScale, unitScale, 1F);
        graphics.setColor(r, g, b, alpha);
        graphics.blit(texture, -8, -8, 0F, 0F, 16, 16, 16, 16);
        pose.popPose();
    }

    /**
     * Maps normalized perimeter coordinate u in [0, 1) and inward depth d onto a C1-smooth rounded rectangle
     * inset from the viewport edge, so particles glide smoothly around all 4 corners with zero jumps.
     */
    private static void sampleRoundedRect(float u, float d, int width, int height, float band, float[] out) {
        float w = width;
        float h = height;
        float inset = Mth.clamp(d, 2F, Math.min(w, h) * 0.25F);
        float iw = Math.max(8F, w - 2F * inset);
        float ih = Math.max(8F, h - 2F * inset);
        float cr = Math.min(band * 0.78F, Math.min(iw, ih) * 0.28F);

        float topLen = Math.max(0F, iw - 2F * cr);
        float sideLen = Math.max(0F, ih - 2F * cr);
        float arcLen = Mth.HALF_PI * cr;
        float total = 2F * topLen + 2F * sideLen + 4F * arcLen;
        float s = (u - (float) Math.floor(u)) * total;

        // Top straight
        if (s < topLen) {
            out[0] = inset + cr + s;
            out[1] = inset;
            return;
        }
        s -= topLen;
        // Top-Right corner arc (-PI/2 -> 0)
        if (s < arcLen) {
            float a = -Mth.HALF_PI + (s / Math.max(0.001F, arcLen)) * Mth.HALF_PI;
            out[0] = (w - inset - cr) + Mth.cos(a) * cr;
            out[1] = (inset + cr) + Mth.sin(a) * cr;
            return;
        }
        s -= arcLen;
        // Right straight
        if (s < sideLen) {
            out[0] = w - inset;
            out[1] = inset + cr + s;
            return;
        }
        s -= sideLen;
        // Bottom-Right corner arc (0 -> PI/2)
        if (s < arcLen) {
            float a = (s / Math.max(0.001F, arcLen)) * Mth.HALF_PI;
            out[0] = (w - inset - cr) + Mth.cos(a) * cr;
            out[1] = (h - inset - cr) + Mth.sin(a) * cr;
            return;
        }
        s -= arcLen;
        // Bottom straight
        if (s < topLen) {
            out[0] = (w - inset - cr) - s;
            out[1] = h - inset;
            return;
        }
        s -= topLen;
        // Bottom-Left corner arc (PI/2 -> PI)
        if (s < arcLen) {
            float a = Mth.HALF_PI + (s / Math.max(0.001F, arcLen)) * Mth.HALF_PI;
            out[0] = (inset + cr) + Mth.cos(a) * cr;
            out[1] = (h - inset - cr) + Mth.sin(a) * cr;
            return;
        }
        s -= arcLen;
        // Left straight
        if (s < sideLen) {
            out[0] = inset;
            out[1] = (h - inset - cr) - s;
            return;
        }
        s -= sideLen;
        // Top-Left corner arc (PI -> 3*PI/2)
        float a = Mth.PI + (s / Math.max(0.001F, arcLen)) * Mth.HALF_PI;
        out[0] = (inset + cr) + Mth.cos(a) * cr;
        out[1] = (inset + cr) + Mth.sin(a) * cr;
    }

    private static BorderParticle createParticle(int knight, int layer, int width, int height, float band) {
        BorderParticle p = new BorderParticle();
        p.knight = knight;
        p.u = RNG.nextFloat();
        p.phase = RNG.nextFloat() * Mth.TWO_PI;
        p.scaleStart = 0.86F;
        p.scaleEnd = 1.06F;
        p.speedMul = 1.0F;

        // Parallax depth placement by layer
        if (layer == 0) {
            // Far outer soft mist / large edge silhouette
            p.baseDepth = 3F + RNG.nextFloat() * (band * 0.42F);
            p.waveAmp = range(1.5F, 3.2F);
        } else if (layer == 1) {
            // Core crisp vanilla sprites across primary border zone
            p.baseDepth = 4F + (float) Math.pow(RNG.nextFloat(), 1.25) * Math.max(8F, band * 0.78F);
            p.waveAmp = range(2.5F, 5.5F);
        } else {
            // Fine luminous stardust spanning the full feathered border width
            p.baseDepth = 3F + RNG.nextFloat() * Math.max(10F, band * 0.96F);
            p.waveAmp = range(3.0F, 6.5F);
        }

        switch (knight) {
            case 0 -> configureWhite(p, layer);
            case 1 -> configureRed(p, layer);
            case 2 -> configureBlack(p, layer);
            case 3 -> configurePale(p, layer);
            default -> configureApocalypseGold(p, layer);
        }
        return p;
    }

    private static void configureWhite(BorderParticle p, int layer) {
        // Pestilence: layered emerald miasma, potion swirls & trailing acid spores
        if (layer == 0) {
            p.frames = WHITE_MIST;
            p.setColor(0x2EA84C);
            p.baseAlpha = 0.32F;
            p.size = range(16F, 22F);
            p.additive = false;
            p.angularSpeed = range(-0.18F, 0.18F);
            p.tangentSpeed = range(11F, 18F);
            p.lifetime = range(4.0F, 6.0F);
        } else if (layer == 2) {
            p.frames = WHITE_GLITTER;
            p.setColor(0xD8FFB4);
            p.baseAlpha = 0.86F;
            p.size = range(4.5F, 7.5F);
            p.additive = true;
            p.hasTrail = true;
            p.angularSpeed = range(-0.55F, 0.55F);
            p.tangentSpeed = range(26F, 42F);
            p.lifetime = range(2.4F, 4.0F);
        } else {
            float pick = RNG.nextFloat();
            if (pick < 0.45F) {
                p.frames = WHITE_EFFECT;
                p.setColor(0x52EE68);
                p.baseAlpha = 0.76F;
                p.size = range(9F, 14F);
                p.additive = false;
                p.angularSpeed = range(-0.4F, 0.4F);
            } else if (pick < 0.75F) {
                p.frames = WHITE_SPELL;
                p.setColor(0x8AF87A);
                p.baseAlpha = 0.70F;
                p.size = range(8F, 13F);
                p.additive = false;
                p.angularSpeed = range(-0.3F, 0.3F);
            } else {
                p.frames = WHITE_GLITTER;
                p.setColor(0xCCFFA0);
                p.baseAlpha = 0.88F;
                p.size = range(8F, 11.5F);
                p.additive = true;
                p.hasTrail = true;
                p.angularSpeed = range(-0.5F, 0.5F);
            }
            p.tangentSpeed = range(18F, 32F);
            p.lifetime = range(3.0F, 4.8F);
        }
        p.waveFreq = range(0.95F, 1.55F);
    }

    private static void configureRed(BorderParticle p, int layer) {
        // Strife: blazing flames, molten embers & fiery comet sparks sweeping upward on both left & right sides
        boolean onRightHalf = p.u > 0.22F && p.u < 0.62F;
        float dirSign = onRightHalf ? -1F : 1F; // Right side flows CCW (upward), left side flows CW (upward)!
        if (layer == 0) {
            p.frames = RED_HAZE;
            p.setColor(0xB82418);
            p.baseAlpha = 0.30F;
            p.size = range(15F, 21F);
            p.additive = false;
            p.angularSpeed = range(-0.2F, 0.2F);
            p.tangentSpeed = dirSign * range(14F, 22F);
            p.lifetime = range(3.4F, 5.2F);
        } else if (layer == 2) {
            p.frames = RED_SPARK;
            p.setColor(0xFFCB66);
            p.baseAlpha = 0.90F;
            p.size = range(4.5F, 7.5F);
            p.additive = true;
            p.hasTrail = true;
            p.angularSpeed = range(-0.8F, 0.8F);
            p.tangentSpeed = dirSign * range(34F, 56F);
            p.lifetime = range(1.9F, 3.2F);
        } else {
            float pick = RNG.nextFloat();
            if (pick < 0.36F) {
                p.frames = RED_FLAME;
                p.setColor(0xFFE6AC);
                p.baseAlpha = 0.92F;
                p.size = range(9F, 14F);
                p.additive = true;
                p.hasTrail = true;
                p.angularSpeed = 0F;
            } else if (pick < 0.68F) {
                p.frames = RED_LAVA;
                p.setColor(0xFF7036);
                p.baseAlpha = 0.90F;
                p.size = range(8F, 12F);
                p.additive = true;
                p.hasTrail = true;
                p.angularSpeed = range(-0.4F, 0.4F);
            } else {
                p.frames = RED_TRIAL;
                p.setColor(0xFF5634);
                p.baseAlpha = 0.86F;
                p.size = range(9F, 13F);
                p.additive = true;
                p.angularSpeed = 0F;
            }
            p.scaleStart = 0.96F;
            p.scaleEnd = 0.64F;
            p.tangentSpeed = dirSign * range(24F, 44F);
            p.lifetime = range(2.3F, 3.8F);
        }
        p.waveFreq = range(1.25F, 1.95F);
    }

    private static void configureBlack(BorderParticle p, int layer) {
        // Famine: counter-clockwise void shroud, deep violet dust & trailing arcane glyphs
        if (layer == 0) {
            p.frames = BLACK_SMOKE;
            p.setColor(0x47177A);
            p.baseAlpha = 0.40F;
            p.size = range(16F, 24F);
            p.additive = false;
            p.scaleStart = 0.88F;
            p.scaleEnd = 1.24F;
            p.angularSpeed = range(-0.2F, 0.2F);
            p.tangentSpeed = -range(10F, 18F);
            p.lifetime = range(4.2F, 6.2F);
        } else if (layer == 2) {
            p.frames = BLACK_VOID;
            p.setColor(0xC278FF);
            p.baseAlpha = 0.86F;
            p.size = range(4.5F, 7.5F);
            p.additive = true;
            p.hasTrail = true;
            p.angularSpeed = range(-0.7F, 0.7F);
            p.tangentSpeed = -range(26F, 42F);
            p.lifetime = range(2.5F, 4.2F);
        } else {
            float pick = RNG.nextFloat();
            if (pick < 0.62F) {
                p.frames = BLACK_VOID;
                p.setColor(RNG.nextBoolean() ? 0xA855FF : 0x7A2CE0);
                p.baseAlpha = 0.84F;
                p.size = range(8.5F, 13.5F);
                p.additive = false;
                p.angularSpeed = range(-0.55F, 0.55F);
            } else {
                p.frames = BLACK_GLYPH;
                p.staticFrameIndex = RNG.nextInt(BLACK_GLYPH.length);
                p.setColor(0xDC98FF);
                p.baseAlpha = 0.84F;
                p.size = range(8.5F, 11.5F);
                p.additive = true;
                p.hasTrail = true;
                p.angularSpeed = 0F;
            }
            p.tangentSpeed = -range(16F, 30F);
            p.lifetime = range(3.2F, 5.2F);
        }
        p.waveFreq = range(0.85F, 1.4F);
    }

    private static void configurePale(BorderParticle p, int layer) {
        // Death: drifting phantom soul specters, trailing cyan soul fire & icy frost stars
        if (layer == 0) {
            p.frames = PALE_SOUL;
            p.setColor(0xA6F7FF);
            p.baseAlpha = 0.36F;
            p.size = range(15F, 21F);
            p.additive = false;
            p.angularSpeed = 0F;
            p.tangentSpeed = range(10F, 17F);
            p.lifetime = range(4.2F, 6.2F);
        } else if (layer == 2) {
            p.frames = PALE_GLOW;
            p.setColor(0xECFEFF);
            p.baseAlpha = 0.86F;
            p.size = range(4.5F, 7.5F);
            p.additive = true;
            p.hasTrail = true;
            p.angularSpeed = range(-0.35F, 0.35F);
            p.tangentSpeed = range(24F, 40F);
            p.lifetime = range(2.6F, 4.2F);
        } else {
            float pick = RNG.nextFloat();
            if (pick < 0.38F) {
                p.frames = PALE_SOUL_FLAME;
                p.setColor(0x9CF8FF);
                p.baseAlpha = 0.90F;
                p.size = range(9F, 14F);
                p.additive = true;
                p.hasTrail = true;
                p.angularSpeed = 0F;
            } else if (pick < 0.68F) {
                p.frames = PALE_SOUL;
                p.setColor(0xD2FEFF);
                p.baseAlpha = 0.76F;
                p.size = range(10F, 15F);
                p.additive = false;
                p.angularSpeed = 0F;
            } else {
                p.frames = PALE_SCULK;
                p.setColor(0x6BE9FA);
                p.baseAlpha = 0.84F;
                p.size = range(9F, 13.5F);
                p.additive = true;
                p.hasTrail = true;
                p.angularSpeed = 0F;
            }
            p.tangentSpeed = range(16F, 28F);
            p.lifetime = range(3.2F, 5.0F);
        }
        p.waveFreq = range(0.85F, 1.45F);
    }

    private static void configureApocalypseGold(BorderParticle p, int layer) {
        // 4-Seal Climax: sacred apocalyptic golden glints weaving around the four-horsemen border
        boolean glint = RNG.nextFloat() < 0.58F;
        p.frames = glint ? GOLD_GLINT : GOLD_SPARK;
        p.setColor(RNG.nextFloat() < 0.55F ? 0xFFE694 : 0xFFF7D6);
        p.baseAlpha = 0.88F;
        p.size = layer == 2 ? range(5F, 8F) : range(7.5F, 11.5F);
        p.additive = true;
        p.hasTrail = true;
        p.angularSpeed = range(-0.6F, 0.6F);
        p.tangentSpeed = (RNG.nextBoolean() ? 1F : -1F) * range(24F, 42F);
        p.lifetime = range(2.4F, 4.0F);
        p.waveFreq = range(1.0F, 1.6F);
    }

    private static int pickLayer(int knight) {
        if (knight == 4) return RNG.nextFloat() < 0.55F ? 2 : 1;
        float roll = RNG.nextFloat();
        if (roll < 0.14F) return 0; // Edge mist / large specter depth layer
        if (roll < 0.68F) return 1; // Core crisp vanilla sprites
        return 2;                   // Fast fine stardust / micro-sparks
    }

    private static int pickSeedKnight(int mask, int sealCount, int idx) {
        if (sealCount == 4 && idx % 9 == 0) return 4;
        int count = Integer.bitCount(mask);
        int pick = idx % Math.max(1, count);
        for (int i = 0; i < 4; i++) {
            if ((mask & (1 << i)) != 0) {
                if (pick == 0) return i;
                pick--;
            }
        }
        return 0;
    }

    private static int pickBalancedKnight(int mask, int sealCount) {
        int[] counts = new int[5];
        for (BorderParticle p : PARTICLES) {
            if (p.knight >= 0 && p.knight < 5) counts[p.knight]++;
        }
        if (sealCount == 4 && counts[4] < FOUR_SEAL_GLINT_TARGET && RNG.nextFloat() < 0.25F) {
            return 4;
        }
        int bestKnight = -1;
        int bestScore = Integer.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            if ((mask & (1 << i)) == 0) continue;
            int score = counts[i] * 4 + RNG.nextInt(4);
            if (score < bestScore) {
                bestScore = score;
                bestKnight = i;
            }
        }
        return bestKnight >= 0 ? bestKnight : 0;
    }

    private static int blendRgb(int a, int b, float t) {
        float f = Mth.clamp(t, 0F, 1F);
        int r = Math.round(Mth.lerp(f, (a >> 16) & 255, (b >> 16) & 255));
        int g = Math.round(Mth.lerp(f, (a >> 8) & 255, (b >> 8) & 255));
        int bl = Math.round(Mth.lerp(f, a & 255, b & 255));
        return (r << 16) | (g << 8) | bl;
    }

    private static float borderBand(int width, int height) {
        return Mth.clamp(Math.min(width, height) * 0.11F, 26F, 46F);
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Mth.clamp((x - edge0) / Math.max(0.0001F, edge1 - edge0), 0F, 1F);
        return t * t * (3F - 2F * t);
    }

    private static float range(float min, float max) {
        return min + RNG.nextFloat() * (max - min);
    }

    private static ResourceLocation single(String name) {
        return ResourceLocation.withDefaultNamespace("textures/particle/" + name + ".png");
    }

    private static ResourceLocation[] seq(String prefix, int count) {
        ResourceLocation[] out = new ResourceLocation[count];
        for (int i = 0; i < count; i++) {
            out[i] = ResourceLocation.withDefaultNamespace("textures/particle/" + prefix + "_" + i + ".png");
        }
        return out;
    }

    private static ResourceLocation[] sgaGlyphs() {
        ResourceLocation[] out = new ResourceLocation[26];
        for (int i = 0; i < 26; i++) {
            out[i] = ResourceLocation.withDefaultNamespace("textures/particle/sga_" + (char) ('a' + i) + ".png");
        }
        return out;
    }

    private static final class BorderParticle {
        int knight;
        float u;
        float baseDepth;
        float depthDrift;
        float x;
        float y;
        float tangentSpeed;
        float speedMul = 1F;
        float age;
        float lifetime;
        float size;
        float scaleStart;
        float scaleEnd;
        float angle;
        float angularSpeed;
        float phase;
        float waveFreq;
        float waveAmp;
        float r = 1F;
        float g = 1F;
        float b = 1F;
        float baseAlpha = 0.8F;
        boolean additive;
        boolean hasTrail;
        int staticFrameIndex = -1;
        ResourceLocation[] frames;

        float trailTimer;
        int trailCount;
        final float[] trailX = new float[TRAIL_SAMPLES];
        final float[] trailY = new float[TRAIL_SAMPLES];

        void initPos(float startX, float startY) {
            x = startX;
            y = startY;
            trailCount = 0;
            trailTimer = 0F;
        }

        void pushTrail(float px, float py) {
            for (int i = TRAIL_SAMPLES - 1; i > 0; i--) {
                trailX[i] = trailX[i - 1];
                trailY[i] = trailY[i - 1];
            }
            trailX[0] = px;
            trailY[0] = py;
            if (trailCount < TRAIL_SAMPLES) trailCount++;
        }

        void setColor(int rgb) {
            r = ((rgb >> 16) & 255) / 255F;
            g = ((rgb >> 8) & 255) / 255F;
            b = (rgb & 255) / 255F;
        }

        ResourceLocation frameTexture(float life) {
            if (frames.length == 1) return frames[0];
            if (staticFrameIndex >= 0) return frames[staticFrameIndex];
            int idx = Mth.clamp((int) (life * frames.length), 0, frames.length - 1);
            return frames[idx];
        }
    }
}
