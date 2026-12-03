package org.agmas.noellesroles.game.apocalypse.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Renders genuine Minecraft vanilla particle textures flowing smoothly inside the screen's outer border band.
 * Active Horsemen share and mingle within the border simultaneously as seals are revealed.
 */
final class ApocalypseBorderParticles {
    private static final int[] TARGET_COUNTS = { 0, 44, 66, 86, 106 };

    private static final ResourceLocation[] WHITE_EFFECT = seq("effect", 8);
    private static final ResourceLocation[] WHITE_SPELL = seq("spell", 8);
    private static final ResourceLocation[] WHITE_GLITTER = seq("glitter", 8);

    private static final ResourceLocation[] RED_FLAME = { single("flame") };
    private static final ResourceLocation[] RED_LAVA = { single("lava") };
    private static final ResourceLocation[] RED_SPARK = seq("spark", 8);
    private static final ResourceLocation[] RED_TRIAL = seq("trial_spawner_detection", 5);

    private static final ResourceLocation[] BLACK_VOID = seq("generic", 8);
    private static final ResourceLocation[] BLACK_SMOKE = seq("big_smoke", 12);
    private static final ResourceLocation[] BLACK_GLYPH = sgaGlyphs();

    private static final ResourceLocation[] PALE_SOUL_FLAME = { single("soul_fire_flame") };
    private static final ResourceLocation[] PALE_SOUL = seq("soul", 11);
    private static final ResourceLocation[] PALE_SCULK = seq("sculk_soul", 11);
    private static final ResourceLocation[] PALE_GLOW = { single("glow") };

    private static final List<BorderParticle> PARTICLES = new ArrayList<>(128);
    private static final Random RNG = new Random();

    private static long lastFrameNanos = -1L;
    private static float spawnCarry = 0F;
    private static int lastWidth = 0;
    private static int lastHeight = 0;

    private ApocalypseBorderParticles() { }

    static void clear() {
        PARTICLES.clear();
        lastFrameNanos = -1L;
        spawnCarry = 0F;
        lastWidth = 0;
        lastHeight = 0;
    }

    static void onKnightAwakened(int knightOrdinal) {
        if (knightOrdinal < 0 || knightOrdinal > 3 || lastWidth <= 0 || lastHeight <= 0) return;
        float band = borderBand(lastWidth, lastHeight);
        for (int i = 0; i < 14; i++) {
            BorderParticle p = createParticle(knightOrdinal, lastWidth, lastHeight, band);
            // Slight stagger so the newly awakened knight's particles bloom smoothly across the rim
            p.age = -i * 0.04F;
            PARTICLES.add(p);
        }
    }

    static void render(GuiGraphics graphics, Minecraft client, int revealedMask, float ambientOpacity) {
        int mask = revealedMask & 15;
        if (mask == 0 || ambientOpacity <= 0.01F) {
            if (!PARTICLES.isEmpty()) clear();
            return;
        }
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        if (width < 40 || height < 40) return;

        if (lastWidth != width || lastHeight != height) {
            if (lastWidth > 0 && lastHeight > 0) {
                float sx = width / (float) lastWidth;
                float sy = height / (float) lastHeight;
                for (BorderParticle p : PARTICLES) {
                    p.x *= sx;
                    p.y *= sy;
                }
            }
            lastWidth = width;
            lastHeight = height;
        }

        long now = Util.getNanos();
        float dt = lastFrameNanos < 0L ? 0.016F : Mth.clamp((now - lastFrameNanos) / 1_000_000_000F, 0F, 0.05F);
        lastFrameNanos = now;

        float band = borderBand(width, height);
        int sealCount = Mth.clamp(Integer.bitCount(mask), 1, 4);
        int targetCount = TARGET_COUNTS[sealCount];

        if (!client.isPaused()) {
            stepParticles(dt, width, height, band, mask);
            refillParticles(dt, width, height, band, mask, targetCount);
        }

        if (PARTICLES.isEmpty()) return;

        float globalAlpha = Mth.clamp(ambientOpacity / 0.72F, 0F, 1F);
        RenderSystem.enableBlend();

        // Pass 1: Standard alpha-blended particles (mist, smoke, void dust, souls)
        RenderSystem.defaultBlendFunc();
        drawPass(graphics, width, height, band, globalAlpha, false);

        // Pass 2: Additive luminous particles (flames, embers, sparks, spores, soul fire, runes)
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        drawPass(graphics, width, height, band, globalAlpha, true);

        RenderSystem.defaultBlendFunc();
        graphics.setColor(1F, 1F, 1F, 1F);
    }

