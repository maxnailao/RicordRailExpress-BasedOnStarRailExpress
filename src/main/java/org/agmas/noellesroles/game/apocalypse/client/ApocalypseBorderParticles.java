package org.agmas.noellesroles.game.apocalypse.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.exmo.sre.loading.CinemaLayer;
import net.exmo.sre.loading.CinemaUiBridge;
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

final class ApocalypseBorderParticles {
    private static final int[] TARGET_COUNTS = { 0, 58, 84, 108, 122 };
    private static final int FOUR_SEAL_GLINT_TARGET = 14;
    private static final int SURGE_PARTICLES_PER_EDGE = 7;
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

    private static final java.util.Map<ResourceLocation, CinemaLayer> NORMAL = new java.util.HashMap<>();
    private static final java.util.Map<ResourceLocation, CinemaLayer> ADDITIVE = new java.util.HashMap<>();
    private static final List<BorderParticle> PARTICLES = new ArrayList<>(160);
    private static final Random RNG = new Random();
    private static final Edge[] EDGES = Edge.values();

    private static long lastFrameNanos = -1L;
    private static float spawnCarry = 0F;
    private static float surgeStrength = 0F;
    private static int surgeKnight = -1;
    private static int pendingSurges;
    private static boolean nextGoldOutward;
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
        pendingSurges = 0;
        nextGoldOutward = false;
        rimPhase = 0F;
        lastWidth = 0;
        lastHeight = 0;
    }

    static final int SOUL = 5, JUDGE = 6, TRUMPET_1 = 7, TRUMPET_2 = 8, TRUMPET_3 = 9,
            TRUMPET_4 = 10, SEVENTH_DAWN = 11, SEVENTH_ASHES = 12;
    private static final int[] PRIMARY = {0xF4C860,0xC81E32,0xFF7024,0x761326,0x82BA55,0x6336A1,0xFFF6EF,0x941624};
    private static final int[] SECONDARY = {0xFFE4BC,0x2E7BFF,0xFFC376,0xD74758,0xE0F296,0xBB90EF,0xFFF6EF,0xFF7229};

    static void onKnightAwakened(int ordinal) {
        if (ordinal >= 0 && ordinal <= 5) triggerPresetSurge(ordinal < 4 ? ordinal : ordinal+1);
    }

    static void triggerPresetSurge(int preset) {
        surgeStrength = 1;
        surgeKnight = preset;
        pendingSurges |= 1 << preset;
    }

    static void render(GuiGraphics graphics, Minecraft client, int revealedMask, float ambientOpacity,
                       int statusHudBottom, int skillHudTop) {
        if (SeventhSealVoteHud.battle()) return;
        if (SeventhSealVoteHud.buffer() > 0) return;
        int previewKnight = DualityHud.previewKnight();
        int mask = (previewKnight >= 0 && previewKnight < 4 ? (1 << previewKnight) : revealedMask) & 15;
        if (DualityHud.active()) {
            mask = (DualityHud.mask() & 48) << 1;
            if (DualityHud.number() > 0) mask |= 1 << (TRUMPET_1 + DualityHud.number()-1);
            ambientOpacity = .72f;
        }
        renderMask(graphics,client,mask,ambientOpacity,statusHudBottom,skillHudTop);
    }

    private static void renderMask(GuiGraphics graphics, Minecraft client, int mask, float ambientOpacity,
                                   int statusHudBottom, int skillHudTop) {
        if (mask == 0 || ambientOpacity <= 0.01F) return;
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        if (width < 48 || height < 48) return;

        if (lastWidth > 0 && (width != lastWidth || height != lastHeight)) {
            float scaleX = width / (float) lastWidth;
            float scaleY = height / (float) lastHeight;
            for (BorderParticle particle : PARTICLES) particle.resize(scaleX, scaleY);
        }
        lastWidth = width;
        lastHeight = height;

        long now = Util.getNanos();
        float dt = lastFrameNanos < 0L ? 0.016F : Mth.clamp((now - lastFrameNanos) / 1_000_000_000F, 0F, 0.05F);
        lastFrameNanos = now;

        float band = borderBand(width, height);
        int sealCount = Mth.clamp(Integer.bitCount(mask), 1, 4);
        int targetCount = TARGET_COUNTS[sealCount] + (sealCount == 4 ? FOUR_SEAL_GLINT_TARGET : 0);
        int fps = client.getFps();
        if (fps > 0 && fps < 45) targetCount = Math.round(targetCount * Math.max(.45F, fps / 45F));
        boolean fast = CinemaUiBridge.fast();
        if (fast) {
            PARTICLES.clear();
            pendingSurges = 0;
        }
        if (!client.isPaused()) {
            rimPhase += dt * 0.14F;
            surgeStrength *= (float) Math.exp(-dt * 2.9F);
            if (surgeStrength < 0.01F) surgeStrength = 0F;
            if (!fast) {
                stepParticles(dt, width, height, band, mask, sealCount);
                refillParticles(dt, width, height, band, mask, sealCount, targetCount);
                emitSurges(width, height, band);
            }
        }

        float globalAlpha = Mth.clamp(ambientOpacity / 0.72F, 0F, 1F);
        if (globalAlpha <= 0.01F) return;

        // Flush pending GUI batches so our noise-free silk rim glow sits cleanly underneath all particles
        graphics.flush();
        try {
            drawSilkRimGlow(graphics,width,height,band,mask,sealCount,globalAlpha);
            if (PARTICLES.isEmpty()) return;
            drawPass(graphics,width,height,band,globalAlpha,false,statusHudBottom,skillHudTop);
            drawPass(graphics,width,height,band,globalAlpha,true,statusHudBottom,skillHudTop);
        } finally {
            graphics.flush();
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableCull();
            graphics.setColor(1,1,1,1);
            RenderSystem.disableBlend();
        }
    }

    static void embers(GuiGraphics g) {
        renderSeventhSeal(g,Minecraft.getInstance(),false,.56f);
    }

    static void renderSeventhSeal(GuiGraphics g, Minecraft client, boolean dawn, float intensity) {
        renderMask(g,client,1 << (dawn ? SEVENTH_DAWN : SEVENTH_ASHES),intensity*.72f,
                io.wifi.starrailexpress.client.StatusBarHUD.getInstance().getOccupiedBottomEdge()+24,
                Math.max(8,g.guiHeight()-102));
    }

    static void renderTransition(GuiGraphics g, Minecraft client, int mask, float intensity) {
        if (mask == 0 || intensity <= 0.01F) return;
        renderMask(g, client, mask, intensity * 0.72F, 0, g.guiHeight());
    }

    private static int silkColor(int preset, float phase) {
        int index = preset-SOUL;
        int light = preset == SEVENTH_DAWN ? Mth.hsvToRgb((phase*.12f)%1,.35f,1) : SECONDARY[index];
        return blendRgb(PRIMARY[index],light,.5f+.5f*Mth.cos(phase));
    }


    private static void drawSilkRimGlow(GuiGraphics graphics, int width, int height, float band,
                                        int mask, int sealCount, float globalAlpha) {
        int[] cornerColors = resolveCornerColors(mask, sealCount);
        float surgeBoost = surgeStrength;
        int surgeRgb = surgeKnight >= 0 && surgeKnight < 4 ? KNIGHT_RIM_COLORS[surgeKnight] : surgeKnight >= SOUL ? silkColor(surgeKnight,rimPhase) : cornerColors[0];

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
        if (mask >= 1 << SOUL) {
            int[] corners = new int[4];
            for (int i=0; i<4; i++) {
                int key = pickSeedKnight(mask,sealCount,i);
                float phase = rimPhase*3 + i*Mth.PI;
                int rgb = silkColor(key,phase);
                int dominant = 31-Integer.numberOfLeadingZeros(mask);
                corners[i] = dominant >= TRUMPET_1 ? blendRgb(rgb,silkColor(dominant,phase),.55f) : rgb;
            }
            return corners;
        }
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
                cx + dx * 0.5F, cy + dy * 0.5F, rgb, 0F,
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
        Iterator<BorderParticle> it = PARTICLES.iterator();
        while (it.hasNext()) {
            BorderParticle p = it.next();
            p.age += dt;
            boolean stillValid = p.knight == 4 ? sealCount == 4 : (mask & (1 << p.knight)) != 0;
            if (p.age >= p.lifetime || !stillValid) {
                it.remove();
                continue;
            }

            float travel = p.travel(p.age);
            float sway = p.sway(p.age);
            float depth = p.edge.depth(p.xAt(travel, sway), p.yAt(p.age, travel, sway), width, height);
            if (p.outward ? depth < -p.size * 0.75F - 5F : depth >= band * p.innerLimit) it.remove();
        }
    }

    private static void refillParticles(float dt, int width, int height, float band, int mask, int sealCount, int targetCount) {
        if (PARTICLES.isEmpty()) {
            int seedCount = Math.min(targetCount, 42);
            for (int i = 0; i < seedCount; i++) {
                BorderParticle p = spawnParticle(pickSeedKnight(mask, sealCount, i), width, height, band);
                p.age = range(0.08F, 0.45F);
                PARTICLES.add(p);
            }
            return;
        }
        int deficit = targetCount - PARTICLES.size();
        if (deficit <= 0) return;

        float rate = Math.max(16F, deficit * 4F);
        spawnCarry += rate * dt;
        int toSpawn = Math.min(deficit, (int) spawnCarry);
        spawnCarry -= toSpawn;
        for (int i = 0; i < toSpawn; i++) {
            PARTICLES.add(spawnParticle(pickBalancedKnight(mask, sealCount), width, height, band));
        }
    }

    private static void emitSurges(int width, int height, float band) {
        for (int knight = 0; knight <= SEVENTH_ASHES; knight++) {
            if ((pendingSurges & (1 << knight)) == 0) continue;
            for (Edge edge : EDGES) {
                for (int i = 0; i < SURGE_PARTICLES_PER_EDGE; i++) {
                    int layer = i == 0 ? 0 : i < 4 ? 1 : 2;
                    float across = (i + range(0.15F, 0.85F)) / SURGE_PARTICLES_PER_EDGE;
                    PARTICLES.add(createParticle(knight, layer, edge, across, width, height, band, 1.6F));
                }
            }
        }
        pendingSurges = 0;
    }

    private static void drawPass(GuiGraphics graphics, int width, int height, float band, float globalAlpha,
                                 boolean additive, int statusHudBottom, int skillHudTop) {
        for (int layer = 0; layer < 3; layer++) {
            for (BorderParticle p : PARTICLES) {
                if (p.layer != layer || p.additive != additive) continue;
                float life = Mth.clamp(p.age / p.lifetime, 0F, 1F);
                float size = Math.min(band * 1.1F, p.size * Mth.lerp(life, p.scaleStart, p.scaleEnd));
                float alpha = p.baseAlpha * globalAlpha * (1F - smoothstep(0.72F, 1F, life));
                ResourceLocation texture = p.frameTexture(life);

                // Evaluate the trajectory at fixed time offsets so all three samples agree at any frame rate.
                if (p.hasTrail) {
                    for (int t = TRAIL_SAMPLES - 1; t >= 0; t--) {
                        float age = p.age - (t + 1) * TRAIL_INTERVAL;
                        if (age <= 0F) continue;
                        float trailAlpha = alpha * 0.44F * (1F - (t + 1F) / (TRAIL_SAMPLES + 1F));
                        drawSample(graphics, p, texture, age, size * (0.72F - 0.16F * t), trailAlpha,
                                width, height, band, statusHudBottom, skillHudTop);
                    }
                }
                drawSample(graphics, p, texture, p.age, size, alpha, width, height, band, statusHudBottom, skillHudTop);
            }
        }
    }

    private static void drawSample(GuiGraphics graphics, BorderParticle p, ResourceLocation texture, float age,
                                   float size, float alpha, int width, int height, float band,
                                   int statusHudBottom, int skillHudTop) {
        float travel = p.travel(age);
        float sway = p.sway(age);
        float x = p.xAt(travel, sway);
        float y = p.yAt(age, travel, sway);
        float radius = size * 0.71F;
        float depth = p.edge.depth(x, y, width, height);
        float nearestEdge = Math.min(Math.min(x, width - x), Math.min(y, height - y));
        float inside = p.outward ? nearestEdge : Math.max(nearestEdge, depth);
        alpha *= smoothstep(0F, p.outward ? 0.10F : 0.24F, age);
        alpha *= 1F - smoothstep(0.55F, p.innerLimit, (inside + radius * 0.8F) / band);
        if (p.knight != SEVENTH_DAWN && inside + radius > band * 1.12F) {
            alpha *= 1F - smoothstep(band * 1.12F, band * 1.18F, inside + radius);
        }
        if (p.outward) alpha *= smoothstep(-radius - 5F, radius * 0.45F, depth);
        if (alpha <= 0.015F) return;

        float center = width * 0.5F;
        alpha *= fadeAroundHud(x, y, radius, center - 110F, 20F, center + 110F, statusHudBottom);
        if (skillHudTop < height - 20) {
            alpha *= fadeAroundHud(x, y, radius, width - 256F, skillHudTop, width - 6F, height - 20F);
        }
        if (alpha <= 0.015F) return;
        var layer = p.additive ? ADDITIVE.computeIfAbsent(texture, id -> new CinemaLayer(id, true))
                : NORMAL.computeIfAbsent(texture, CinemaLayer::new);
        float angle = p.angle + p.angularSpeed * age;
        float dx = Mth.cos(angle) * size * .5F, dy = Mth.sin(angle) * size * .5F;
        int color = (Math.round(Mth.clamp(alpha, 0, 1) * 255) << 24) | p.rgb;
        var m = graphics.pose().last().pose();
        var buf = graphics.bufferSource().getBuffer(layer);
        buf.addVertex(m, x - dx + dy, y - dy - dx, 0).setUv(0, 0).setColor(color);
        buf.addVertex(m, x - dx - dy, y - dy + dx, 0).setUv(0, 1).setColor(color);
        buf.addVertex(m, x + dx - dy, y + dy + dx, 0).setUv(1, 1).setColor(color);
        buf.addVertex(m, x + dx + dy, y + dy - dx, 0).setUv(1, 0).setColor(color);
    }

    private static float fadeAroundHud(float x, float y, float radius,
                                       float left, float top, float right, float bottom) {
        float distance = Math.max(Math.max(left - x, x - right), Math.max(top - y, y - bottom));
        return smoothstep(radius, radius + 5F, distance);
    }


    private static BorderParticle spawnParticle(int knight, int width, int height, float band) {
        Edge edge = pickEdge(knight, width, height);
        float across = RNG.nextFloat();
        if (knight == 4 && RNG.nextFloat() < .35f || knight == JUDGE || knight == TRUMPET_4) {
            across = across < 0.5F ? across * 0.36F : 1F - (1F - across) * 0.36F;
        }
        return createParticle(knight, pickLayer(knight), edge, across, width, height, band, 1F);
    }

    private static Edge pickEdge(int knight, int width, int height) {
        if (knight == JUDGE || knight == TRUMPET_3) return Edge.TOP;
        if (knight == TRUMPET_4) return RNG.nextBoolean() ? Edge.TOP : Edge.BOTTOM;
        if (knight >= SOUL && RNG.nextFloat() < .82f) return Edge.BOTTOM;
        float top = width * (knight == 1 ? 0.72F : 1F);
        float bottom = width * (knight == 1 ? 1.18F : knight == 3 ? 0.82F : 1F);
        float side = height * (knight == 1 ? 1.1F : 1F);
        float roll = RNG.nextFloat() * (top + bottom + 2F * side);
        if (roll < top) return Edge.TOP;
        if (roll < top + side) return Edge.RIGHT;
        if (roll < top + side + bottom) return Edge.BOTTOM;
        return Edge.LEFT;
    }

    private static BorderParticle createParticle(int knight, int layer, Edge edge, float across,
                                                 int width, int height, float band, float surgeSpeed) {
        BorderParticle p = new BorderParticle();
        p.knight = knight;
        p.layer = layer;
        p.edge = edge;
        p.phase = range(0F, Mth.TWO_PI);
        p.angle = range(-0.18F, 0.18F);
        p.outward = knight == 1 || knight == 4 && nextGoldOutward;
        if (knight == 4) nextGoldOutward = !nextGoldOutward;
        p.innerLimit = layer == 0 ? range(0.83F, 0.97F) : range(0.96F, 1.12F);

        switch (knight) {
            case 0 -> configureWhite(p, layer);
            case 1 -> configureRed(p, layer);
            case 2 -> configureBlack(p, layer);
            case 3 -> configurePale(p, layer);
            case 4 -> configureApocalypseGold(p, layer);
            default -> configurePreset(p, layer);
        }

        float depth = p.outward ? band * range(0.48F, 0.92F) : range(-2F, 8F);
        edge.place(p, across, depth, width, height);
        float spread = (knight == 1 ? range(28F, 38F) : range(24F, 36F)) * Mth.DEG_TO_RAD;
        float direction = p.outward ? -1F : 1F;
        float scatter = range(-spread, spread);
        float normalSpeed = direction * p.speed * surgeSpeed * band / 32F;
        p.velocityX = normalSpeed * (edge.inX * Mth.cos(scatter) - edge.inY * Mth.sin(scatter));
        p.velocityY = normalSpeed * (edge.inY * Mth.cos(scatter) + edge.inX * Mth.sin(scatter));
        if (knight >= SOUL && surgeSpeed == 1) {
            if (knight == JUDGE || knight == TRUMPET_4)
                p.velocityX = (across < .5f ? 1 : -1)*normalSpeed*.86f;
            if (knight == TRUMPET_2) {
                p.swayY = range(3,6);
                p.velocityX = range(-18,18);
            }
            if (knight == SEVENTH_DAWN && edge == Edge.BOTTOM) {
                p.innerLimit = height/band;
                p.velocityY = -height*.44f;
            }
        }
        p.drag = switch (knight) {
            case 0 -> range(0.7F, 1.05F);
            case 1 -> range(0.4F, 0.65F);
            case 2 -> range(0.6F, 0.85F);
            default -> range(0.52F, 0.78F);
        };
        float sway = switch (knight) {
            case 0 -> range(1.3F, 3.5F);
            case 2 -> range(1.8F, 4.8F);
            case 3 -> range(0.6F, 1.8F);
            default -> range(0.4F, 1.4F);
        };
        p.swayX = -edge.inY * sway;
        p.swayY += edge.inX * sway;
        p.driftY = switch (knight) {
            case 0 -> -range(0.6F, 1.8F);
            case 1 -> -range(4F, 8F) * band / 32F;
            case 3 -> range(1F, 2.4F);
            default -> 0F;
        };
        return p;
    }

    private static void configurePreset(BorderParticle p, int layer) {
        boolean mist = layer == 0;
        boolean fine = layer == 2;
        int preset = p.knight;
        p.frames = switch (preset) {
            case JUDGE -> mist ? RED_HAZE : fine ? GOLD_GLINT : RNG.nextBoolean() ? RED_SPARK : RED_TRIAL;
            case TRUMPET_1, SEVENTH_ASHES -> mist && preset == SEVENTH_ASHES ? RED_HAZE
                    : fine ? RED_SPARK : RNG.nextBoolean() ? RED_FLAME : RED_LAVA;
            case TRUMPET_2 -> mist ? WHITE_MIST : fine ? WHITE_SPELL : WHITE_EFFECT;
            case TRUMPET_3 -> fine ? WHITE_GLITTER : WHITE_SPELL;
            case TRUMPET_4 -> mist ? BLACK_SMOKE : fine ? BLACK_GLYPH : PALE_SOUL;
            default -> mist && preset == SOUL ? WHITE_MIST : fine ? GOLD_GLINT : RNG.nextBoolean() ? PALE_GLOW : GOLD_SPARK;
        };
        if (p.frames == BLACK_GLYPH) p.staticFrameIndex = RNG.nextInt(BLACK_GLYPH.length);
        p.setColor(silkColor(preset,p.phase+rimPhase));
        p.size = mist ? range(12,21) : fine ? range(4,7) : range(7,12);
        p.speed = switch (preset) {
            case JUDGE, SEVENTH_ASHES -> range(38,67);
            case TRUMPET_2, TRUMPET_3, SOUL -> range(9,19);
            default -> range(18,35);
        };
        p.baseAlpha = mist ? .26f : preset == SEVENTH_DAWN ? .56f : .86f;
        p.additive = p.hasTrail = !mist;
        p.lifetime = range(2,4);
        p.waveFreq = range(1.3f,3);
        p.angularSpeed = range(-1,1);
        p.scaleEnd = fine ? .45f : 1.35f;
    }

    private static void configureWhite(BorderParticle p, int layer) {
        if (layer == 0) {
            p.frames = WHITE_MIST;
            p.setColor(0x2EA84C);
            p.baseAlpha = 0.32F;
            p.size = range(16F, 22F);
            p.additive = false;
            p.angularSpeed = range(-0.18F, 0.18F);
            p.speed = range(11F, 18F);
            p.lifetime = range(4.0F, 6.0F);
        } else if (layer == 2) {
            p.frames = WHITE_GLITTER;
            p.setColor(0xD8FFB4);
            p.baseAlpha = 0.86F;
            p.size = range(4.5F, 7.5F);
            p.additive = true;
            p.hasTrail = true;
            p.angularSpeed = range(-0.55F, 0.55F);
            p.speed = range(26F, 42F);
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
            p.speed = range(18F, 32F);
            p.lifetime = range(3.0F, 4.8F);
        }
        p.waveFreq = range(0.95F, 1.55F);
    }

    private static void configureRed(BorderParticle p, int layer) {
        if (layer == 0) {
            p.frames = RED_HAZE;
            p.setColor(0xB82418);
            p.baseAlpha = 0.30F;
            p.size = range(15F, 21F);
            p.additive = false;
            p.angularSpeed = range(-0.2F, 0.2F);
            p.speed = range(14F, 22F);
            p.lifetime = range(3.4F, 5.2F);
        } else if (layer == 2) {
            p.frames = RED_SPARK;
            p.setColor(0xFFCB66);
            p.baseAlpha = 0.90F;
            p.size = range(4.5F, 7.5F);
            p.additive = true;
            p.hasTrail = true;
            p.angularSpeed = range(-0.8F, 0.8F);
            p.speed = range(34F, 56F);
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
                p.hasTrail = true;
            }
            p.scaleStart = 0.96F;
            p.scaleEnd = 0.64F;
            p.speed = range(24F, 44F);
            p.lifetime = range(2.3F, 3.8F);
        }
        p.waveFreq = range(1.25F, 1.95F);
    }

    private static void configureBlack(BorderParticle p, int layer) {
        if (layer == 0) {
            p.frames = BLACK_SMOKE;
            p.setColor(0x47177A);
            p.baseAlpha = 0.40F;
            p.size = range(16F, 24F);
            p.additive = false;
            p.scaleStart = 0.88F;
            p.scaleEnd = 1.24F;
            p.angularSpeed = range(-0.2F, 0.2F);
            p.speed = range(10F, 18F);
            p.lifetime = range(4.2F, 6.2F);
        } else if (layer == 2) {
            p.frames = BLACK_VOID;
            p.setColor(0xC278FF);
            p.baseAlpha = 0.86F;
            p.size = range(4.5F, 7.5F);
            p.additive = true;
            p.hasTrail = true;
            p.angularSpeed = range(-0.7F, 0.7F);
            p.speed = range(26F, 42F);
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
            p.speed = range(16F, 30F);
            p.lifetime = range(3.2F, 5.2F);
        }
        p.waveFreq = range(0.85F, 1.4F);
    }

    private static void configurePale(BorderParticle p, int layer) {
        if (layer == 0) {
            p.frames = PALE_SOUL;
            p.setColor(0xA6F7FF);
            p.baseAlpha = 0.36F;
            p.size = range(15F, 21F);
            p.additive = false;
            p.angularSpeed = 0F;
            p.speed = range(10F, 17F);
            p.lifetime = range(4.2F, 6.2F);
        } else if (layer == 2) {
            p.frames = PALE_GLOW;
            p.setColor(0xECFEFF);
            p.baseAlpha = 0.86F;
            p.size = range(4.5F, 7.5F);
            p.additive = true;
            p.hasTrail = true;
            p.angularSpeed = range(-0.35F, 0.35F);
            p.speed = range(24F, 40F);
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
            p.speed = range(16F, 28F);
            p.lifetime = range(3.2F, 5.0F);
        }
        p.waveFreq = range(0.85F, 1.45F);
    }

    private static void configureApocalypseGold(BorderParticle p, int layer) {
        boolean glint = RNG.nextFloat() < 0.58F;
        p.frames = glint ? GOLD_GLINT : GOLD_SPARK;
        p.setColor(RNG.nextFloat() < 0.55F ? 0xFFE694 : 0xFFF7D6);
        p.baseAlpha = 0.88F;
        p.size = layer == 2 ? range(5F, 8F) : range(7.5F, 11.5F);
        p.additive = true;
        p.hasTrail = true;
        p.angularSpeed = range(-0.6F, 0.6F);
        p.speed = range(24F, 42F);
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
        for (int i = 0; i <= SEVENTH_ASHES; i++) {
            if ((mask & (1 << i)) != 0) {
                if (pick == 0) return i;
                pick--;
            }
        }
        return 0;
    }

    private static int pickBalancedKnight(int mask, int sealCount) {
        int[] counts = new int[SEVENTH_ASHES+1];
        for (BorderParticle p : PARTICLES) {
            if (p.knight >= 0 && p.knight < counts.length) counts[p.knight]++;
        }
        if (sealCount == 4 && counts[4] < FOUR_SEAL_GLINT_TARGET && RNG.nextFloat() < 0.25F) {
            return 4;
        }
        int bestKnight = -1;
        int bestScore = Integer.MAX_VALUE;
        for (int i = 0; i < counts.length; i++) {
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
        return Math.min(width, height) * 0.11F;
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

    private enum Edge {
        TOP(0F, 1F),
        RIGHT(-1F, 0F),
        BOTTOM(0F, -1F),
        LEFT(1F, 0F);

        final float inX;
        final float inY;

        Edge(float inX, float inY) {
            this.inX = inX;
            this.inY = inY;
        }

        void place(BorderParticle p, float across, float depth, int width, int height) {
            p.startX = switch (this) {
                case TOP, BOTTOM -> across * width;
                case RIGHT -> width - depth;
                case LEFT -> depth;
            };
            p.startY = switch (this) {
                case LEFT, RIGHT -> across * height;
                case TOP -> depth;
                case BOTTOM -> height - depth;
            };
        }

        float depth(float x, float y, int width, int height) {
            return switch (this) {
                case TOP -> y;
                case RIGHT -> width - x;
                case BOTTOM -> height - y;
                case LEFT -> x;
            };
        }
    }

    private static final class BorderParticle {
        int knight;
        int layer;
        Edge edge;
        boolean outward;
        float innerLimit;
        float startX;
        float startY;
        float velocityX;
        float velocityY;
        float swayX;
        float swayY;
        float driftY;
        float drag;
        float speed;
        float age;
        float lifetime;
        float size;
        float scaleStart = 0.86F;
        float scaleEnd = 1.06F;
        float angle;
        float angularSpeed;
        float phase;
        float waveFreq;
        int rgb = 0xFFFFFF;
        float baseAlpha = 0.8F;
        boolean additive;
        boolean hasTrail;
        int staticFrameIndex = -1;
        ResourceLocation[] frames;

        float travel(float time) {
            // Integrate exponential drag over the particle's age to avoid frame-dependent motion.
            return (1F - (float) Math.exp(-drag * time)) / drag;
        }

        float sway(float time) {
            return Mth.sin(phase + time * waveFreq) - Mth.sin(phase);
        }

        float xAt(float travel, float sway) {
            return startX + velocityX * travel + swayX * sway;
        }

        float yAt(float time, float travel, float sway) {
            return startY + velocityY * travel + swayY * sway + driftY * time;
        }

        void resize(float scaleX, float scaleY) {
            // Scaling the entire trajectory also scales every historical trail sample.
            startX *= scaleX;
            startY *= scaleY;
            velocityX *= scaleX;
            velocityY *= scaleY;
            swayX *= scaleX;
            swayY *= scaleY;
            driftY *= scaleY;
        }

        void setColor(int rgb) {
            this.rgb = rgb & 0xFFFFFF;
        }

        ResourceLocation frameTexture(float life) {
            if (frames.length == 1) return frames[0];
            if (staticFrameIndex >= 0) return frames[staticFrameIndex];
            int idx = Mth.clamp((int) (life * frames.length), 0, frames.length - 1);
            return frames[idx];
        }
    }
}
