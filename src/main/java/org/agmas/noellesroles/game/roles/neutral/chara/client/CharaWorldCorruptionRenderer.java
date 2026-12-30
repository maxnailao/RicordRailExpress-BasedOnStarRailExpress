package org.agmas.noellesroles.game.roles.neutral.chara.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.apocalypse.client.DualityHud;
import org.joml.Matrix4f;
import java.util.Random;
import static org.agmas.noellesroles.game.roles.neutral.chara.client.CharaSprite.*;

final class CharaWorldCorruptionRenderer {
    private enum Kind { DIGITS, TEAR, GASH, MERCY, AIR }
    private record Mark(Kind kind, Vec3 pos, BlockPos block, Direction face, int span,
                        float width, int variant, long born, int life) {}
    private record Prepared(Mark mark, Matrix4f matrix, Matrix4f accent, long age) {}
    private record Ghost(Vec3 pos, float yaw, boolean crouch, long born) {}
    private static final List<Mark> marks = new ArrayList<>();
    private static final List<Ghost> ghosts = new ArrayList<>();
    private static final Random random = new Random();
    private static final CharaSprite[] BATCH_TEXTURES = {null, DMG_NUM, REALITY_TEARS, MERCY_ETCH, SLICE};
    private static final String[] BROKEN_HEART = {"01100110", "11101111", "11110111", "11101111", "01110110", "00101100", "00011000"};
    private static Vec3 last;
    private static long lastTearSoundMs;

    static void clear() {
        marks.clear();
        ghosts.clear();
        last = null;
        lastTearSoundMs = 0;
    }

    private static Direction tangent(Direction face) {
        return face.getAxis().isVertical() ? Direction.EAST : face.getClockWise();
    }

    private static boolean hasContinuousSurface(ClientLevel level, BlockPos origin, Direction face, int spanU) {
        for (int i = 0; i < spanU; i++) {
            var p = origin.relative(tangent(face), i - spanU / 2);
            var front = p.relative(face);
            if (!level.getBlockState(p).isSolidRender(level, p)
                    || level.getBlockState(front).isSolidRender(level, front)
                    || !level.getBlockState(front).getCollisionShape(level, front).isEmpty()) return false;
        }
        return true;
    }

    private static boolean visible(Minecraft mc, net.minecraft.world.entity.player.Player owner) {
        return owner != null && owner.isAlive() && !owner.isSpectator() && !owner.isInvisible() && !owner.isInvisibleTo(mc.player)
                && !DualityHud.blocked(owner) && owner.distanceToSqr(mc.player) <= 784;
    }