    private static void stepParticles(float dt, int width, int height, float band, int mask) {
        Iterator<BorderParticle> it = PARTICLES.iterator();
        while (it.hasNext()) {
            BorderParticle p = it.next();
            p.age += dt;
            if (p.age < 0F) continue;
            if (p.age >= p.lifetime || (mask & (1 << p.knight)) == 0) {
                it.remove();
                continue;
            }
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.angle += p.angularSpeed * dt;

            // Gentle perpendicular bobbing along the particle's assigned border strip (smooth, zero jitter)
            float wave = Mth.sin(p.age * p.waveFreq + p.phase) * p.waveSpeed * dt;
            if (p.edge == 0 || p.edge == 2) {
                p.y += wave;
            } else {
                p.x += wave;
            }

            // Softly remove once completely outside the viewport margin
            if (p.x < -24F || p.x > width + 24F || p.y < -24F || p.y > height + 24F) {
                it.remove();
            }
        }
    }

    private static void refillParticles(float dt, int width, int height, float band, int mask, int targetCount) {
        // Seed initial particles immediately on first active frame so border appears smoothly without delay
        if (PARTICLES.isEmpty()) {
            int seedCount = Math.min(targetCount, 28);
            for (int i = 0; i < seedCount; i++) {
                int knight = pickActiveKnight(mask);
                BorderParticle p = createParticle(knight, width, height, band);
                p.age = RNG.nextFloat() * p.lifetime * 0.65F;
                PARTICLES.add(p);
            }
            return;
        }
        int deficit = targetCount - PARTICLES.size();
        if (deficit <= 0) return;

        float rate = Math.max(12F, deficit * 2.4F);
        spawnCarry += rate * dt;
        int toSpawn = Math.min(deficit, Math.min(6, (int) spawnCarry));
        spawnCarry -= toSpawn;
        for (int i = 0; i < toSpawn; i++) {
            int knight = pickBalancedKnight(mask);
            PARTICLES.add(createParticle(knight, width, height, band));
        }
    }

    private static void drawPass(GuiGraphics graphics, int width, int height, float band, float globalAlpha, boolean additive) {
        var pose = graphics.pose();
        for (BorderParticle p : PARTICLES) {
            if (p.additive != additive || p.age < 0F) continue;
            float life = Mth.clamp(p.age / p.lifetime, 0F, 1F);
            float fadeIn = smoothstep(0F, 0.22F, life);
            float fadeOut = 1F - smoothstep(0.70F, 1F, life);

            // Strictly keep particles inside the outer border band with silky feathering toward the inner margin
            float distEdge = Math.min(Math.min(p.x, width - p.x), Math.min(p.y, height - p.y));
            float innerFade = 1F - smoothstep(band * 0.66F, band * 1.15F, distEdge);
            float alpha = p.baseAlpha * fadeIn * fadeOut * innerFade * globalAlpha;
            if (alpha <= 0.015F) continue;

            ResourceLocation texture = p.frameTexture(life);
            float scaleMul = p.scaleStart + (p.scaleEnd - p.scaleStart) * life;
            float drawSize = p.size * scaleMul;
            if (drawSize < 2F) continue;

            pose.pushPose();
            pose.translate(p.x, p.y, 0F);
            if (p.angle != 0F) {
                pose.mulPose(Axis.ZP.rotation(p.angle));
            }
            float unitScale = drawSize / 16F;
            pose.scale(unitScale, unitScale, 1F);
            graphics.setColor(p.r, p.g, p.b, alpha);
            graphics.blit(texture, -8, -8, 0F, 0F, 16, 16, 16, 16);
            pose.popPose();
        }
    }

    private static BorderParticle createParticle(int knight, int width, int height, float band) {
        int edge = pickEdge(knight, width, height);
        // Bias slightly closer to the outer screen edge for a clean frame silhouette
        float depth = 2F + (float) Math.pow(RNG.nextFloat(), 1.35) * Math.max(8F, band - 6F);
        float x;
        float y;
        switch (edge) {
            case 0 -> { // TOP
                x = RNG.nextFloat() * width;
                y = depth;
            }
            case 1 -> { // RIGHT
                x = width - depth;
                y = RNG.nextFloat() * height;
            }
            case 2 -> { // BOTTOM
                x = RNG.nextFloat() * width;
                y = height - depth;
            }
            default -> { // LEFT
                x = depth;
                y = RNG.nextFloat() * height;
            }
        }

        BorderParticle p = new BorderParticle();
        p.knight = knight;
        p.edge = edge;
        p.x = x;
        p.y = y;
        p.phase = RNG.nextFloat() * Mth.TWO_PI;
        p.scaleStart = 0.85F;
        p.scaleEnd = 1.08F;

        switch (knight) {
            case 0 -> configureWhite(p, edge);
            case 1 -> configureRed(p, edge);
            case 2 -> configureBlack(p, edge);
            default -> configurePale(p, edge);
        }
        return p;
    }

