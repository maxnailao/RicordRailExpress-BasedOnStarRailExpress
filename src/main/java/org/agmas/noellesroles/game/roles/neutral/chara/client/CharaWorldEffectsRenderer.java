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
import net.minecraft.core.particles.DustParticleOptions;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets.FxType;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets.WorldFx;
import static org.agmas.noellesroles.game.roles.neutral.chara.client.CharaSprite.*;

final class CharaWorldEffectsRenderer {
    private record Effect(WorldFx packet, long start) {}
    private static final List<Effect> effects = new ArrayList<>();
    private static final CharaSprite[] BATCH_TEXTURES = {null, SLICE, DMG_NUM, BLOCK, DMG_MISS, HEART_BLUE, HEART,
            HEART_BREAK, HEART_SHARDS, SAVEPOINT};

    static void register() { WorldRenderEvents.AFTER_TRANSLUCENT.register(CharaWorldEffectsRenderer::render); }
    static void clear() {
        effects.clear();
        CharaKnifeAnim.clear();
    }

    static void add(WorldFx packet) {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (level == null) return;
        var pos = packet.pos();
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if ((packet.effect() == FxType.KNIFE_CRIT || packet.effect() == FxType.KNIFE_RISE || packet.effect() == FxType.KNIFE_RIPOSTE)
                && CharaEffects.isGenocideActive()
                && player != null && player.position().distanceToSqr(pos) <= 324)
            CharaGenocideHud.triggerInvert(.55F);
        switch (packet.effect()) {
            case MARK, SLOT_BREAK -> {
                int count = packet.effect() == FxType.MARK ? 8 : 18;
                for (int i = 0; i < count; i++) {
                    double angle = i * Math.PI * 2 / count;
                    level.addParticle(RED, pos.x + .35 * Math.cos(angle), pos.y + .35 * Math.sin(angle),
                            pos.z + level.random.nextGaussian() * .15, .08 * Math.cos(angle), .08 * Math.sin(angle), 0);
                }
            }
            case KNIFE_SHIELD, KNIFE_BLUE, BLOCK, KNIFE_RIPOSTE -> {
                var color = switch (packet.effect()) {
                    case KNIFE_BLUE -> CYAN;
                    case KNIFE_SHIELD -> new DustParticleOptions(new org.joml.Vector3f(1, .72F, .14F), .78F);
                    case BLOCK -> new DustParticleOptions(new org.joml.Vector3f(1, .98F, .93F), .48F);
                    default -> RED;
                };
                for (int i = -3; i <= 3; i++)
                    level.addParticle(color, pos.x, pos.y, pos.z, .042 * i, .07 + .036 * i, .02 * (i % 2));
            }
            case PULSE -> CharaGenocideHud.sound(CharaSounds.JUDGE_EYEFLASH, .45F, 1.1F);
            case JUDGE_AWAKEN -> level.playLocalSound(pos.x, pos.y, pos.z, CharaSounds.JUDGE_EYEFLASH,
                    net.minecraft.sounds.SoundSource.PLAYERS, .8F, 1.2F, false);
            case BOND -> {
                for (int step = 0; step < 24; step++) {
                    double angle = step * Math.PI / 12 + level.getGameTime() * .1;
                    level.addParticle(ParticleTypes.WAX_ON, pos.x + .64 * Math.cos(angle), pos.y + .1,
                            pos.z + .64 * Math.sin(angle), 0, .018, 0);
                }
                return;
            }
            default -> {}
        }
        effects.add(new Effect(packet, Util.getMillis()));
    }

    private static final DustParticleOptions CYAN = new DustParticleOptions(new org.joml.Vector3f(.09F, .86F, 1), .65F);
    private static final DustParticleOptions RED = new DustParticleOptions(new org.joml.Vector3f(1, .02F, .09F), .75F);

    static void ember(net.minecraft.world.phys.Vec3 pos, boolean blue) {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (level == null) return;
        var r = level.random;
        level.addParticle(blue ? CYAN : RED, pos.x + r.nextGaussian() * 1.6, pos.y + r.nextDouble() * 2,
                pos.z + r.nextGaussian() * 1.6, 0, .09, 0);
    }