    static void tick() {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !CharaClientConfig.enabled()) {
            clear();
            return;
        }
        if (mc.isPaused()) return;
        var level = mc.level;
        long now = Util.getMillis();
        marks.removeIf(m -> now - m.born >= m.life || m.pos.distanceToSqr(mc.player.position()) > 1024
                || m.face != null && !hasContinuousSurface(level, m.block, m.face, m.span));
        ghosts.removeIf(g -> now - g.born >= 450);
        int tier = CharaGenocideHud.tier();
        int cap = tier == 3 || CharaGenocideHud.shaderProximity() > .25F ? 54 : tier == 2 ? 36 : 22;
        if (!CharaClientConfig.full()) cap /= 2;
        while (marks.size() > cap) marks.removeFirst();
        var ownerId = CharaGenocideHud.owner();
        var owner = ownerId == null ? null : level.getPlayerByUUID(ownerId);
        if (!visible(mc, owner)) {
            ghosts.clear();
            last = null;
        } else {
            boolean first = owner == mc.player && mc.options.getCameraType().isFirstPerson();
            if (first) ghosts.clear();
            var pos = owner.position();
            if (last == null || pos.distanceToSqr(last) > 25) {
                last = pos;
                ghosts.clear();
            } else if (pos.distanceToSqr(last) >= .28 * .28) {
                last = pos;
                if (!first) {
                    if (ghosts.size() == 12) ghosts.removeFirst();
                    ghosts.add(new Ghost(pos, owner.yBodyRot, owner.isCrouching(), now));
                }
                if (marks.size() < cap && random.nextFloat() < .65F)
                    spawn(mc, pos.add(0, 1, 0), true, now);
            }
        }
        if (marks.size() < cap && random.nextFloat() < cap / 42F)
            spawn(mc, mc.player.getEyePosition(), false, now);
    }

    private static void spawn(Minecraft mc, Vec3 start, boolean trail, long now) {
        var level = mc.level;
        int roll = random.nextInt(100);
        Kind kind = trail ? (roll < 55 ? Kind.GASH : Kind.DIGITS)
                : roll < 45 ? Kind.DIGITS : roll < 65 ? Kind.TEAR : roll < 85 ? Kind.GASH : Kind.AIR;
        for (int attempt = 0; attempt < 5; attempt++) {
            Vec3 ray = new Vec3(random.nextDouble(-1, 1), random.nextDouble(-.9, .65), random.nextDouble(-1, 1));
            if (!trail) ray = ray.add(mc.player.getLookAngle().scale(.85));
            if (kind == Kind.TEAR) ray = ray.multiply(1, .18, 1);
            if (trail && attempt == 3) ray = new Vec3(0, -1, 0);
            if (ray.lengthSqr() < 1.0E-4) continue;
            var end = start.add(ray.normalize().scale(trail ? 3 : random.nextDouble(2, 12)));
            var hit = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
            if (kind == Kind.AIR) {
                if (hit.getType() == HitResult.Type.MISS && level.getBlockState(BlockPos.containing(end)).isAir())
                    marks.add(new Mark(kind, end, null, null, 0, random.nextFloat(.14F, .36F),
                            random.nextInt(4), now, random.nextInt(300, 651)));
                else continue;
                return;
            }
            if (hit.getType() != HitResult.Type.BLOCK) continue;
            var face = hit.getDirection();
            var block = hit.getBlockPos();
            boolean wall = face.getAxis().isHorizontal();
            if (!wall && (kind == Kind.TEAR || face == Direction.DOWN)) continue;
            boolean mercy = kind == Kind.GASH && wall && block.getY() < start.y
                    && level.getMaxLocalRawBrightness(block.relative(face)) <= 8 && random.nextInt(3) == 0;
            float width = mercy ? 1.4F : switch (kind) {
                case TEAR -> random.nextFloat(1.7F, 2.7F);
                case GASH -> random.nextFloat(1.3F, 2.2F);
                default -> random.nextFloat(1.5F, 3.2F);
            };
            int span = Mth.ceil(width);
            if (!hasContinuousSurface(level, block, face, span)) continue;
            var pos = Vec3.atCenterOf(block).add(Vec3.atLowerCornerOf(face.getNormal()).scale(.512));
            if (span % 2 == 0) pos = pos.subtract(Vec3.atLowerCornerOf(tangent(face).getNormal()).scale(.5));
            if (trail && pos.distanceToSqr(start.add(0, -1, 0)) > 12.25) continue;
            boolean occupied = false;
            for (var mark : marks) if (mark.pos.distanceToSqr(pos) < 1.6) { occupied = true; break; }
            if (occupied) continue;
            int life = switch (kind) {
                case TEAR -> random.nextInt(1050, 2351);
                case DIGITS -> random.nextInt(1100, 2801);
                default -> random.nextInt(3500, 6501);
            };
            marks.add(new Mark(mercy ? Kind.MERCY : kind, pos, block, face, span, width, random.nextInt(100), now, life));
            if (kind == Kind.TEAR && pos.distanceToSqr(mc.player.position()) <= 64 && now - lastTearSoundMs >= 3500) {
                lastTearSoundMs = now;
                level.playLocalSound(pos.x, pos.y, pos.z,
                        org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds.GLITCH_NOISE,
                        net.minecraft.sounds.SoundSource.PLAYERS, .18F, .92F + random.nextFloat() * .25F, false);
            }
            return;
        }
    }

    static void render(WorldRenderContext context) {
        if (!CharaClientConfig.enabled() || marks.isEmpty() && ghosts.isEmpty()) return;
        var mc = Minecraft.getInstance();
        var poses = context.matrixStack();
        if (mc.level == null || mc.player == null || poses == null) return;
        var camera = context.camera();
        long now = Util.getMillis();
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        poses.pushPose();
        try {
            var eye = camera.getPosition();
            poses.translate(-eye.x, -eye.y, -eye.z);
            var prepared = new ArrayList<Prepared>(marks.size());
            var textures = EnumSet.noneOf(CharaSprite.class);
            boolean hasGeometry = false;
            for (var mark : marks) {
                long age = now - mark.born;
                if (age >= mark.life) continue;
                poses.pushPose();
                var p = mark.pos;
                poses.translate(p.x, p.y, p.z);
                if (mark.face == null) poses.mulPose(camera.rotation());
                else if (mark.face == Direction.UP) poses.mulPose(Axis.XP.rotationDegrees(-90));
                else poses.mulPose(Axis.YP.rotationDegrees(-mark.face.toYRot()));
                if (CharaClientConfig.full() && (CharaEffects.renderedWorldFrame() + mark.variant) % 47 == 0)
                    poses.translate(.04, 0, 0);
                if (mark.kind == Kind.GASH)
                    poses.mulPose(Axis.ZP.rotationDegrees(mark.variant % 2 == 0 ? 26 : -26));
                if (mark.kind == Kind.AIR) {
                    poses.translate(0, age / (float) mark.life * .16, 0);
                    poses.scale(mark.width, mark.width, mark.width);
                }
                var matrix = new Matrix4f(poses.last().pose());
                Matrix4f accent = mark.kind == Kind.GASH ? new Matrix4f(matrix).rotateZ((float) (Math.PI / 2))
                        : mark.kind == Kind.AIR && mark.variant == 2 ? new Matrix4f(matrix).translate(.04F, 0, 0) : matrix;
                prepared.add(new Prepared(mark, matrix, accent, age));
                switch (mark.kind) {
                    case DIGITS, GASH -> {
                        textures.add(mark.kind == Kind.DIGITS ? DMG_NUM : SLICE);
                        hasGeometry = true;
                    }
                    case TEAR -> textures.add(REALITY_TEARS);
                    case MERCY -> textures.add(MERCY_ETCH);
                    case AIR -> {
                        if (mark.variant == 0) textures.add(DMG_NUM);
                        else hasGeometry = true;
                    }
                }
                poses.popPose();
            }
            var ownerId = CharaGenocideHud.owner();
            var owner = ownerId == null ? null : mc.level.getPlayerByUUID(ownerId);
            boolean drawGhosts = !ghosts.isEmpty() && visible(mc, owner)
                    && !(owner == mc.player && mc.options.getCameraType().isFirstPerson());
            boolean hasTears = textures.contains(REALITY_TEARS);
            textures.removeIf(texture -> !texture.ensureReady());
            boolean fallbackTears = hasTears && !textures.contains(REALITY_TEARS);
            // 纯色批次排在贴图前，需提前确定裂痕是否降级。
            for (var texture : BATCH_TEXTURES) {
                if (texture == null ? !hasGeometry && !drawGhosts && !fallbackTears : !textures.contains(texture)) continue;
                RenderSystem.setShader(texture == null ? GameRenderer::getPositionColorShader : GameRenderer::getPositionTexColorShader);
                if (texture != null) RenderSystem.setShaderTexture(0, texture.texture);
                var batch = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                        texture == null ? DefaultVertexFormat.POSITION_COLOR : DefaultVertexFormat.POSITION_TEX_COLOR);
                for (var mark : prepared) draw(batch, texture, mark, fallbackTears);
                if (texture == null && drawGhosts) {
                    for (var ghost : ghosts) humanoid(poses, batch, ghost, now);
                }
                var mesh = batch.build();
                if (mesh != null) BufferUploader.drawWithShader(mesh);
            }
        } finally {
            poses.popPose();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }
    }

    private static int tint(int rgb, float alpha) {
        return (Math.clamp(Math.round(alpha * 255), 0, 255) << 24) | rgb;
    }

    private static void draw(BufferBuilder batch, CharaSprite texture, Prepared prepared, boolean fallbackTears) {
        var mark = prepared.mark;
        long age = prepared.age;
        float t = age / (float) mark.life;
        float opacity = CharaClientConfig.full() ? 1 : .65F;
        float fade = opacity * Math.min(1, (1 - t) * 5);
        float width = mark.width;
        int variant = mark.variant;
        var m = prepared.matrix;
        switch (mark.kind) {
            case DIGITS -> {
                int count = variant % 3 == 0 && width >= 2.1F ? 5 + variant % 2 : 2 + variant % 3;
                for (int i = 0; i < count; i++) {
                    float x = (i - (count - 1) * .5F) * ((width - .55F) / (count - 1)) + .08F * (t - .5F);
                    float y = .035F * (i % 2) + .02F * (float) Math.sin(6 * t + i);
                    if (i < 2) sprite(batch, texture, m, DMG_NUM, x - .047F, y + .017F, .32F, .34F, tint(0xFFD4DD, .36F * fade), 0);
                    sprite(batch, texture, m, DMG_NUM, x, y, .32F, .34F, tint(0xFF1737, fade), 0);
                }
                diamond(batch, texture, m, .18F * (2 * t - 1), width - .1F, .015F, tint(0xFF3047, fade));
            }
            case TEAR -> {
                float open = Math.min(1, Math.min(age / 70F, (mark.life - age) / 80F));
                if (texture == null && fallbackTears) {
                    diamond(batch, null, m, 0, width, .18F * open, tint(0x10000A, fade));
                    diamond(batch, null, new Matrix4f(m).rotateZ(.32F), 0, width * .76F, .07F * open, tint(0xFF0020, fade));
                } else {
                    sprite(batch, texture, m, REALITY_TEARS, 0, 0, width, Mth.clamp(width / 4, .42F, .66F) * open,
                            tint(0xFFFFFF, opacity), variant < 65 ? 0 : .5F);
                }
            }
            case MERCY -> sprite(batch, texture, m, MERCY_ETCH, 0, 0, width, .55F, tint(0xFFFFFF, .72F * opacity * (1 - t)), 0);
            case GASH -> {
                float alpha = opacity * (1 - t * t);
                sprite(batch, texture, prepared.accent, SLICE, 0, 0, .35F, width, tint(0xFF1030, alpha), 0);
                diamond(batch, texture, m, 0, width, .16F, tint(0x10000A, alpha));
                diamond(batch, texture, m, 0, width * .96F, .066F, tint(0xFF0020, alpha));
                diamond(batch, texture, m, 0, width * .8F, .016F, tint(0xFFE8EC, alpha));
            }
            case AIR -> {
                int red = tint(0xFF1431, fade);
                if (variant == 0) sprite(batch, texture, m, DMG_NUM, 0, 0, 1, 1, red, 0);
                else if (variant == 1) brokenHeart(batch, texture, m, red);
                else if (variant == 2) {
                    smile(batch, texture, prepared.accent, red);
                    smile(batch, texture, m, tint(0xFFFFECEF, fade));
                } else {
                    diamond(batch, texture, m, 0, 2.4F, .12F, red);
                    diamond(batch, texture, m, .08F, 1.6F, .04F, tint(0xFFF0F0, fade));
                }
            }
        }
    }

    private static void sprite(BufferBuilder b, CharaSprite texture, Matrix4f m, CharaSprite sprite, float x, float y, float w, float h, int color, float v) {
        if (texture != sprite) return;
        float u = sprite == DMG_NUM ? .9F : sprite == SLICE ? .5F : 0;
        float right = u + 1F / sprite.frames;
        float bottom = v + (sprite == REALITY_TEARS ? .5F : 1);
        b.addVertex(m, x-w/2, y+h/2, 0).setUv(u, v).setColor(color);
        b.addVertex(m, x-w/2, y-h/2, 0).setUv(u, bottom).setColor(color);
        b.addVertex(m, x+w/2, y-h/2, 0).setUv(right, bottom).setColor(color);
        b.addVertex(m, x+w/2, y+h/2, 0).setUv(right, v).setColor(color);
    }

    private static void diamond(BufferBuilder b, CharaSprite texture, Matrix4f m, float y, float w, float h, int color) {
        float x = 0;
        if (texture != null) return;
        b.addVertex(m, x-w/2, y, 0).setColor(color);
        b.addVertex(m, x, y+h/2, 0).setColor(color);
        b.addVertex(m, x+w/2, y, 0).setColor(color);
        b.addVertex(m, x, y-h/2, 0).setColor(color);
    }

    private static void smile(BufferBuilder b, CharaSprite texture, Matrix4f m, int red) {
        if (texture != null) return;
        for (int row = -3; row <= 3; row++) {
            float x = Math.abs(row) == 3 ? .22F : Math.abs(row) == 2 ? .34F : .46F;
            float y = row * .12F;
            b.addVertex(m,x,y,0).setColor(red);
            b.addVertex(m,x+.12F,y,0).setColor(red);
            b.addVertex(m,x+.12F,y+.12F,0).setColor(red);
            b.addVertex(m,x,y+.12F,0).setColor(red);
            if (Math.abs(row) == 1) {
                b.addVertex(m,-.5F,y,0).setColor(red);
                b.addVertex(m,.08F,y,0).setColor(red);
                b.addVertex(m,.08F,y+.12F,0).setColor(red);
                b.addVertex(m,-.5F,y+.12F,0).setColor(red);
            }
        }
    }

    private static void brokenHeart(BufferBuilder b, CharaSprite texture, Matrix4f m, int color) {
        if (texture != null) return;
        for (int y = 0; y < BROKEN_HEART.length; y++) for (int x = 0; x < 8; x++) {
            if (BROKEN_HEART[y].charAt(x) != '1') continue;
            float left = (x - 4) * .125F, top = (3.5F - y) * .125F;
            b.addVertex(m, left, top, 0).setColor(color);
            b.addVertex(m, left, top - .125F, 0).setColor(color);
            b.addVertex(m, left + .125F, top - .125F, 0).setColor(color);
            b.addVertex(m, left + .125F, top, 0).setColor(color);
        }
    }

    private static void humanoid(PoseStack poses, BufferBuilder b, Ghost g, long now) {
        float alpha = (1 - (now - g.born) / 450F) * (CharaClientConfig.full() ? .32F : .16F);
        if (alpha <= 0) return;
        poses.pushPose();
        poses.translate(g.pos.x, g.pos.y, g.pos.z);
        poses.mulPose(Axis.YP.rotationDegrees(-g.yaw));
        if (g.crouch) poses.scale(1, .84F, 1);
        var m = poses.last().pose();
        prism(b, m, 0, 1.56F, g.crouch ? .19F : 0, .46F, .46F, .46F, alpha);
        prism(b, m, 0, 1, g.crouch ? .09F : 0, .46F, .66F, .24F, alpha);
        for (int side = -1; side <= 1; side += 2) {
            prism(b, m, side * .35F, 1, side * .1F, .21F, .66F, .22F, alpha);
            prism(b, m, side * .12F, .34F, -side * .1F, .21F, .68F, .22F, alpha);
        }
        poses.popPose();
    }

    static void prism(BufferBuilder b, Matrix4f m, float x, float y, float z,
                              float w, float h, float depth, float alpha) {
        cuboid(b, m, x, y, z, w, h, depth, tint(0xFF122C, alpha), tint(0xFFE8EC, alpha * 1.4F));
        int core = tint(0xFFE8EC, alpha * .6F);
        cuboid(b, m, x, y, z, w * .58F, h * .86F, depth * .58F, core, core);
    }

    private static void cuboid(BufferBuilder b, Matrix4f m, float x, float y, float z,
                               float w, float h, float depth, int red, int rim) {
        float l = x-w/2, r = x+w/2, low = y-h/2, high = y+h/2;
        float front = z+depth/2, back = z-depth/2;
        for (int i = 0; i < 2; i++) {
            float u = i == 0 ? l : r, v = i == 0 ? low : high, d = i == 0 ? front : back;
            b.addVertex(m,l,low,d).setColor(red);
            b.addVertex(m,r,low,d).setColor(red);
            b.addVertex(m,r,high,d).setColor(red);
            b.addVertex(m,l,high,d).setColor(red);
            b.addVertex(m,u,low,front).setColor(red);
            b.addVertex(m,u,low,back).setColor(red);
            b.addVertex(m,u,high,back).setColor(red);
            b.addVertex(m,u,high,front).setColor(red);
            b.addVertex(m,l,v,front).setColor(red);
            b.addVertex(m,r,v,front).setColor(red);
            b.addVertex(m,r,v,back).setColor(red);
            b.addVertex(m,l,v,back).setColor(red);
            b.addVertex(m,l,high,d).setColor(rim);
            b.addVertex(m,r,high,d).setColor(rim);
            b.addVertex(m,r,high-.018F,d).setColor(rim);
            b.addVertex(m,l,high-.018F,d).setColor(rim);
        }
    }
}
