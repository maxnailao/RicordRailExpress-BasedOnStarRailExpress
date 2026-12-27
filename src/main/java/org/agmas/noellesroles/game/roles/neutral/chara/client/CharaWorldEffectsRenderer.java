package org.agmas.noellesroles.game.roles.neutral.chara.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.Util;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.particles.ParticleTypes;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets.WorldFx;
import static org.agmas.noellesroles.game.roles.neutral.chara.client.CharaSprite.*;

final class CharaWorldEffectsRenderer {
    private record Effect(WorldFx packet, long start) {}
    private static final List<Effect> effects = new ArrayList<>();

    static void register() { WorldRenderEvents.AFTER_TRANSLUCENT.register(CharaWorldEffectsRenderer::render); }
    static void clear() { effects.clear(); }

    static void add(WorldFx packet) {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (level == null) return;
        var pos = packet.pos();
        switch (packet.effect()) {
            case BOND -> {
                for (int step = 0; step < 24; step++) {
                    double angle = step * Math.PI / 12 + level.getGameTime() * .1;
                    level.addParticle(ParticleTypes.WAX_ON, pos.x + .64 * Math.cos(angle), pos.y + .1,
                            pos.z + .64 * Math.sin(angle), 0, .018, 0);
                }
                return;
            }
            case BLOCK -> {
                for (int step = 0; step < 18; step++) level.addParticle(ParticleTypes.ELECTRIC_SPARK,
                        pos.x, pos.y, pos.z, level.random.nextGaussian() * .2, level.random.nextDouble() * .3,
                        level.random.nextGaussian() * .2);
            }
            default -> {}
        }
        effects.add(new Effect(packet, Util.getMillis()));
    }

    private static void render(WorldRenderContext context) {
        var poses = context.matrixStack();
        if (effects.isEmpty() || poses == null) return;
        long now = Util.getMillis();
        effects.removeIf(effect -> now - effect.start >= 1550);
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        try {
            for (var effect : effects) {
                var relative = effect.packet.pos().subtract(context.camera().getPosition());
                poses.pushPose();
                poses.translate(relative.x, relative.y, relative.z);
                poses.mulPose(context.camera().rotation());
                draw(poses, effect.packet, now - effect.start);
                poses.popPose();
            }
        } finally {
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }
    }

    private static void draw(PoseStack poses, WorldFx packet, long age) {
        float time = age / 1100F;
        int alpha = Math.clamp((int) ((1 - time) * 920), 0, 255) << 24;
        switch (packet.effect()) {
            case KNIFE_HIT, KNIFE_CRIT -> {
                if (age < 360) {
                    poses.pushPose();
                    poses.mulPose(Axis.ZP.rotationDegrees(-48));
                    int frame = (int) age / 60;
                    sprite(poses, SLICE, frame, -.035F, 0, 2.54F, 0xB4BF001B);
                    sprite(poses, SLICE, frame, .035F, 0, 2.46F, 0xEFFF0024);
                    sprite(poses, SLICE, frame, 0, 0, 2.28F, -1);
                    poses.popPose();
                }
                if (time >= 1) return;
                boolean crit = packet.effect() == org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets.FxType.KNIFE_CRIT;
                float height = crit ? .49F : .29F;
                float jump = 1.02F + 1.7F * time - 1.55F * time * time;
                int count = crit ? 4 : 3;
                for (int digit = 0; digit < count; digit++) {
                    float left = (digit - (count - 1) * .5F) * height * .89F;
                    float pixel = height / DMG_NUM.height;
                    if (crit) sprite(poses, DMG_NUM, 9, left + pixel, jump - pixel, height, alpha | 0x030104);
                    sprite(poses, DMG_NUM, 9, left, jump, height, alpha | (crit ? 0xFF0027 : 0xFF4747));
                }
            }
            case BLOCK -> sprite(poses, BLOCK, 0, 0, .25F + time * .38F, .28F, alpha | 0xFFFFFF);
            case MISS -> {
                if (age < 170) sprite(poses, DMG_MISS, 0, -.09F, time * .4F + .045F, .36F,
                        (int) (190 * (1 - age / 170F)) << 24 | 0x87FFFF);
                sprite(poses, DMG_MISS, 0, 0, time * .4F, .34F, alpha | 0xFFFFFF);
            }
            case PULSE -> sprite(poses, CHARA_IDLE, 0, 0, 0, 1.9F, alpha | 0xBC1228);
            case REFUSE_3D -> {
                if (age < 220) sprite(poses, age < 100 ? HEART : HEART_BREAK, 0, 0, 0, .58F, -1);
                else if (age < 1000) {
                    float phase = (age - 220) / 780F;
                    for (int piece = 0; piece < 4; piece++) {
                        double angle = piece * Math.PI / 2 + phase * phase * Math.PI * 4;
                        float radius = (float) Math.sin(Math.PI * Math.sqrt(phase)) * .85F;
                        sprite(poses, HEART_SHARDS, piece, radius * (float) Math.cos(angle), radius * (float) Math.sin(angle), .21F, -1);
                    }
                } else {
                    float phase = (age - 1000) / 550F;
                    int fade = (int) ((1 - phase) * 255) << 24;
                    sprite(poses, HEART, 0, 0, 0, .68F, fade | 0xFFFFFF);
                    for (int point = 0; point < 16; point++) {
                        double angle = point * Math.PI / 8;
                        sprite(poses, SAVEPOINT, point % 2, phase * 1.5F * (float) Math.cos(angle),
                                phase * 1.5F * (float) Math.sin(angle), .125F, fade | 0xFFDF65);
                    }
                }
            }
            default -> {}
        }
    }

    private static void sprite(PoseStack poses, CharaSprite sprite, int frame, float left, float top, float size, int color) {
        if ((color >>> 24) == 0) return;
        var matrix = poses.last().pose();
        float half = size * .5F, width = half * sprite.width / sprite.height;
        float start = (float) frame / sprite.frames, end = (float) (frame + 1) / sprite.frames;
        RenderSystem.setShaderTexture(0, sprite.texture);
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        buffer.addVertex(matrix, left - width, top + half, 0).setUv(start, 0).setColor(color);
        buffer.addVertex(matrix, left - width, top - half, 0).setUv(start, 1).setColor(color);
        buffer.addVertex(matrix, left + width, top - half, 0).setUv(end, 1).setColor(color);
        buffer.addVertex(matrix, left + width, top + half, 0).setUv(end, 0).setColor(color);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }
}