    private static void configureWhite(BorderParticle p, int edge) {
        // Pestilence: floating toxic emerald swirls, miasma puffs & glowing acid spores
        float pick = RNG.nextFloat();
        if (pick < 0.42F) {
            p.frames = WHITE_EFFECT;
            p.setColor(0x52EE68);
            p.baseAlpha = 0.72F;
            p.size = range(9F, 14F);
            p.additive = false;
            p.angularSpeed = range(-0.45F, 0.45F);
        } else if (pick < 0.72F) {
            p.frames = WHITE_SPELL;
            p.setColor(0x88F878);
            p.baseAlpha = 0.66F;
            p.size = range(8F, 13F);
            p.additive = false;
            p.angularSpeed = range(-0.35F, 0.35F);
        } else {
            p.frames = WHITE_GLITTER;
            p.setColor(0xD4FFAC);
            p.baseAlpha = 0.84F;
            p.size = range(7F, 11F);
            p.additive = true;
            p.angularSpeed = range(-0.6F, 0.6F);
        }
        p.lifetime = range(2.8F, 4.6F);
        p.waveFreq = range(1.1F, 1.8F);
        p.waveSpeed = range(4.5F, 9.0F);
        setClockwiseVelocity(p, edge, range(14F, 26F), range(-2.5F, 2.5F));
    }

    private static void configureRed(BorderParticle p, int edge) {
        // Strife: blazing flames, molten lava drops & sparks sweeping upward along the sides/bottom
        float pick = RNG.nextFloat();
        if (pick < 0.34F) {
            p.frames = RED_FLAME;
            p.setColor(0xFFE6AD);
            p.baseAlpha = 0.90F;
            p.size = range(9F, 14F);
            p.additive = true;
            p.angularSpeed = 0F; // Keep classic Minecraft flame upright
        } else if (pick < 0.62F) {
            p.frames = RED_SPARK;
            p.setColor(0xFFB54A);
            p.baseAlpha = 0.86F;
            p.size = range(7F, 11F);
            p.additive = true;
            p.angularSpeed = range(-0.9F, 0.9F);
        } else if (pick < 0.84F) {
            p.frames = RED_LAVA;
            p.setColor(0xFF723A);
            p.baseAlpha = 0.88F;
            p.size = range(8F, 12F);
            p.additive = true;
            p.angularSpeed = range(-0.5F, 0.5F);
        } else {
            p.frames = RED_TRIAL;
            p.setColor(0xFF5C36);
            p.baseAlpha = 0.84F;
            p.size = range(9F, 13F);
            p.additive = true;
            p.angularSpeed = 0F;
        }
        p.lifetime = range(2.1F, 3.6F);
        p.scaleStart = 0.95F;
        p.scaleEnd = 0.62F;
        p.waveFreq = range(1.4F, 2.2F);
        p.waveSpeed = range(5.0F, 10.5F);
        switch (edge) {
            case 1, 3 -> { // Sides: brisk upward ember sweep
                p.vx = range(-2.0F, 2.0F);
                p.vy = -range(24F, 44F);
            }
            case 2 -> { // Bottom: lift upward while drifting sideways
                p.vx = (RNG.nextBoolean() ? 1F : -1F) * range(14F, 30F);
                p.vy = -range(5F, 11F);
            }
            default -> { // Top: wind-swept sparks gliding across top frame
                p.vx = range(20F, 38F);
                p.vy = range(-1.5F, 2.5F);
            }
        }
    }

    private static void configureBlack(BorderParticle p, int edge) {
        // Famine: deep void-violet dust, creeping dark smoke & arcane void glyphs counter-flowing along frame
        float pick = RNG.nextFloat();
        if (pick < 0.52F) {
            p.frames = BLACK_VOID;
            p.setColor(RNG.nextBoolean() ? 0xA855FF : 0x7A2CE0);
            p.baseAlpha = 0.82F;
            p.size = range(8F, 13F);
            p.additive = false;
            p.angularSpeed = range(-0.7F, 0.7F);
        } else if (pick < 0.80F) {
            p.frames = BLACK_SMOKE;
            p.setColor(0x4E1B82);
            p.baseAlpha = 0.56F;
            p.size = range(12F, 18F);
            p.additive = false;
            p.angularSpeed = range(-0.25F, 0.25F);
            p.scaleStart = 0.85F;
            p.scaleEnd = 1.25F;
        } else {
            p.frames = BLACK_GLYPH;
            p.staticFrameIndex = RNG.nextInt(BLACK_GLYPH.length);
            p.setColor(0xD288FF);
            p.baseAlpha = 0.78F;
            p.size = range(8F, 11F);
            p.additive = true;
            p.angularSpeed = 0F; // Keep runes readable & crisp
        }
        p.lifetime = range(3.0F, 5.0F);
        p.waveFreq = range(0.9F, 1.5F);
        p.waveSpeed = range(3.5F, 7.5F);
        // Counter-clockwise flow creates striking counter-motion when fused with White/Pale
        setClockwiseVelocity(p, edge, -range(13F, 25F), range(-2.0F, 2.0F));
    }