    static void tick() {
        long now = Util.getMillis();
        effects.removeIf(e -> now - e.start >= switch (e.packet.effect()) {
            case KNIFE_AWAKEN -> 520;
            case KNIFE_SHOCKWAVE -> 360;
            case RIFT -> 3500;
            case MARK, SLOT_BREAK -> 650;
            default -> 1550;
        });
        for (var e : effects) {
            boolean blue = e.packet.effect() == FxType.JUDGE_AWAKEN;
            if (blue || e.packet.effect() == FxType.RIFT) ember(e.packet.pos(), blue);
        }
    }

    private static void ground(BufferBuilder buffer, PoseStack poses, boolean blue, long age) {
        ground(buffer, poses, blue, age, false);
    }

    private static void ground(BufferBuilder buffer, PoseStack poses, boolean blue, long age, boolean pulse) {
        float t = Math.min(1, age / (pulse ? 1100F : blue ? 1400F : 3500F));
        float radius = (pulse ? (blue ? 1.3F : 1.6F) : blue ? 1.8F : 6F) * (1 - (1 - t) * (1 - t));
        int alpha = Math.round(255 * (1 - t * t)) << 24;
        int color = alpha | (blue ? 0x38E8FF : 0xFF1231);
        var matrix = poses.last().pose();
        int count = blue ? 48 : 128;
        for (int i = 0; i < count; i++) {
            double a = Math.PI * 2 * i / count;
            float x = (float) Math.cos(a) * radius, z = (float) Math.sin(a) * radius;
            pixel(buffer, matrix, x, .055F, z, .065F, i % 5 == 0 ? alpha | 0xFFFFFF : color);
            if (i % 4 == 0) pixel(buffer, matrix, x * .78F, t * 2, z * .78F, .04F, alpha | 0xFFFFFF);
        }
        if (!blue && !pulse) for (int ray = 0; ray < 9; ray++) {
            double angle = ray * 2.399;
            for (int i = 1; i < radius * (6 + ray % 4); i++) {
                double a = angle + .09 * Math.sin(i * .51 + ray) + .03 * Math.sin(i * 3);
                pixel(buffer, matrix, (float) Math.cos(a) * i * .105F, .035F,
                        (float) Math.sin(a) * i * .105F, .09F - i * .0009F, color);
            }
        }
    }

    private static void awaken(BufferBuilder batch, PoseStack poses, long age) {
        float t = Math.min(1, age / 520F);
        float spread = t * (2 - t);
        for (int i = 0; i < 18; i++) {
            double angle = i * 2.39996 + t * .72;
            double distance = .19 + (.34 + i % 5 * .13) * spread;
            double height = (.66 + i % 7 * .32) * t - 2.02 * t * t;
            poses.pushPose();
            poses.translate(Math.cos(angle) * distance, height, Math.sin(angle) * distance);
            poses.mulPose(Axis.YP.rotationDegrees(137 * i + 540 * t));
            poses.mulPose(Axis.XP.rotationDegrees(63 * i + 420 * t));
            poses.scale(1, 1, .38F);
            int color = Math.round(255 * (1 - t * t)) << 24 | (i % 2 == 0 ? 0x7A4834 : 0xFF1A38);
            pixel(batch, poses.last().pose(), 0, 0, 0, .044F + .012F * (i % 3), color);
            poses.popPose();
        }
    }

    private static void shockwave(BufferBuilder batch, PoseStack poses, long age) {
        float t = Math.min(1F, age / 360F);
        float radius = 2.6F * (1 - (1 - t) * (1 - t));
        int alpha = Math.round(240 * (1 - t * t)) << 24;
        var matrix = poses.last().pose();
        for (int i = 0; i < 144; i++) {
            double angle = i * Math.PI / 72;
            float x = (float) Math.cos(angle), z = (float) Math.sin(angle);
            pixel(batch, matrix, radius * x, 0, radius * z, .064F, alpha | 0xFF1032);
            pixel(batch, matrix, (radius - .045F) * x, .006F, (radius - .045F) * z, .033F, alpha | 0xFFF7ED);
        }
    }

    private static void pixel(BufferBuilder b, org.joml.Matrix4f m, float x, float y, float z, float r, int color) {
        b.addVertex(m, x-r, y, z-r).setColor(color);
        b.addVertex(m, x+r, y, z-r).setColor(color);
        b.addVertex(m, x+r, y, z+r).setColor(color);
        b.addVertex(m, x-r, y, z+r).setColor(color);
    }

