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
    private record Effect(WorldFx packet, long start, boolean hideNumber) {}
    private record Scar(net.minecraft.world.phys.Vec3 pos, float angle, long started) {}
    private static final java.util.Map<java.util.UUID, Scar> scars = new java.util.HashMap<>();
    private static final org.joml.Vector4f impact = new org.joml.Vector4f();
    private static long lastImpact;
    static org.joml.Vector4f impact() { return impact; }
    private static final List<Effect> effects = new ArrayList<>();
    private static final CharaSprite[] BATCH_TEXTURES = {null, SLICE, KNIFE_EDGE, DMG_NUM, BLOCK, DMG_MISS, HEART_BLUE, HEART,
            HEART_BREAK, HEART_SHARDS, SAVEPOINT};

    static void register() { WorldRenderEvents.AFTER_TRANSLUCENT.register(CharaWorldEffectsRenderer::render); }
    static void clear() {
        effects.clear();
        lastImpact = 0;
        impact.zero();
        scars.clear();
        CharaKnifeAnim.clear();
    }

    // 帧序从贴图顶端向下。逆挑需要从下端起笔，左右手再镜像。
    private static float angle(boolean left, boolean rising) {
        return (left ? 1 : -1) * (rising ? 138F : 48F);
    }

    static void scar(java.util.UUID id, String action, net.minecraft.nbt.CompoundTag tag, long now) {
        if (action.equals("clear") || action.equals("riposte")) scars.remove(id);
        else if (action.equals("riposte_ready") && tag.contains("cutX") && CharaClientConfig.enabled()) {
            var pos = new net.minecraft.world.phys.Vec3(tag.getDouble("cutX"), tag.getDouble("cutY"), tag.getDouble("cutZ"));
            var actor = net.minecraft.client.Minecraft.getInstance().level.getPlayerByUUID(id);
            boolean left = actor != null && actor.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT;
            boolean rising = tag.getFloat("knifeRelease") >
                    org.agmas.noellesroles.game.roles.neutral.chara.CharaItems.KNIFE_SWEEP_TICKS;
            scars.put(id, new Scar(pos, angle(left, rising), now));
        }
    }

    static void add(WorldFx packet) {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (level == null) return;
        var pos = packet.pos();
        if (packet.effect() == FxType.SOUL_TAKEN && CharaClientConfig.enabled()) CharaBladeTrace.harvest();
        if (packet.effect() == FxType.SOUL_DRAW || packet.effect() == FxType.SOUL_TAKEN || packet.effect() == FxType.SOUL_STOP) {
            effects.removeIf(e -> e.packet.effect() == FxType.SOUL_DRAW);
            if (packet.effect() == FxType.SOUL_STOP) return;
        }
        if (!CharaClientConfig.enabled() && (packet.effect() == FxType.SOUL_DRAW ||
                packet.effect() == FxType.SOUL_TAKEN || packet.effect() == FxType.KNIFE_SOUL)) return;
        switch (packet.effect()) {
            case MARK, SLOT_BREAK -> {
                int count = packet.effect() == FxType.MARK ? 8 : 18;
                for (int i = 0; i < count; i++) {
                    double angle = i * Math.PI * 2 / count;
                    level.addParticle(RED, pos.x + .35 * Math.cos(angle), pos.y + .35 * Math.sin(angle),
                            pos.z + level.random.nextGaussian() * .15, .08 * Math.cos(angle), .08 * Math.sin(angle), 0);
                }
            }
            case KNIFE_SHIELD, KNIFE_BLUE -> {
                var color = switch (packet.effect()) {
                    case KNIFE_BLUE -> CYAN;
                    case KNIFE_SHIELD -> new DustParticleOptions(new org.joml.Vector3f(1, .72F, .14F), .78F);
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
            case SOUL_YELLOW, SOUL_ORANGE, SOUL_GREEN, SOUL_PURPLE, SOUL_CYAN -> {
                if (!CharaClientConfig.enabled()) return;
                int rgb = soulColor(packet.effect());
                var dust = new DustParticleOptions(new org.joml.Vector3f(
                        ((rgb >> 16) & 0xFF) / 255F, ((rgb >> 8) & 0xFF) / 255F, (rgb & 0xFF) / 255F), .72F);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI * .25;
                    level.addParticle(dust, pos.x + .28 * Math.cos(a), pos.y + .2 * (i % 3 - 1),
                            pos.z + .28 * Math.sin(a), .05 * Math.cos(a), .06, .05 * Math.sin(a));
                }
            }
            default -> {}
        }
        if (packet.effect() == FxType.KNIFE_RIPOSTE && packet.actor() >= 0) {
            for (int i = effects.size() - 1; i >= 0; --i) {
                var old = effects.get(i);
                var hit = old.packet;
                if (hit.actor() == packet.actor() && hit.target() == packet.target()
                        && (hit.effect() == FxType.KNIFE_CRIT || hit.effect() == FxType.KNIFE_RISE)) {
                    effects.set(i, new Effect(hit, old.start, true));
                    break;
                }
            }
        }
        effects.add(new Effect(packet, Util.getMillis(), false));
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
        scars.values().removeIf(s -> now - s.started > 1200);
        effects.removeIf(e -> now - e.start >= switch (e.packet.effect()) {
            case SOUL_DRAW -> 1950;
            case KNIFE_SOUL -> 1130;
            case SOUL_TAKEN -> 130;
            case BLOCK, DEFLECT -> 650;
            case KNIFE_AWAKEN -> 520;
            case KNIFE_SHOCKWAVE -> 360;
            case RIFT -> 3500;
            case MARK, SLOT_BREAK -> 650;
            case SOUL_YELLOW, SOUL_ORANGE, SOUL_GREEN, SOUL_PURPLE, SOUL_CYAN -> 780;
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
        impact.zero();
        if (poses == null || effects.isEmpty() && scars.isEmpty()) return;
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
                if (texture == null) for (var scar : scars.values()) {
                    var pos = scar.pos.subtract(context.camera().getPosition());
                    long elapsed = now - scar.started;
                    if (elapsed < 265 || elapsed >= 1200) continue;
                    pos = pos.subtract(pos.normalize().scale(Math.min(.36, pos.length() * .25)));
                    poses.pushPose();
                    poses.translate(pos.x, pos.y, pos.z);
                    poses.mulPose(context.camera().rotation());
                    poses.mulPose(Axis.ZP.rotationDegrees(scar.angle));
                    float r = Math.min(.91F, (float) pos.length() * .3F) * (1200 - elapsed) / 935F;
                    rect(batch, poses, 0, 0, .024F, r, 0xFC280316);
                    rect(batch, poses, 0, 0, .011F, r, 0xFFCD0827);
                    rect(batch, poses, 0, r, .028F, .028F, 0xFFFFCE4A);
                    poses.popPose();
                }
                for (var effect : effects) {
                if (texture == DMG_NUM && effect.hideNumber) continue;
                    var relative = effect.packet.pos().subtract(context.camera().getPosition());
                    var kind = effect.packet.effect();
                    if (kind == FxType.MARK || kind == FxType.SLOT_BREAK || WorldFx.slash(kind)
                            || kind == FxType.KNIFE_SOUL || kind == FxType.BLOCK || kind == FxType.DEFLECT || kind == FxType.MISS)
                        relative = relative.subtract(relative.normalize().scale(Math.min(.35, relative.length() * .25)));
                    poses.pushPose();
                    poses.translate(relative.x, relative.y, relative.z);
                    // 近身、第三人称反看时，命中点可能落在相机前几厘米。
                    if (WorldFx.slash(kind) || kind == FxType.KNIFE_SOUL || kind == FxType.BLOCK || kind == FxType.DEFLECT) {
                        boolean number = texture == DMG_NUM;
                        double limit = switch (kind) {
                            case KNIFE_SOUL -> 3.8;
                            case BLOCK, DEFLECT -> 1.3;
                            default -> number ? 2.42 : 1.65;
                        };
                        float size = (float)Math.min(1, relative.length() / limit);
                        if (number && WorldFx.slash(kind)) {
                            // 跳字沿视线等比前移，避开头盔，保留方块的深度遮挡。
                            float pull = (float)Math.min(.32, .27 / Math.max(.01, relative.length()));
                            poses.translate(-relative.x * pull, -relative.y * pull, -relative.z * pull);
                            poses.scale(1 - pull, 1 - pull, 1 - pull);
                            poses.translate(0, .34F * size * (1 - size), 0);
                        }
                        poses.scale(size, size, size);
                    }
                    if (texture == null) {
                        if (kind == FxType.SOUL_TAKEN) {
                            var clip = poses.last().pose().transform(new org.joml.Vector4f(0, .12F, 0, 1));
                            RenderSystem.getModelViewMatrix().transform(clip);
                            context.projectionMatrix().transform(clip);
                            if (clip.w > .05F) CharaBladeTrace.harvestFrom(.5F + .5F * clip.x / clip.w, .5F - .5F * clip.y / clip.w);
                        }
                        if ((kind == FxType.KNIFE_CRIT || kind == FxType.KNIFE_RISE || kind == FxType.KNIFE_RIPOSTE)
                                && CharaClientConfig.full() && CharaEffects.isGenocideActive()
                                && relative.lengthSqr() < 324 && now - effect.start < 95
                                && (lastImpact == effect.start || effect.start - lastImpact >= 330)) {
                            var clip = poses.last().pose().transform(new org.joml.Vector4f(0, 0, 0, 1));
                            RenderSystem.getModelViewMatrix().transform(clip);
                            context.projectionMatrix().transform(clip);
                            if (clip.w > .05F && Math.abs(clip.x) < clip.w && Math.abs(clip.y) < clip.w) {
                                lastImpact = effect.start;
                                impact.set(.5F + .5F * clip.x / clip.w, .5F + .5F * clip.y / clip.w,
                                        .84F * (1 - (now - effect.start) / 95F), Math.min(.34F, .95F / clip.w));
                            }
                        }
                        if (CharaClientConfig.enabled()) {
                            poses.pushPose();
                            poses.mulPose(context.camera().rotation());
                            cut(batch, poses, effect.packet, now - effect.start);
                            poses.popPose();
                        }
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

    private static void rect(BufferBuilder b, PoseStack p, float x, float y, float w, float h, int color) {
        var m = p.last().pose();
        b.addVertex(m, x-w, y-h, 0).setColor(color);
        b.addVertex(m, x+w, y-h, 0).setColor(color);
        b.addVertex(m, x+w, y+h, 0).setColor(color);
        b.addVertex(m, x-w, y+h, 0).setColor(color);
    }

    private static void cut(BufferBuilder b, PoseStack p, WorldFx packet, long age) {
        var kind = packet.effect();
        boolean cross = kind == FxType.KNIFE_RIPOSTE;
        boolean block = kind == FxType.BLOCK || kind == FxType.DEFLECT;
        if (kind == FxType.SOUL_DRAW) {
            float t = Math.min(1, age / 1800F);
            p.translate(0, .44 * t, 0);
            int[] rows = {0x36,0x7F,0x7F,0x3E,0x1C,0x08};
            for (int y = 0; y < 6; ++y) for (int x = 0; x < 7; x++) {
                if ((rows[y] & 1 << x) == 0) continue;
                boolean crack = x == 3 - y%2 && t > .42F + y * .09F;
                rect(b, p, (x - 3) * .038F, (3 - y) * .038F, .019F, .019F, crack ? 0xFFB80834 : -1);
            }
            return;
        }
        int soulRgb = soulColor(kind);
        if (soulRgb != 0) {
            drawSoulEcho(b, p, age, soulRgb);
            return;
        }
        if (!block) {
            if (!cross || age < 260 || age >= 360) return;
            float t = (age - 260) / 100F;
            p.mulPose(Axis.ZP.rotationDegrees(angle(packet.left(), packet.rising())));
            for (int pass = 0; pass < 2; pass++) {
                if (pass == 1) p.mulPose(Axis.ZP.rotationDegrees(-90));
                for (int i = 0; i < 7; i++) {
                    float x = ((i & 1) == 0 ? 1 : -1) * (.035F + t * (.16F + .065F * (i % 3)));
                    float y = (.19F + t * .085F) * (i - 3) - .09F * t;
                    float r = (.027F + (i % 3) * .006F) * (1 - t);
                    rect(b, p, x, y, r, r, i == 2 ? 0xFFFF998D : 0xFFCF0A2F);
                }
            }
            return;
        }
        if (age > 345) return;
        float t = Math.clamp((age - 52) / 293F, 0, 1);
        p.scale(.32F, .32F, .32F);
        if (age < 180) {
            float r = Math.max(0, 1 - age / 180F);
            for (int k = 0; k < 5; k++) {
                float thin = (.016F + k * .021F) * r;
                float length = (.58F - k * .117F) * r;
                rect(b, p, 0, 0, thin, length, -1);
                rect(b, p, 0, 0, length * .76F, thin, -1);
            }
        }
        if (age < 78) return;
        p.mulPose(Axis.ZP.rotationDegrees(64));
        for (int pass = 0; pass < (kind == FxType.DEFLECT ? 2 : 1); pass++) {
            if (pass == 1) p.mulPose(Axis.ZP.rotationDegrees(90));
            float span = .98F * (1 - t * .35F);
            float width = Math.max(0, 1 - 1.72F * t);
            if (width > 0) {
                rect(b, p, 0, 0, .082F * width, span, 0xFF150512);
                rect(b, p, .007F, 0, .064F * width, span * .99F, 0xFFFC0728);
                rect(b, p, 0, 0, .034F * width, span * 1.07F, -1);
            }
            if (t < .16F) continue;
            for (int i = -7; i <= 7; i++) {
                float x = Math.signum(i) * t * t * (.25F + Math.abs(i % 4) * .16F);
                float y = i * (.118F + t * .068F);
                rect(b, p, x, y, .04F * (1 - t), .082F * (1 - t), i % 3 == 0 ? 0xFFFFE7DC : 0xFFED092E);
            }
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
                if (age < 360) {
                    int frame = (int)age / 60;
                    float flare = crit ? .20F * Math.max(0, 1 - age / 140F) : 0;
                    float size = reverse ? 3.35F : crit ? 3.05F : 2.65F;
                    poses.pushPose();
                    if (reverse && age >= 105 && CharaClientConfig.enabled()) {
                        poses.pushPose();
                        poses.mulPose(Axis.ZP.rotationDegrees(angle(packet.left(), !packet.rising())));
                        sprite(poses, buffer, texture, SLICE, Math.max(2, frame), 0, 0, 2.65F, 0xD9FF384B);
                        poses.popPose();
                    }
                    poses.mulPose(Axis.ZP.rotationDegrees(angle(packet.left(), packet.rising())));
                    if (CharaClientConfig.enabled()) {
                        sprite(poses, buffer, texture, SLICE, frame, -.035F, 0, size + flare,
                                crit ? 0xDDCF001F : 0xB4BF001B);
                        sprite(poses, buffer, texture, SLICE, frame, .035F, 0, size * .93F + flare,
                                reverse ? 0xFFFFB733 : 0xEFFF0024);
                    }
                    // 发光贴图为原始像素保留了透明边距，按原高度对齐三层刀痕。
                    sprite(poses, buffer, texture, KNIFE_EDGE, frame, 0, 0, size * .87F * KNIFE_EDGE.height / SLICE.height, -1);
                    poses.popPose();
                    if (reverse && age >= 130 && age < 195 && CharaClientConfig.enabled())
                        sprite(poses, buffer, texture, SAVEPOINT, 0, 0, 0, .34F, -1);
                }
                int delay = crit ? 165 : 58;
                if (age < delay) return;
                time = (age - delay) / 1100F;
                alpha = Math.clamp((int)((1 - time) * 920), 0, 255) << 24;
                if (time >= 1) return;
                float height = crit ? .52F : .29F;
                float jump = 1.02F + 1.7F * time - 1.55F * time * time;
                int count = crit ? 4 : 3;
                for (int digit = 0; digit < count; digit++) {
                    float left = (digit - (count - 1) * .5F) * height * .89F;
                    float pixel = height / DMG_NUM.height;
                    if (crit && CharaClientConfig.full() && CharaEffects.isGenocideActive() && time < .11F)
                        sprite(poses, buffer, texture, DMG_NUM, 9, left - 3 * pixel, jump + pixel, height, 0x9CE40B29);
                    if (crit) sprite(poses, buffer, texture, DMG_NUM, 9, left + pixel, jump - pixel, height, alpha | 0x030104);
                    sprite(poses, buffer, texture, DMG_NUM, 9, left, jump, height, alpha | (crit ? 0xFF0027 : 0xFF4747));
                }
            }
            case BLOCK, DEFLECT -> {
                if (age > 85) sprite(poses, buffer, texture, BLOCK, 0, 0, .16F + time * .29F,
                        .105F + .035F * Math.min(1, (age - 85) / 50F), Math.clamp((int)(650 - age) * 2, 0, 255) << 24 | 0xFFFFFF);
            }
            case MISS -> {
                if (age < 170) sprite(poses, buffer, texture, DMG_MISS, 0, -.09F, time * .4F + .045F, .36F,
                        (int) (190 * (1 - age / 170F)) << 24 | 0x87FFFF);
                sprite(poses, buffer, texture, DMG_MISS, 0, 0, time * .4F, .34F, alpha | 0xFFFFFF);
            }
            case SOUL_TAKEN -> sprite(poses, buffer, texture, HEART_BREAK, 0, 0, .12F, .34F, -1);
            case KNIFE_SOUL -> {
                age -= 380;
                if (age < 0) return;
                if (age < 90) sprite(poses, buffer, texture, HEART, 0, 0, .12F, .29F, -1);
                else if (age < 260) sprite(poses, buffer, texture, HEART_BREAK, 0, 0, .12F, .41F, -1);
                else {
                    float t = Math.min(1F, (age - 260) / 480F);
                    float r = .6F * (1 - (1 - t) * (1 - t));
                    for (int i = 0; i < 4; ++i) {
                        double angle = i * Math.PI * .5 + .76;
                        sprite(poses, buffer, texture, HEART_SHARDS, i, (float)(r * Math.cos(angle)),
                                (float)(r * Math.sin(angle)) + .1F - t * t * .42F, .19F * (1 - t), -1);
                    }
                }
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

    private static int soulColor(FxType type) {
        return switch (type) {
            case SOUL_YELLOW -> 0xFFE44D;
            case SOUL_ORANGE -> 0xFF9224;
            case SOUL_GREEN -> 0x39E65C;
            case SOUL_PURPLE -> 0xC84BFF;
            case SOUL_CYAN -> 0x42E8FF;
            default -> 0;
        };
    }

    /** 9×8 原版 UT 像素心（纯黑描边 + 精确魂色）与 4 枚同色像素碎片。 */
    private static void drawSoulEcho(BufferBuilder b, PoseStack p, long age, int rgb) {
        float t = Math.clamp(age / 780F, 0F, 1F);
        float alpha = t < 0.14F ? t / 0.14F : 1F - Math.max(0F, (t - 0.55F) / 0.45F);
        int a = Math.clamp(Math.round(alpha * 255F), 0, 255);
        if (a <= 4) return;
        int col = (a << 24) | (rgb & 0xFFFFFF);
        int outline = (Math.round(a * 0.88F) << 24);
        p.translate(0, 0.24F + 0.34F * t, 0);
        float pulse = 1F + 0.12F * (float) Math.sin(t * Math.PI * 2F);
        float step = 0.044F * pulse;
        int[] rows = {0x0C6, 0x1EF, 0x1FF, 0x1FF, 0x0FE, 0x07C, 0x038, 0x010};
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 9; x++) {
                if ((rows[y] & (1 << x)) == 0) continue;
                rect(b, p, (x - 4) * step, (3.5F - y) * step, step * 0.68F, step * 0.68F, outline);
            }
        }
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 9; x++) {
                if ((rows[y] & (1 << x)) == 0) continue;
                rect(b, p, (x - 4) * step, (3.5F - y) * step, step * 0.52F, step * 0.52F, col);
            }
        }
        // 4 枚同色像素碎片向外轻散
        float radius = 0.22F + 0.52F * (1F - (1F - t) * (1F - t));
        float shard = 0.036F * (1F - 0.5F * t);
        for (int i = 0; i < 4; i++) {
            double ang = i * Math.PI * 0.5 + 0.785 + t * 0.45;
            float sx = (float) Math.cos(ang) * radius;
            float sy = (float) Math.sin(ang) * radius - 0.16F * t * t;
            rect(b, p, sx, sy, shard * 1.25F, shard * 1.25F, outline);
            rect(b, p, sx, sy, shard, shard, col);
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
