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
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.DustParticleOptions;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets.FxType;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets.WorldFx;
import static org.agmas.noellesroles.game.roles.neutral.chara.client.CharaSprite.*;

final class CharaWorldEffectsRenderer {
    private record Arc(Vec3 center, Vec3 look, Vec3 axis, boolean reverse, long start) {}
    private static final List<Arc> arcs = new ArrayList<>();
    private record Effect(WorldFx packet, long start) {}
    private static final List<Effect> effects = new ArrayList<>();
    private static final CharaSprite[] BATCH_TEXTURES = {null, SLICE, DMG_NUM, BLOCK, DMG_MISS, HEART_BLUE, HEART,
            HEART_BREAK, HEART_SHARDS, SAVEPOINT};

    static void register() { WorldRenderEvents.AFTER_TRANSLUCENT.register(CharaWorldEffectsRenderer::render); }
    static void clear() {
        effects.clear();
        arcs.clear();
        CharaKnifeAnim.clear();
    }

    static void addSwingArc(Player actor, boolean reverse) {
        Vec3 look = actor.getLookAngle().normalize();
        // 用偏航定右向量，正上看或正下看时仍有稳定的刀面。
        Vec3 right = Vec3.directionFromRotation(0, actor.getYRot() + 90).normalize();
        Vec3 up = right.cross(look).normalize();
        double tilt = Math.toRadians(reverse ? 32 : -32);
        double hand = actor.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        Vec3 axis = right.scale(hand * (reverse ? 1 : -1) * Math.cos(tilt)).add(up.scale(Math.sin(tilt)));
        arcs.add(new Arc(actor.getEyePosition().add(look.scale(.95)), look, axis, reverse, Util.getMillis()));
    }

    static void add(WorldFx packet) {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (level == null) return;
        var pos = packet.pos();
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if ((packet.effect() == FxType.KNIFE_CRIT || packet.effect() == FxType.KNIFE_RIPOSTE)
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
            case BLOCK -> {
                for (int step = 0; step < 18; step++) level.addParticle(ParticleTypes.ELECTRIC_SPARK,
                        pos.x, pos.y, pos.z, level.random.nextGaussian() * .2, level.random.nextDouble() * .3,
                        level.random.nextGaussian() * .2);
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
        arcs.removeIf(arc -> now - arc.start >= 220);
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

    private static void swingArc(BufferBuilder batch, Matrix4f m, Vec3 camera, Arc arc, long now) {
        float t = (now - arc.start) / 220F;
        if (t >= 1) return;
        float head = Math.min(1, t * 2.5F);
        float tail = Math.max(0, (t - .22F) / .78F);
        Vec3 origin = arc.center.subtract(camera);
        int edge = arc.reverse ? 0xFFD8A6 : 0xF1FBFF;
        Vec3 inner = null, ridge = null, outer = null;
        int lastAlpha = 0;
        for (int i = 0; i <= 36; i++) {
            float u = i / 36F;
            double angle = Math.toRadians(135 * (tail + (head - tail) * u - .5));
            Vec3 ray = arc.look.scale(Math.cos(angle)).add(arc.axis.scale(Math.sin(angle)));
            float taper = (float) Math.sin(u * Math.PI);
            float width = taper * (1 - t * t);
            Vec3 tip = origin.add(ray.scale(1.28));
            Vec3 line = tip.subtract(ray.scale(.038 * width));
            Vec3 base = tip.subtract(ray.scale(.26 * width));
            int alpha = Math.round(250 * width * (.22F + .78F * u)) << 24;
            if (i > 0) {
                vertex(batch, m, inner, 0xFF1434);
                vertex(batch, m, base, 0xFF1434);
                vertex(batch, m, line, alpha | 0xFF1434);
                vertex(batch, m, ridge, lastAlpha | 0xFF1434);
                vertex(batch, m, ridge, lastAlpha | edge);
                vertex(batch, m, line, alpha | edge);
                vertex(batch, m, tip, alpha | edge);
                vertex(batch, m, outer, lastAlpha | edge);
            }
            inner = base;
            ridge = line;
            outer = tip;
            lastAlpha = alpha;
        }
    }

    private static void vertex(BufferBuilder batch, Matrix4f m, Vec3 v, int color) {
        batch.addVertex(m, (float) v.x, (float) v.y, (float) v.z).setColor(color);
    }

    private static void awaken(BufferBuilder batch, PoseStack poses, long age) {
        float t = Math.min(1, age / 520F);
        float spread = t * (2 - t);
        float radius = .28F + 1.65F * spread;
        int red = Math.round(225 * (1 - t) * (1 - t)) << 24 | 0xFF1434;
        var m = poses.last().pose();
        for (int i = 0; i < 72; i++) {
            double a = i * Math.PI / 36;
            double b = (i + 1) * Math.PI / 36;
            float x = (float) Math.cos(a) * radius, z = (float) Math.sin(a) * radius;
            float nx = (float) Math.cos(b) * radius, nz = (float) Math.sin(b) * radius;
            float y = -.62F + .38F * t;
            float h = .15F + .30F * (float) Math.pow(Math.sin(i * 3.7 + t * 14), 4);
            batch.addVertex(m, x, y, z).setColor(red);
            batch.addVertex(m, nx, y, nz).setColor(red);
            batch.addVertex(m, nx * .96F, y + h, nz * .96F).setColor(0xFF002B);
            batch.addVertex(m, x * .96F, y + h * .55F, z * .96F).setColor(0xFF002B);
        }
        for (int i = 0; i < 18; i++) {
            double angle = i * 2.39996 + t * .72;
            double distance = .28 + (.72 + i % 5 * .22) * spread;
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
        if (poses == null || effects.isEmpty() && arcs.isEmpty()) return;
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
                if (texture == null) {
                    for (Arc arc : arcs) swingArc(batch, poses.last().pose(), context.camera().getPosition(), arc, now);
                }
                for (var effect : effects) {
                    var relative = effect.packet.pos().subtract(context.camera().getPosition());
                    var kind = effect.packet.effect();
                    if (kind == FxType.MARK || kind == FxType.SLOT_BREAK || kind == FxType.KNIFE_HIT
                            || kind == FxType.KNIFE_CRIT || kind == FxType.KNIFE_RIPOSTE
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
            case KNIFE_HIT, KNIFE_CRIT, KNIFE_RIPOSTE -> {
                boolean reverse = packet.effect() == FxType.KNIFE_RIPOSTE;
                boolean crit = packet.effect() != FxType.KNIFE_HIT;
                if (age < 360) {
                    poses.pushPose();
                    poses.mulPose(Axis.ZP.rotationDegrees(reverse ? 42 : -48));
                    int frame = (int) age / 60;
                    float flare = crit ? .18F * Math.max(0, 1 - age / 140F) : 0;
                    sprite(poses, buffer, texture, SLICE, frame, -.035F, 0, (crit ? 2.72F : 2.54F) + flare,
                            crit ? 0xDDCF001F : 0xB4BF001B);
                    sprite(poses, buffer, texture, SLICE, frame, .035F, 0, 2.46F + flare,
                            reverse ? 0xFFFFB733 : 0xEFFF0024);
                    sprite(poses, buffer, texture, SLICE, frame, 0, 0, 2.28F, -1);
                    poses.popPose();
                }
                if (time >= 1) return;
                float height = crit ? .49F : .29F;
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