    private static void render(WorldRenderContext context) {
        var poses = context.matrixStack();
        if (poses == null || effects.isEmpty()) return;
        long now = Util.getMillis();
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        try {
            for (var texture : BATCH_TEXTURES) {
                if (texture != null && (effects.isEmpty() || !texture.ensureReady())) continue;
                RenderSystem.setShader(texture == null ? GameRenderer::getPositionColorShader : GameRenderer::getPositionTexColorShader);
                if (texture != null) RenderSystem.setShaderTexture(0, texture.texture);
                var batch = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                        texture == null ? DefaultVertexFormat.POSITION_COLOR : DefaultVertexFormat.POSITION_TEX_COLOR);
                for (var effect : effects) {
                    var relative = effect.packet.pos().subtract(context.camera().getPosition());
                    var kind = effect.packet.effect();
                    if (kind == FxType.MARK || kind == FxType.SLOT_BREAK || kind == FxType.KNIFE_HIT
                            || kind == FxType.KNIFE_CRIT || kind == FxType.KNIFE_RISE || kind == FxType.KNIFE_RIPOSTE
                            || kind == FxType.BLOCK || kind == FxType.MISS)
                        relative = relative.subtract(relative.normalize().scale(Math.min(.35, relative.length() * .25)));
                    poses.pushPose();
                    poses.translate(relative.x, relative.y, relative.z);
                    if (texture == null) {
                        if (kind == FxType.KNIFE_AWAKEN) awaken(batch, poses, now - effect.start);
                        if (kind == FxType.KNIFE_SHOCKWAVE) shockwave(batch, poses, now - effect.start);
                        if (kind == FxType.RIFT || kind == FxType.JUDGE_AWAKEN)
                            ground(batch, poses, kind == FxType.JUDGE_AWAKEN, now - effect.start);
                        if (kind == FxType.PULSE) {
                            poses.pushPose();
                            poses.translate(0, -1, 0);
                            long age = now - effect.start;
                            ground(batch, poses, true, age, true);
                            ground(batch, poses, false, age, true);
                            CharaWorldCorruptionRenderer.prism(batch, poses.last().pose(), 0, 1, 0, .55F, 2, .55F,
                                    .32F * Math.max(0, 1 - age / 1100F));
                            poses.popPose();
                        }
                    } else {
                        poses.mulPose(context.camera().rotation());
                        draw(poses, batch, texture, effect.packet, now - effect.start);
                    }
                    poses.popPose();
                }
                var mesh = batch.build();
                if (mesh != null) BufferUploader.drawWithShader(mesh);
            }
        } finally {
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }
    }

    private static void draw(PoseStack poses, BufferBuilder buffer, CharaSprite texture, WorldFx packet, long age) {
        float time = age / 1100F;
        int alpha = Math.clamp((int) ((1 - time) * 920), 0, 255) << 24;
        switch (packet.effect()) {
            case MARK, SLOT_BREAK -> {
                float t = Math.min(1F, age / 650F);
                int red = (int) (255 * (1 - t * t)) << 24 | 0xFF1935;
                boolean mark = packet.effect() == FxType.MARK;
                if (mark) sprite(poses, buffer, texture, HEART, 0, 0, 0,
                        .45F + .2F * (float) Math.sin(t * Math.PI * 2), red);
                else if (age < 320) sprite(poses, buffer, texture, SLICE,
                        (int) (age * SLICE.frames / 320), 0, 0, 1.65F, red);
                float radius = mark ? .32F + .5F * (1 - t) * (1 - t) : .12F + t * .92F;
                for (int i = 0; i < 4; i++) {
                    double angle = i * Math.PI / 2 + (mark ? 0 : Math.PI / 4 + t);
                    sprite(poses, buffer, texture, HEART_SHARDS, i, radius * (float) Math.cos(angle),
                            radius * (float) Math.sin(angle), mark ? .13F : .24F, red);
                }
            }
            case KNIFE_HIT, KNIFE_CRIT, KNIFE_RISE, KNIFE_RIPOSTE -> {
                boolean reverse = packet.effect() == FxType.KNIFE_RIPOSTE;
                boolean crit = packet.effect() != FxType.KNIFE_HIT;
                int length = reverse ? 300 : crit ? 220 : 100;
                if (age < length) {
                    int frame = (int)(age * 6 / length);
                    poses.pushPose();
                    poses.mulPose(Axis.ZP.rotationDegrees(reverse || packet.effect() == FxType.KNIFE_RISE ? 42 : -48));
                    float size = reverse ? 1.86F : crit ? 1.68F : .94F;
                    sprite(poses, buffer, texture, SLICE, frame, .018F, 0, size + .09F, 0xEEE91632);
                    sprite(poses, buffer, texture, SLICE, frame, 0, 0, size, 0xFFFFF4EF);
                    if (reverse) {
                        poses.mulPose(Axis.ZP.rotationDegrees(-90));
                        sprite(poses, buffer, texture, SLICE, frame, 0, 0, size, 0xDFEA1D38);
                        if (age < 65) sprite(poses, buffer, texture, SAVEPOINT, 0, 0, 0, .26F, -1);
                    }
                    poses.popPose();
                }
                if (time >= 1) return;
                float height = crit ? .36F : .21F;
                float jump = 1.02F + 1.7F * time - 1.55F * time * time;
                int count = crit ? 4 : 3;
                for (int digit = 0; digit < count; digit++) {
                    float left = (digit - (count - 1) * .5F) * height * .89F;
                    float pixel = height / DMG_NUM.height;
                    if (crit) sprite(poses, buffer, texture, DMG_NUM, 9, left + pixel, jump - pixel, height, alpha | 0x030104);
                    sprite(poses, buffer, texture, DMG_NUM, 9, left, jump, height, alpha | (crit ? 0xFF0027 : 0xFF4747));
                }
            }
            case BLOCK -> sprite(poses, buffer, texture, BLOCK, 0, 0, .25F + time * .38F, .28F, alpha | 0xFFFFFF);
            case MISS -> {
                if (age < 170) sprite(poses, buffer, texture, DMG_MISS, 0, -.09F, time * .4F + .045F, .36F,
                        (int) (190 * (1 - age / 170F)) << 24 | 0x87FFFF);
                sprite(poses, buffer, texture, DMG_MISS, 0, 0, time * .4F, .34F, alpha | 0xFFFFFF);
            }
            case JUDGE_AWAKEN -> sprite(poses, buffer, texture, HEART_BLUE, 0, 0, 1.25F + time, .55F, alpha | 0xFFFFFF);
            case PULSE -> sprite(poses, buffer, texture, HEART, 0, 0, .95F + time, .45F + .1F * (float) Math.sin(age * .018), alpha | 0xFFFFFF);
            case REFUSE_3D -> {
                if (age < 220) sprite(poses, buffer, texture, age < 100 ? HEART : HEART_BREAK, 0, 0, 0, .58F, -1);
                else if (age < 1000) {
                    float phase = (age - 220) / 780F;
                    for (int piece = 0; piece < 4; piece++) {
                        double angle = piece * Math.PI / 2 + phase * phase * Math.PI * 4;
                        float radius = (float) Math.sin(Math.PI * Math.sqrt(phase)) * .85F;
                        sprite(poses, buffer, texture, HEART_SHARDS, piece, radius * (float) Math.cos(angle), radius * (float) Math.sin(angle), .21F, -1);
                    }
                } else {
                    float phase = (age - 1000) / 550F;
                    int fade = (int) ((1 - phase) * 255) << 24;
                    sprite(poses, buffer, texture, HEART, 0, 0, 0, .68F, fade | 0xFFFFFF);
                    for (int point = 0; point < 16; point++) {
                        double angle = point * Math.PI / 8;
                        sprite(poses, buffer, texture, SAVEPOINT, point % 2, phase * 1.5F * (float) Math.cos(angle),
                                phase * 1.5F * (float) Math.sin(angle), .125F, fade | 0xFFDF65);
                    }
                }
            }
            default -> {}
        }
    }

    private static void sprite(PoseStack poses, BufferBuilder buffer, CharaSprite texture, CharaSprite sprite, int frame, float left, float top, float size, int color) {
        if (texture != sprite || (color >>> 24) == 0) return;
        var matrix = poses.last().pose();
        float half = size * .5F, width = half * sprite.width / sprite.height;
        float start = (float) frame / sprite.frames, end = (float) (frame + 1) / sprite.frames;
        buffer.addVertex(matrix, left - width, top + half, 0).setUv(start, 0).setColor(color);
        buffer.addVertex(matrix, left - width, top - half, 0).setUv(start, 1).setColor(color);
        buffer.addVertex(matrix, left + width, top - half, 0).setUv(end, 1).setColor(color);
        buffer.addVertex(matrix, left + width, top + half, 0).setUv(end, 0).setColor(color);
    }
}