    private static void configurePale(BorderParticle p, int edge) {
        // Death: cyan soul fire, drifting phantom soul faces, sculk wisps & icy frost stars
        float pick = RNG.nextFloat();
        if (pick < 0.34F) {
            p.frames = PALE_SOUL_FLAME;
            p.setColor(0x98F8FF);
            p.baseAlpha = 0.88F;
            p.size = range(9F, 14F);
            p.additive = true;
            p.angularSpeed = 0F;
        } else if (pick < 0.60F) {
            p.frames = PALE_SOUL;
            p.setColor(0xCCFDFD);
            p.baseAlpha = 0.72F;
            p.size = range(10F, 15F);
            p.additive = false;
            p.angularSpeed = 0F; // Keep soul faces upright
        } else if (pick < 0.82F) {
            p.frames = PALE_SCULK;
            p.setColor(0x6BE9FA);
            p.baseAlpha = 0.78F;
            p.size = range(9F, 13F);
            p.additive = true;
            p.angularSpeed = 0F;
        } else {
            p.frames = PALE_GLOW;
            p.setColor(0xE8FEFF);
            p.baseAlpha = 0.82F;
            p.size = range(7F, 11F);
            p.additive = true;
            p.angularSpeed = range(-0.4F, 0.4F);
        }
        p.lifetime = range(3.0F, 4.8F);
        p.waveFreq = range(0.95F, 1.6F);
        p.waveSpeed = range(4.0F, 8.0F);
        setClockwiseVelocity(p, edge, range(13F, 24F), range(-2.0F, 2.0F));
    }

    private static void setClockwiseVelocity(BorderParticle p, int edge, float tangent, float normal) {
        switch (edge) {
            case 0 -> { p.vx = tangent; p.vy = normal; }      // TOP -> right
            case 1 -> { p.vx = -normal; p.vy = tangent; }     // RIGHT -> down
            case 2 -> { p.vx = -tangent; p.vy = -normal; }    // BOTTOM -> left
            default -> { p.vx = normal; p.vy = -tangent; }    // LEFT -> up
        }
    }

    private static int pickEdge(int knight, int width, int height) {
        // Red Knight biases slightly toward bottom & sides for rising embers; others follow screen perimeter ratio
        float topW = width * (knight == 1 ? 0.65F : 1.0F);
        float bottomW = width * (knight == 1 ? 1.25F : 1.0F);
        float sideH = height * (knight == 1 ? 1.15F : 1.0F);
        float total = topW + bottomW + sideH * 2F;
        float roll = RNG.nextFloat() * total;
        if (roll < topW) return 0;
        roll -= topW;
        if (roll < sideH) return 1;
        roll -= sideH;
        if (roll < bottomW) return 2;
        return 3;
    }

    private static int pickActiveKnight(int mask) {
        int count = Integer.bitCount(mask);
        int pick = RNG.nextInt(Math.max(1, count));
        for (int i = 0; i < 4; i++) {
            if ((mask & (1 << i)) != 0) {
                if (pick == 0) return i;
                pick--;
            }
        }
        return 0;
    }

    private static int pickBalancedKnight(int mask) {
        // Pick the currently active knight with the fewest particles on screen so multi-knight fusion stays balanced
        int[] counts = new int[4];
        for (BorderParticle p : PARTICLES) {
            if (p.knight >= 0 && p.knight < 4) counts[p.knight]++;
        }
        int bestKnight = -1;
        int bestScore = Integer.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            if ((mask & (1 << i)) == 0) continue;
            // Small random tie-breaker avoids rigid alternation
            int score = counts[i] * 4 + RNG.nextInt(4);
            if (score < bestScore) {
                bestScore = score;
                bestKnight = i;
            }
        }
        return bestKnight >= 0 ? bestKnight : pickActiveKnight(mask);
    }

    private static float borderBand(int width, int height) {
        return Mth.clamp(Math.min(width, height) * 0.105F, 24F, 44F);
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
        int edge;
        float x;
        float y;
        float vx;
        float vy;
        float age;
        float lifetime;
        float size;
        float scaleStart;
        float scaleEnd;
        float angle;
        float angularSpeed;
        float phase;
        float waveFreq;
        float waveSpeed;
        float r = 1F;
        float g = 1F;
        float b = 1F;
        float baseAlpha = 0.8F;
        boolean additive;
        int staticFrameIndex = -1;
        ResourceLocation[] frames;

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
