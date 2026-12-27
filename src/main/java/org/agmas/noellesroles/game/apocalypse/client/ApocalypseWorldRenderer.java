package org.agmas.noellesroles.game.apocalypse.client;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.wifi.starrailexpress.client.SREClient;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import org.agmas.noellesroles.game.apocalypse.DualityCombat;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import org.agmas.noellesroles.game.apocalypse.HookPhase;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ApocalypseWorldRenderer {
    enum Kind { AWAKENING, SLASH, PULSE, DEVOUR, DIGEST, REAP, RAGE, SOULBURN,
        MOURNING, PRESSURE, WAVE, REVIVE, BREAK, SANCTUARY, SOUL_RING, TRACER, SHATTER, JUDGE_EXECUTE, GAVEL, CHAIN_BOLT, CHAIN_BIND,
        WARRANT_DONE, CONTEMPT,
        TRUMPET_WAVE, SILENCE_DOME, VOW_ASCEND, ASHES_ECLIPSE, SACRIFICE_BOLT, DAWN_PILLAR, DAWN_DOMINION }

    private static final int WHITE = 0xFFF7FDFF;
    private static final int GOLD = 0xFFFFCC68;
    private static final int VOID = 0xFF482078;
    private static final int SEGMENTS = 40;

    static final RenderType DARK_SOLID = RenderType.create("apocalypse_dark_iron", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 16_384, false, false, RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setOutputState(RenderStateShard.WEATHER_TARGET)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .createCompositeState(false));

    // Reuse lightning's additive blend and keep depth testing without writing depth into other translucent effects.
    static final RenderType GLOW = RenderType.create("apocalypse_glow", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 16_384, false, false, RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                    .setOutputState(RenderStateShard.WEATHER_TARGET)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .createCompositeState(false));

    // AFTER_TRANSLUCENT runs after the shared world consumers have been flushed.
    private static final MultiBufferSource.BufferSource BUFFER = MultiBufferSource.immediate(new ByteBufferBuilder(65_536));

    private static final List<Effect> effects = new ArrayList<>();
    private static final Map<Vec3, Zone> mists = new HashMap<>();
    private static final Map<Integer, Zone> famineAuras = new HashMap<>();
    private record ScorchDecal(Vec3 at, Vec3 normal, long start, boolean preview, boolean glass) {}
    private static final List<ScorchDecal> decals = new ArrayList<>();
    private static ClientLevel world;

    static void scorch(ClientLevel level, Vec3 at, Vec3 normal, boolean glass) {
        useLevel(level);
        if (decals.size()>=24) decals.removeFirst();
        decals.add(new ScorchDecal(at,normal,level.getGameTime(),DualityHud.previewing(),glass));
    }

    private ApocalypseWorldRenderer() { }

    static void register() {
        WorldRenderEvents.AFTER_TRANSLUCENT.register(ApocalypseWorldRenderer::render);
    }

    static void useLevel(ClientLevel level) {
        if (world == level) return;
        hooks.clear();
        decals.clear();
        effects.clear();
        mists.clear();
        famineAuras.clear();
        sanctuaries.clear();
        ApocalypseRifts.clear();
        world = level;
    }

    // 服务端冻结世界时仍按演出时钟推进，避免校时包把圣阵退回到破印前。
    private static boolean seventh(Kind kind) {
        return kind == Kind.DAWN_DOMINION || kind == Kind.DAWN_PILLAR || kind == Kind.SACRIFICE_BOLT
                || kind == Kind.SILENCE_DOME || kind == Kind.VOW_ASCEND || kind == Kind.ASHES_ECLIPSE;
    }

    private static boolean protectedDome(Kind kind) {
        return kind == Kind.DAWN_DOMINION || kind == Kind.SILENCE_DOME || kind == Kind.ASHES_ECLIPSE;
    }

    private static float elapsed(Effect e, long ticks, float partial, long millis) {
        return seventh(e.kind) ? (millis - e.start) / 50f : ticks-e.start+partial;
    }

    private static final List<Vec3> sanctuaries = new ArrayList<>();

    static boolean isInsideSanctuary(Vec3 pos) {
        double radius = DualityHud.radius();
        double r2 = radius * radius;
        for (Vec3 center : sanctuaries) {
            double dx = pos.x - center.x, dz = pos.z - center.z, dy = pos.y - center.y;
            if (dx * dx + dz * dz <= r2 && dy >= -2.0 && dy <= 6.5) return true;
        }
        return false;
    }

    static void tick(ClientLevel level) {
        sanctuaries.clear();
        long time = level.getGameTime();
        long millis = net.minecraft.Util.getMillis();
        decals.removeIf(d -> time-d.start>=100);
        hooks.values().removeIf(hook -> time >= hook.start + hook.duration);
        for (HookVisual hook : hooks.values()) ApocalypseParticles.tickHook(level, hook, time - hook.start);
        if (DualityHud.paused() || SeventhSealVoteHud.silentVote()) effects.replaceAll(e ->
                e.knight < 4 || seventh(e.kind) ? e :
                new Effect(e.kind,e.origin,e.start+1,e.duration,e.knight,e.angleOrRadius,e.entityId,e.target,e.preview));
        if (SeventhSealVoteHud.ashes()) for (var e : effects) {
            if (e.kind==Kind.SACRIFICE_BOLT && elapsed(e, time, 0, millis)<22) ApocalypseParticles.smoke(e.origin);
        }
        effects.removeIf(effect -> elapsed(effect, time, 0, millis) >= effect.duration());
        for (Effect e : effects)
            if (e.kind == Kind.SANCTUARY && e.preview == DualityHud.previewing()) sanctuaries.add(e.origin);
        ApocalypseRifts.tick(level);
        mists.values().removeIf(zone -> time >= zone.until());
        famineAuras.values().removeIf(zone -> time >= zone.until());
    }

    static void add(ClientLevel level, Kind kind, Vec3 origin, int duration,
                    int knight, float angleOrRadius, int entityId, Vec3 target) {
        useLevel(level);
        reserveEffect();
        effects.add(new Effect(kind, origin, seventh(kind) ? net.minecraft.Util.getMillis() : level.getGameTime(), Math.max(1, duration),
                knight, angleOrRadius, entityId, target, DualityHud.previewing()));
    }

    static void clearPreview() {
        ApocalypseRifts.clearPreview();
        effects.removeIf(Effect::preview);
        decals.removeIf(ScorchDecal::preview);
    }

    private static void reserveEffect() {
        if (effects.size() + hooks.size() + mists.size() + famineAuras.size() < 48) return;
        for (int i = 0; i < effects.size(); i++) {
            if (!protectedDome(effects.get(i).kind)) {
                effects.remove(i);
                return;
            }
        }
        if (!mists.isEmpty()) mists.remove(mists.keySet().iterator().next());
        else if (!famineAuras.isEmpty()) famineAuras.remove(famineAuras.keySet().iterator().next());
        else if (!hooks.isEmpty()) hooks.remove(hooks.keySet().iterator().next());
    }

    static void mist(ClientLevel level, Vec3 origin, int duration, float radius) {
        useLevel(level);
        if (duration > 0 && !mists.containsKey(origin)) reserveEffect();
        if (duration > 0) mists.put(origin, new Zone(level.getGameTime() + duration, radius));
        else mists.remove(origin);
    }

    static void famineAura(ClientLevel level, int entityId, int duration, float radius) {
        useLevel(level);
        if (duration > 0 && !famineAuras.containsKey(entityId)) reserveEffect();
        if (duration > 0) famineAuras.put(entityId, new Zone(level.getGameTime() + duration, radius));
        else famineAuras.remove(entityId);
    }

    private static void render(WorldRenderContext context) {
        if (world == null || world != context.world() || context.matrixStack() == null
                || !DualityHud.previewing() && !SeventhSealVoteHud.cinematic() && (SREClient.gameComponent == null || !SREClient.gameComponent.isRunning())
                || ApocalypseParticles.ashenBodies.isEmpty() && decals.isEmpty() && hooks.isEmpty() && effects.isEmpty() && mists.isEmpty() && famineAuras.isEmpty() && !ApocalypseRifts.hasRifts()) return;
        Vec3 camera = context.camera().getPosition();
        PoseStack matrices = context.matrixStack();
        float partial = context.tickCounter().getGameTimeDeltaPartialTick(false);
        long ticks = world.getGameTime();
        long millis = net.minecraft.Util.getMillis();
        float rotation = (ticks % 4800 + partial) * (Mth.TWO_PI / 120F);
        renderHooks(matrices, camera, partial, DARK_SOLID);
        darkChains(matrices, camera, ticks, partial);
        ashenScars(context, new Mesh(matrices.last(), BUFFER.getBuffer(DARK_SOLID)), camera, rotation, false);
        renderEffects(new Mesh(matrices.last(), BUFFER.getBuffer(DARK_SOLID)), matrices, camera, ticks, partial, millis, false);
        if (!decals.isEmpty()) {
            Mesh dark = new Mesh(matrices.last(),BUFFER.getBuffer(DARK_SOLID));
            for (var d : decals) {
                Vec3 center = d.at.subtract(camera);
                Vec3 u = d.normal.cross(Math.abs(d.normal.y)>.9 ? new Vec3(1,0,0) : UP);
                Vec3 v = d.normal.cross(u);
                float life = (ticks+partial-d.start)/100f;
                float fade = Math.min(1,4*(1-life)), heat = (1-life)*(1-life);
                if (d.glass) {
                    glassImpact(dark, center, u, v, fade, heat);
                    continue;
                }
                for (int i=0;i<16;i++) {
                    float a=i*Mth.PI/8, b=a+Mth.PI/8;
                    Vec3 dir=u.scale(Mth.cos(a)).add(v.scale(Mth.sin(a)));
                    Vec3 next=u.scale(Mth.cos(b)).add(v.scale(Mth.sin(b)));
                    Vec3 p=center.add(dir.scale(.12)), q=center.add(next.scale(.12));
                    dark.quad(center,center,p,q,0x09050A,0x231C23,fade,.88f*fade);
                    Vec3 hot=center.add(d.normal.scale(.002));
                    dark.quad(hot,hot,p,q,0xFF8733,RED,heat,0);
                    if (i%2==0) {
                        Vec3 tip=center.add(dir.scale(.22+.06*Mth.sin(i*31)));
                        dark.quad(p,p.add(next.scale(.023)),tip,tip,BLUE,BLUE,heat,0);
                    }
                }
            }
        }
        if (ApocalypseRifts.hasRifts()) ApocalypseRifts.render(
                new Mesh(matrices.last(), BUFFER.getBuffer(DARK_SOLID)), camera, context.frustum(), ticks, partial, false);
        BUFFER.endBatch(DARK_SOLID);
        renderHooks(matrices, camera, partial, GLOW);
        var vertices = BUFFER.getBuffer(GLOW);
        var mesh = new Mesh(matrices.last(), vertices);
        ashenScars(context, mesh, camera, rotation, true);
        ApocalypseRifts.render(mesh, camera, context.frustum(), ticks, partial, true);
        renderEffects(mesh, matrices, camera, ticks, partial, millis, true);
        for (var entry : mists.entrySet()) {
            Vec3 origin = entry.getKey();
            Zone zone = entry.getValue();
            if (origin.distanceToSqr(camera) > 80 * 80 || zone.until() <= ticks) continue;
            matrices.pushPose();
            moveToCamera(matrices, origin, camera);
            mesh.pose = matrices.last();
            mist(mesh, zone.radius(), rotation, Mth.clamp((zone.until() - ticks - partial) / 4F, 0F, 1F));
            matrices.popPose();
        }
        for (var entry : famineAuras.entrySet()) {
            Vec3 origin = follow(entry.getKey(), partial, null);
            Zone zone = entry.getValue();
            if (origin == null || origin.distanceToSqr(camera) > 80 * 80 || zone.until() <= ticks) continue;
            matrices.pushPose();
            moveToCamera(matrices, origin, camera);
            mesh.pose = matrices.last();
            float radius = zone.radius();
            float fade = Mth.clamp((zone.until() - ticks - partial) / 9F, 0F, 1F);
            mesh.ring(Vec3.ZERO, radius, 0.075, 0.055, 0F, SEGMENTS, theme(2), 0.26F * fade);
            orbitMarks(mesh, radius - 0.12F, 0.08, -rotation, 16, theme(2), 0.50F * fade);
            matrices.popPose();
        }
        BUFFER.endBatch(GLOW);
    }

    private static void ashenScars(WorldRenderContext context, Mesh mesh, Vec3 camera, float turn, boolean light) {
        for (var body : ApocalypseParticles.ashenBodies) {
            if (body.isRemoved() || body.distanceToSqr(camera) > 36 * 36
                    || context.frustum() != null && !context.frustum().isVisible(body.getBoundingBox().inflate(1))) continue;
            Vec3 center = DualityCombat.corpseVisualCenter(body).subtract(camera);
            center = new Vec3(center.x, body.getY() - camera.y + .014, center.z);
            Vec3 axis = Vec3.directionFromRotation(0, body.yBodyRot).scale(body.getScale());
            Vec3 side = axis.cross(UP).scale(.62);
            float pulse = .44f + .19f * Mth.sin(turn * 2 + body.getId());
            Vec3 last = null;
            for (int index = 0; index <= 32; index++) {
                float angle = index * Mth.TWO_PI / 32;
                double roughness = 1.11 + .09 * Mth.sin(angle * 7) + .06 * Mth.cos(angle * 11);
                Vec3 edge = center.add(radial(axis, side, angle).scale(roughness));
                if (!light && last != null) {
                    Vec3 inner = center.lerp(last, .64), next = center.lerp(edge, .64);
                    mesh.quad(center, center, inner, next, 0x0D0908, 0x211714, .83f, .66f);
                    mesh.quad(inner, next, edge, last, 0x211714, 0x41332B, .66f, 0);
                } else if (light && index % 3 == 1) {
                    Vec3 root = center.lerp(edge, .39);
                    Vec3 kink = center.lerp(edge, .66).add(side.scale(.12 * Mth.sin(index * 7)));
                    mesh.flatLine(root, kink, .016, 0xC83712, pulse);
                    mesh.flatLine(kink, center.lerp(edge, .91), .009, 0xFF662B, pulse * .76f);
                }
                last = edge;
            }
        }
    }

    private static void renderEffects(Mesh mesh, PoseStack matrices, Vec3 camera, long ticks, float partial, long millis, boolean light) {
        for (Effect effect : effects) {
            boolean layered = switch (effect.kind) {
                case SILENCE_DOME, ASHES_ECLIPSE, PRESSURE, JUDGE_EXECUTE, GAVEL, CHAIN_BOLT, CHAIN_BIND, WARRANT_DONE, CONTEMPT -> true;
                default -> false;
            };
            if (!light && !layered) continue;
            float age = elapsed(effect, ticks, partial, millis);
            if (age < 0 || age >= effect.duration()) continue;
            Vec3 origin = follows(effect.kind()) || effect.kind == Kind.AWAKENING && effect.knight == 4
                    ? follow(effect.entityId(), partial, effect.origin()) : effect.origin();
            double maxDist = protectedDome(effect.kind()) ? 160 * 160 : 96 * 96;
            if (origin.distanceToSqr(camera) > maxDist) continue;
            matrices.pushPose();
            try {
                moveToCamera(matrices, origin, camera);
                mesh.pose = matrices.last();
                float life = age / effect.duration();
                int color = theme(effect.knight());
                if (layered) {
                Vec3 relative = camera.subtract(origin);
                float fade = Math.min(1, (effect.duration - age) / (protectedDome(effect.kind) ? 12f : 6f));
                switch (effect.kind) {
                    case SILENCE_DOME -> silenceDome(mesh, relative, age, fade, light);
                    case ASHES_ECLIPSE -> ashesEclipse(mesh, relative, age, fade, light);
                    default -> judgement(mesh, effect, relative, age, life, partial, fade, light);
                }
            } else if (effect.knight() >= 4) dual(mesh, effect, camera.subtract(origin), age, life, partial);
                else switch (effect.kind()) {
                    case AWAKENING -> awakening(mesh, effect.knight(), color, age, life);
                    case SLASH -> slash(mesh, effect, color, life);
                    case PULSE -> pulse(mesh, effect.angleOrRadius(), color, life);
                    case DEVOUR -> devour(mesh, effect.angleOrRadius(), color, age, life);
                    case DIGEST -> digest(mesh, color, life);
                    case REAP -> reap(mesh, follow(effect.entityId(), partial, effect.target()).subtract(origin),
                            camera.subtract(origin), color, life);
                    case RAGE -> rage(mesh, color, age, life);
                    case SOULBURN -> soulburn(mesh, color, age, life);
                }
            } finally {
                matrices.popPose();
            }
        }
    }

    private static Vec3 follow(int id, float partial, Vec3 fallback) {
        Entity entity = id < 0 ? null : world.getEntity(id);
        return entity != null && entity.isAlive() && !entity.isSpectator() ? entity.getPosition(partial) : fallback;
    }

    private static void moveToCamera(PoseStack matrices, Vec3 origin, Vec3 camera) {
        matrices.translate(origin.x - camera.x, origin.y - camera.y, origin.z - camera.z);
    }

    private static void awakening(Mesh mesh, int knight, int color, float age, float life) {
        float expand = 1F - (float) Math.exp(-age * 0.48F);
        float fade = 1F - life;
        double radius = 0.08 + expand * 1.22 * fade;
        double height = 18F * (0.23F + 0.77F * expand);
        mesh.wall(Vec3.ZERO, radius, radius * 0.55, 0.14, height, age * 0.075F, 8, color, 0.28F * fade, 0F);
        mesh.wall(Vec3.ZERO, radius * 0.37, radius * 0.09, 0.12, height, -age * 0.13F, 6,
                WHITE, 0.58F * fade, 0.05F * fade);

        float turn = age * 0.057F;
        for (int i=0;i<54;i++) {
            float f=i/54f, a=turn*3+f*18;
            Vec3 mark=polar(radius*.72,height*f,a);
            mesh.ring(mark,.09,.035,0,a,4,i%4==0 ? WHITE : color,fade);
            mesh.flatLine(mark,polar(radius*.72,height*(i+1)/54,a+1f/3),.021,color,.64f*fade);
        }
        for (int i=0;i<2;i++) {
            float wave=Mth.clamp((age-3*i)/15f,0,1);
            if (wave>0 && wave<1) mesh.ring(Vec3.ZERO,5*wave,.12,.06,turn,64,i==0 ? color : WHITE,1-wave);
        }
        double sealRadius = 1.25 + 1.35 * expand;
        mesh.ring(Vec3.ZERO, sealRadius, 0.09, 0.09, turn, SEGMENTS, color, 0.85F * fade);
        mesh.ring(Vec3.ZERO, sealRadius * 0.83, 0.045, 0.12, -turn, 24, color, 0.56F * fade);
        orbitMarks(mesh, sealRadius * 0.90, 0.14, turn, 12, WHITE, 0.62F * fade);
        float runeAlpha = 0.77F * fade;
        switch (knight) {
            case 0 -> {
                mesh.ring(Vec3.ZERO, sealRadius * 0.80, 0.05, 0.15, turn, 3, color, runeAlpha);
                mesh.ring(Vec3.ZERO, sealRadius * 0.80, 0.05, 0.15, turn + Mth.PI, 3, color, runeAlpha);
            }
            case 1 -> {
                mesh.ring(Vec3.ZERO, sealRadius * 0.78, 0.065, 0.15, turn, 8, GOLD, runeAlpha);
                for (int i = 0; i < 8; i++) {
                    float a = turn + i * Mth.TWO_PI / 8;
                    mesh.flatLine(polar(sealRadius * 0.34, 0.16, a), polar(sealRadius * 0.78, 0.16, a),
                            0.035, color, runeAlpha * 0.70F);
                }
            }
            case 2 -> {
                for (int i = 0; i < 3; i++) {
                    mesh.ring(Vec3.ZERO, sealRadius * (0.30 + i * 0.17), 0.06, 0.15 + i * 0.03,
                            turn * (i + 1), 9 + i * 3, color, runeAlpha);
                }
            }
            case 3 -> {
                mesh.ring(Vec3.ZERO, sealRadius * 0.8, 0.065, 0.15, -turn, 4, WHITE, runeAlpha);
                mesh.ring(Vec3.ZERO, sealRadius * 0.55, 0.045, 0.19, turn, 4, color, runeAlpha);
            }
        }
        if (age < 24F) {
            float wave = age / 24F;
            double reach = 0.35 + 8.2 * (1.0 - (1.0 - wave) * (1.0 - wave));
            mesh.ring(Vec3.ZERO, reach, 0.18, 0.11, 0F, SEGMENTS, WHITE, 0.66F * (1F - wave));
            mesh.wall(Vec3.ZERO, reach, reach + 0.24, 0.12, 0.7 * (1F - wave), 0F, SEGMENTS,
                    color, 0.45F * (1F - wave), 0F);
        }
    }

    private static void slash(Mesh mesh, Effect effect, int color, float life) {
        boolean red = effect.knight() == 1;
        float facing = (effect.angleOrRadius() + 90F) * Mth.DEG_TO_RAD;
        float fade = (1F - life) * (1F - life);
        float halfArc = 80F * Mth.DEG_TO_RAD;
        boolean pale = effect.knight() == 3;
        double reach = pale ? 2.55 + life * 1.95 : 1.95 + life * 1.65;
        double slope = red ? -0.73 : 0.12;
        for (int i = 0; i < 24; i++) {
            float a = i / 24F;
            float b = (i + 1) / 24F;
            slashSegment(mesh, facing, halfArc, slope, reach, life, a, b, color, fade, 0.62, 0);
            slashSegment(mesh, facing, halfArc, slope, reach - 0.10, life, a, b,
                    red ? GOLD : WHITE, fade * (pale ? 0.96F : 0.78F), pale ? 0.26 : 0.19, 0.03);
            if (!red) {
                slashSegment(mesh, facing - 0.16F, halfArc, slope, reach - 0.29, life, a, b, color,
                        fade * 0.47F, 0.18, 0.22 + life * 0.72);
            }
        }
        if (effect.target() != null) {
            Vec3 hit = effect.target().add(0, 0.82, 0);
            for (int i = 0; i < 10; i++) {
                float angle = i * Mth.TWO_PI / 10 + life * 0.7F;
                double radius = 0.35 + life * 1.5;
                Vec3 inner = hit.add(polar(radius, (i % 3 - 1) * life * 0.40, angle));
                Vec3 outer = hit.add(polar(radius + 0.28, 0.06, angle + 0.16F));
                mesh.flatLine(inner, outer, 0.07, GOLD, fade);
            }
        }
    }

    private static void slashSegment(Mesh mesh, float facing, float arc, double slope, double radius, float life,
            float a, float b, int color, float opacity, double width, double lift) {
        float angleA = facing + (2F * a - 1F) * arc;
        float angleB = facing + (2F * b - 1F) * arc;
        double ca = Math.max(0F, Mth.sin(a * Mth.PI));
        double cb = Math.max(0F, Mth.sin(b * Mth.PI));
        double yA = 1.04 + slope * (2F * a - 1F) + life * 0.18 + lift;
        double yB = 1.04 + slope * (2F * b - 1F) + life * 0.18 + lift;
        double ra = radius + ca * 0.32;
        double rb = radius + cb * 0.32;
        mesh.quad(polar(ra - ca * width, yA, angleA), polar(rb - cb * width, yB, angleB),
                polar(rb, yB + cb * width * 0.7, angleB), polar(ra, yA + ca * width * 0.7, angleA),
                WHITE, color, opacity * 0.82F, opacity * 0.14F);
    }

    private static void pulse(Mesh mesh, float radius, int color, float life) {
        double reach = Mth.lerp(1F - (1F - life) * (1F - life), Math.min(0.25F, radius), radius);
        float fade = 1F - life;
        mesh.wall(Vec3.ZERO, reach, reach, 0.08, 1.4, 0F, SEGMENTS, color, 0.69F * fade, 0F);
        mesh.ring(Vec3.ZERO, reach, 0.09, 0.09, 0F, SEGMENTS, color, 0.91F * fade);
        mesh.ring(Vec3.ZERO, reach * 0.87, 0.05, 0.12, 0F, SEGMENTS, WHITE, 0.4F * fade);
    }

    private static void mist(Mesh mesh, float radius, float turn, float opacity) {
        int color = theme(0);
        mesh.ring(Vec3.ZERO, radius, 0.10, 0.055, 0F, SEGMENTS, color, opacity * 0.48F);
        mesh.ring(Vec3.ZERO, radius * 0.96, 0.045, 0.075, turn * 0.6F, 18, color, opacity * 0.38F);
        orbitMarks(mesh, radius * 0.91F, 0.10, turn, 12, color, opacity * 0.57F);
        for (int i = 0; i < 8; i++) {
            float angle = i * Mth.TWO_PI / 8 + turn;
            float peak = 0.64F + 0.25F * Mth.sin(angle * 2F - turn);
            mesh.quad(polar(radius, 0.08, angle), polar(radius, 0.08, angle + 0.27F),
                    polar(radius * 0.95, peak, angle + 0.57F), polar(radius * 0.95, peak, angle + 0.35F),
                    color, color, opacity * 0.23F, 0F);
        }
    }

    private static void devour(Mesh mesh, float radius, int color, float age, float life) {
        float fade = 1F - life;
        double reach = Math.max(0.11, radius * fade * fade);
        for (int arm = 0; arm < 3; arm++) {
            for (int i = 0; i < 18; i++) {
                float a = i / 18F;
                float b = (i + 1) / 18F;
                float angle = arm * Mth.TWO_PI / 3 + age * 0.56F;
                Vec3 start = polar(reach * a, 0.77 + a * 0.42, angle + a * 5.5F);
                Vec3 end = polar(reach * b, 0.77 + b * 0.42, angle + b * 5.5F);
                mesh.quad(start, end, end.add(0, 0.17 + b * 0.25, 0), start.add(0, 0.17 + a * 0.25, 0),
                        color, VOID, 0.72F * fade, 0.18F * fade);
            }
        }
        mesh.wall(Vec3.ZERO, reach * 0.27, reach * 0.16, 0.06, 0.83, age * 0.50F, 10,
                VOID, 0.65F * fade, 0F);
    }

    private static void digest(Mesh mesh, int color, float life) {
        float fade = 1F - life;
        double radius = 0.36 + 4.05 * (1F - fade * fade);
        mesh.wall(Vec3.ZERO, radius * 0.92, radius, 0.13, 0.95 * fade, 0F, SEGMENTS, color, fade * 0.79F, 0F);
        mesh.ring(Vec3.ZERO, radius, 0.12, 0.10, 0F, SEGMENTS, GOLD, 0.86F * fade);
        orbitMarks(mesh, radius * 0.86, 0.26, life * -1.5F, 12, color, fade);
    }

    private static final int IRON = 0x131A22, STEEL = 0x2D424F, CYAN = 0x74F4E6, CORE = 0xF5FFFF;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Map<Integer, HookVisual> hooks = new HashMap<>();

    record HookVisual(HookPhase phase, int caster, int victim, Vec3 launch, Vec3 point, Vec3 direction,
                      float range, float latch, float pull, long start, int duration) {
        Vec3 origin(float partial) {
            Entity entity = world.getEntity(caster);
            if (entity == null) return launch;
            Vec3 look = entity.getViewVector(partial);
            Vec3 right = look.cross(UP).normalize();
            if (right.lengthSqr() < 0.5) right = Vec3.directionFromRotation(0, entity.getYRot()).cross(UP).normalize();
            Minecraft client = Minecraft.getInstance();
            if (entity == client.player && client.options.getCameraType().isFirstPerson()) {
                return entity.getEyePosition(partial).add(right.scale(0.36))
                        .add(right.cross(look).normalize().scale(-0.24)).add(look.scale(0.58));
            }
            return entity.getPosition(partial).add(0, entity.getBbHeight() * 0.62, 0)
                    .add(right.scale(0.42)).add(look.scale(0.45));
        }

        Vec3 tip(float age, float partial, Vec3 origin) {
            return switch (phase) {
                case EXTEND -> {
                    Vec3 head = launch.add(direction.scale(Math.min(range, age * HookPhase.STEP)));
                    // 从武器位起飞，避免首帧钩爪落在第一人称相机内。
                    yield origin.lerp(head, Mth.clamp(age * 2, 0, 1));
                }
                case LATCH_PULL -> {
                    Entity target = world.getEntity(victim);
                    yield target == null ? point : target.getPosition(partial).add(0, target.getBbHeight() * 0.54, 0);
                }
                case RELEASE_HIT -> point;
                case RETRACT_WALL, RETRACT_MISS -> {
                    float delay = phase == HookPhase.RETRACT_MISS ? 2 : 0;
                    float t = Mth.clamp((age - delay) / Math.max(1, duration - delay), 0F, 1F);
                    yield point.add(0, -0.095 * Math.min(delay, age), 0).lerp(origin, t * t * (3 - 2 * t));
                }
            };
        }
    }

    static HookVisual updateHook(Vec3 point, int duration, float[] params) {
        int id = (int) params[0];
        HookPhase phase = HookPhase.values()[(int) params[1]];
        HookVisual prior = hooks.get(id);
        boolean launch = phase == HookPhase.EXTEND;
        HookVisual hook = new HookVisual(phase, (int) params[2], (int) params[3],
                launch || prior == null ? point : prior.launch, point,
                launch ? new Vec3(params[4], params[5], params[6]) : Vec3.ZERO,
                params[7], params[4], params[5], world.getGameTime(), duration);
        if (prior == null) reserveEffect();
        hooks.put(id, hook);
        return hook;
    }

    private static void renderHooks(PoseStack matrices, Vec3 camera, float partial, RenderType layer) {
        if (hooks.isEmpty()) return;
        var vertices = BUFFER.getBuffer(layer);
        for (HookVisual hook : hooks.values()) {
            float age = world.getGameTime() - hook.start + partial;
            if (age < 0 || age >= hook.duration) continue;
            Vec3 origin = hook.origin(partial);
            if (origin.distanceToSqr(camera) > 88 * 88) continue;
            Vec3 end = hook.tip(age, partial, origin).subtract(origin);
            if (end.lengthSqr() < 0.004) continue;
            matrices.pushPose();
            try {
                moveToCamera(matrices, origin, camera);
                new ChainMesh(new Mesh(matrices.last(), vertices), camera.subtract(origin), layer == GLOW)
                        .draw(hook, end, age);
            } finally {
                matrices.popPose();
            }
        }
    }

    private record ChainMesh(Mesh mesh, Vec3 camera, boolean glow) {
        void draw(HookVisual hook, Vec3 end, float age) {
            double length = end.length();
            Vec3 axis = end.normalize();
            Vec3 right = axis.cross(Math.abs(axis.y) > 0.98 ? new Vec3(1, 0, 0) : UP).normalize();
            Vec3 up = right.cross(axis);
            boolean flying = hook.phase == HookPhase.EXTEND;
            boolean caught = hook.phase == HookPhase.LATCH_PULL;
            boolean release = hook.phase == HookPhase.RELEASE_HIT;
            float life = age / Math.max(1, hook.duration);
            float fade = release ? (1 - life) * (1 - life) : 1;
            double reel = caught ? Math.max(0, age - hook.latch) * 1.35 : 0;
            int count = Mth.clamp(Mth.ceil(length / 0.38), 1, 128);
            Vec3 last = Vec3.ZERO;
            for (int i = 1; i <= count; i++) {
                float t = (float) i / count;
                double envelope = Mth.sin(t * Mth.PI) * Math.min(length, 1);
                Vec3 point = end.scale(t);
                if (flying) {
                    double whip = Mth.sin(t * Mth.PI * 2.2F - age * 1.45F) * 0.31 * (1 - life);
                    point = point.add(right.scale(whip * envelope)).add(0, -0.10 * envelope, 0);
                } else if (caught && age < hook.latch) {
                    point = point.add(right.scale(0.018 * envelope * Mth.sin(age * 11)));
                } else if (!caught && !release) {
                    point = point.add(0, -0.48 * envelope * (1 - life), 0);
                }
                if (glow) mesh.beam(last, point, camera, 0.009, CYAN, fade * 0.46F);
                Vec3 along = point.subtract(last);
                double shift = reel - Math.floor(reel);
                Vec3 center = last.lerp(point, 0.5 - shift);
                if (release) center = center.add(up.scale((i % 2 == 0 ? 1 : -1) * life * 0.6));
                double size = Math.min(1, length / 0.38);
                double handScale = i == 1 ? Math.max(0, 1 - 2 * shift) : 1;
                if (handScale > 0) link(center, along, right, i + (int) reel, size * handScale, fade);
                if (i == count && shift > 0.5) {
                    link(last.lerp(point, 1.5 - shift), along, right, i + 1 + (int) reel,
                            size * (2 * shift - 1), fade);
                }
                last = point;
            }
            float spin = flying ? age * 2.9F : 0.45F;
            Vec3 radial = up.scale(Mth.cos(spin)).add(right.scale(Mth.sin(spin)));
            if (camera.distanceToSqr(end) > 0.16) claw(end, axis, radial, fade);
            if (caught || release) {
                double radius = release ? 0.62 + life * 0.83
                        : 0.62 + 0.53 * Math.pow(Math.max(0, 1 - age / Math.max(1, hook.latch)), 3);
                for (int sign = -1; sign <= 1; sign += 2) {
                    shackle(end, sign, radius, release ? life : 0, fade);
                    if (caught && glow) strand(end, right.scale(sign), age);
                }
            }
        }

        void link(Vec3 center, Vec3 tangent, Vec3 side, int index, double scale, float fade) {
            link(center, tangent, side, index, scale, fade, 0);
        }

        void link(Vec3 center, Vec3 tangent, Vec3 side, int index, double scale, float fade, int tint) {
            Vec3 axis = tangent.normalize();
            Vec3 normal = axis.cross(side).normalize();
            Vec3 span = (index & 1) == 0 ? normal.cross(axis) : normal;
            Vec3 half = axis.scale(0.235 * scale);
            Vec3 width = span.scale(0.092 * scale);
            Vec3 a = center.subtract(half).subtract(width), b = center.add(half).subtract(width);
            Vec3 c = center.add(half).add(width), d = center.subtract(half).add(width);
            if (glow) {
                if (tint != 0) {
                    mesh.flare(a, b, camera, .092 * scale, tint, WHITE, .76f * fade);
                    mesh.flare(c, d, camera, .083 * scale, tint, BLUE, .54f * fade);
                    mesh.flare(b, c, camera, .064 * scale, WHITE, tint, .42f * fade);
                    return;
                }
                mesh.beam(a, b, camera, 0.006 * scale, CYAN, 0.42F * fade);
                mesh.beam(c, d, camera, 0.005 * scale, theme(3), 0.36F * fade);
                return;
            }
            if (tint != 0) scale *= 1.48;
            Vec3 depth = axis.cross(span).scale(0.027 * scale);
            Vec3 rim = span.scale(0.029 * scale), cap = axis.scale(0.029 * scale);
            bar(a, b, rim, depth, fade);
            bar(b, c, cap, depth, fade);
            bar(c, d, rim, depth, fade);
            bar(d, a, cap, depth, fade);
        }

        void bar(Vec3 a, Vec3 b, Vec3 width, Vec3 depth, float fade) {
            Vec3 u = width.add(depth), v = width.subtract(depth);
            float alpha = 0.93F * fade;
            mesh.quad(a.add(u), b.add(u), b.add(v), a.add(v), STEEL, IRON, alpha, alpha);
            mesh.quad(a.add(v), b.add(v), b.subtract(u), a.subtract(u), IRON, STEEL, alpha, alpha);
            mesh.quad(a.subtract(u), b.subtract(u), b.subtract(v), a.subtract(v), STEEL, IRON, alpha, alpha);
            mesh.quad(a.subtract(v), b.subtract(v), b.add(u), a.add(u), IRON, STEEL, alpha, alpha);
        }

        void claw(Vec3 tip, Vec3 axis, Vec3 radial, float fade) {
            Vec3 depth = axis.cross(radial).scale(0.042);
            Vec3 base = tip.subtract(axis.scale(0.42));
            Vec3 bend = tip.add(axis.scale(0.27)).add(radial.scale(0.04));
            Vec3 fang = tip.subtract(axis.scale(0.19)).add(radial.scale(0.35));
            Vec3 last = base;
            for (int i = 1; i <= 10; i++) {
                float t = i / 10F;
                Vec3 next = bezier(base, bend, fang, t);
                Vec3 edge = next.subtract(last).cross(depth).normalize().scale(0.09 * (1 - t * t));
                if (glow) {
                    mesh.beam(last.add(edge), next.add(edge), camera, 0.016, CYAN, fade);
                    mesh.beam(last.add(edge), next.add(edge), camera, 0.005, CORE, fade);
                } else bar(last, next, edge, depth.scale(1 - 0.9 * t), fade);
                last = next;
            }
            Vec3 barb = base.add(axis.scale(0.15)).subtract(radial.scale(0.16));
            if (glow) mesh.beam(tip, barb, camera, 0.011, CYAN, fade);
            else bar(tip, barb, radial.scale(0.04), depth, fade);
        }

        void shackle(Vec3 center, int sign, double radius, float scatter, float fade) {
            double angle = Math.toRadians(40 * sign);
            Vec3 slope = new Vec3(0, Math.sin(angle), Math.cos(angle));
            Vec3 normal = new Vec3(0, Math.cos(angle), -Math.sin(angle));
            int count = 16;
            Vec3 last = center.add(radius, 0, 0);
            for (int i = 1; i <= count; i++) {
                float a = i * Mth.TWO_PI / count;
                Vec3 next = center.add(radius * Mth.cos(a), 0, 0).add(slope.scale(radius * Mth.sin(a)));
                Vec3 middle = last.lerp(next, 0.5).add(normal.scale(scatter * (i % 3 - 1) * 0.65));
                link(middle, next.subtract(last), normal, i, radius / 0.97 * (1 - scatter), fade);
                if (glow) mesh.beam(last, next, camera, 0.012, CYAN, 0.72F * fade);
                last = next;
            }
        }

        void strand(Vec3 end, Vec3 side, float age) {
            Vec3 bend = end.scale(0.5).add(side.scale(0.58 + 0.16 * Mth.sin(age))).add(0, 0.65, 0);
            Vec3 last = end;
            for (int i = 1; i <= 20; i++) {
                float t = i / 20F;
                Vec3 point = bezier(end, bend, Vec3.ZERO, t);
                float pulse = 0.32F + 0.17F * Mth.cos(14 * t - age * 1.9F);
                mesh.beam(last, point, camera, 0.018 * Mth.sin(t * Mth.PI),
                        Mth.color(0.455F + 0.505F * t, 0.957F + 0.043F * t, 0.902F + 0.098F * t), pulse);
                last = point;
            }
        }
    }

    private static void soulburn(Mesh mesh, int color, float age, float life) {
        float fade = 1 - life * life;
        mesh.ring(Vec3.ZERO, 1.32, 0.11, 0.045, age * 0.17F, 4, color, fade);
        mesh.ring(Vec3.ZERO, 1.04, 0.06, 0.065, -age * 0.21F, 4, WHITE, fade);
        mesh.ring(Vec3.ZERO, 0.42 + 3.2 * (1 - fade * (1 - life)), 0.14, 0.12, 0, SEGMENTS, WHITE, fade);
        for (int strand = 0; strand < 2; strand++) {
            int tint = strand == 0 ? color : WHITE;
            Vec3 previous = null;
            for (int i = 0; i <= SEGMENTS; i++) {
                float t = i / (float) SEGMENTS;
                float angle = strand * Mth.PI + age * 0.4F + t * Mth.TWO_PI * 1.5F;
                Vec3 point = polar(0.84 - t * 0.48, 0.08 + t * (1.75 + life) + life * 0.5, angle);
                if (previous != null) {
                    mesh.quad(previous, point, point.add(0, 0.23, 0), previous.add(0, 0.23, 0),
                            tint, WHITE, fade * (1 - t), 0F);
                }
                previous = point;
            }
        }
    }

    private static void reap(Mesh mesh, Vec3 to, Vec3 camera, int color, float life) {
        Vec3 start = new Vec3(0, 0.32, 0);
        Vec3 end = to.add(0, 1.02, 0);
        Vec3 control = start.lerp(end, 0.5).add(0, 1.55, 0);
        float head = Math.min(1F, life * 1.52F + 0.12F);
        float tail = Math.max(0F, (life - 0.28F) / 0.72F);
        Vec3 previous = bezier(start, control, end, tail);
        for (int i = 1; i <= 18; i++) {
            float along = i / 18F;
            float amount = Mth.lerp(along, tail, head);
            Vec3 next = bezier(start, control, end, amount);
            Vec3 side = next.subtract(previous).cross(camera.subtract(previous)).normalize();
            double width = (0.05 + 0.16 * Mth.sin(along * Mth.PI)) * (0.8 + 0.2 * Mth.sin(amount * 30F - life * 15F));
            Vec3 offset = side.scale(width);
            float opacity = (1F - life * 0.66F) * Mth.sin(along * Mth.PI);
            mesh.quad(previous.subtract(offset), next.subtract(offset), next, previous, color, WHITE, 0.11F * opacity, 0.93F * opacity);
            mesh.quad(previous, next, next.add(offset), previous.add(offset), WHITE, color, 0.93F * opacity, 0.11F * opacity);
            previous = next;
        }
        if (life > 0.46F) {
            mesh.ring(to, 0.34 + life, 0.11, 0.15 + life * 0.48, 0F, 28, color,
                    Mth.sin((life - 0.46F) / 0.54F * Mth.PI) * 0.95F);
        }
    }

    private static void rage(Mesh mesh, int color, float age, float life) {
        float fade = 1F - life;
        for (int arm = 0; arm < 2; arm++) {
            for (int i = 0; i < 24; i++) {
                float a = i / 24F;
                float b = (i + 1) / 24F;
                float phase = age * 0.30F + arm * Mth.PI;
                double radius = 0.79 + life * 0.35;
                Vec3 start = polar(radius - a * 0.3, 0.11 + a * 1.8, phase + a * 8F);
                Vec3 end = polar(radius - b * 0.3, 0.11 + b * 1.8, phase + b * 8F);
                float tip = Math.max(0F, Mth.sin(b * Mth.PI));
                double height = 0.08 + 0.27 * tip;
                mesh.quad(start, end, end.add(0, height, 0), start.add(0, height, 0), GOLD, color,
                        fade * tip * 0.87F, fade * tip * 0.17F);
            }
        }
        mesh.ring(Vec3.ZERO, 0.82 + life * 0.55, 0.10, 0.11, 0F, 32, color, fade * 0.69F);
    }

    private static void orbitMarks(Mesh mesh, double radius, double height, float turn, int count, int color, float alpha) {
        for (int i = 0; i < count; i++) {
            float angle = turn + i * Mth.TWO_PI / count;
            mesh.flatLine(polar(radius, height, angle), polar(radius + 0.13, height, angle + 0.065F), 0.032, color, alpha);
        }
    }

    private static Vec3 polar(double radius, double y, float angle) {
        return new Vec3(Mth.cos(angle) * radius, y, Mth.sin(angle) * radius);
    }

    private static Vec3 bezier(Vec3 a, Vec3 b, Vec3 c, float t) {
        return a.lerp(b, t).lerp(b.lerp(c, t), t);
    }

    static void cancel(int id, boolean trial) {
        effects.removeIf(e -> e.entityId == id && (trial ? e.kind == Kind.PRESSURE || e.kind == Kind.MOURNING : e.kind == Kind.REVIVE));
    }

    private static boolean follows(Kind kind) {
        return kind == Kind.RAGE || kind == Kind.SOULBURN || kind == Kind.SOUL_RING
                || kind == Kind.CONTEMPT || kind == Kind.CHAIN_BIND || kind == Kind.PRESSURE;
    }

    private static final int SUN = 0xF4C860, CREAM = 0xFFF6E0, RED = 0xC81E32, BLUE = 0x2E7BFF;

    private static void darkChains(PoseStack poses, Vec3 camera, long ticks, float partial) {
        for (var e : effects) {
            if (e.kind != Kind.AWAKENING || e.knight != 5) continue;
            float age = ticks-e.start+partial;
            Vec3 origin = e.origin;
            if (origin.distanceToSqr(camera)>88*88 || age<0 || age>=e.duration) continue;
            poses.pushPose();
            try {
                moveToCamera(poses,origin,camera);
                Mesh m = new Mesh(poses.last(), BUFFER.getBuffer(DARK_SOLID));
                ChainMesh chain = new ChainMesh(m,camera.subtract(origin),false);
                float fade = Math.min(1,(e.duration-age)/6);
                double radius = .68 + 2.36 * Math.exp(-age * .16);
                int count = 2 * Mth.clamp(Mth.ceil(radius * 7), 8, 24);
                for (int index = 0; index < count; index++) {
                    float angle = age * .062f + Mth.TWO_PI * index / count;
                    chain.link(polar(radius, .28, angle), polar(1, 0, angle + Mth.HALF_PI), UP, index, 16 * radius / count, fade);
                }
            } finally {
                poses.popPose();
            }
        }
    }

    private static void arc(Mesh m, double radius, double y, float fraction, float turn, int color, float alpha) {
        int steps = Mth.ceil(48*fraction);
        for (int i=0; i<steps; i++) {
            float a = turn+Mth.TWO_PI*fraction*i/steps;
            float b = turn+Mth.TWO_PI*fraction*(i+1)/steps;
            Vec3 u = polar(radius,y,a), v = polar(radius,y,b);
            Vec3 startWing = polar(.16, 0, a), endWing = polar(.16, 0, b);
            m.ribbon(u, v, startWing, endWing, color, SUN, .68f * alpha);
            m.ribbon(u, v, startWing.scale(.44), endWing.scale(.44), WHITE, color, alpha);
        }
    }

    private static void octagram(Mesh m, double radius, float turn, float alpha) {
        for (int i=0;i<2;i++) m.ring(Vec3.ZERO,radius,.065,.045,turn+i*Mth.PI/4,4,SUN,alpha);
    }

    private static void shock(Mesh m, double radius, int ink, int accent, float alpha) {
        m.ring(Vec3.ZERO,radius,.48,.085,0,48,ink,.52f*alpha);
        m.ring(Vec3.ZERO,radius,.064,.11,0,48,accent,alpha);
        m.ring(Vec3.ZERO,radius*.84,.14,.055,0,48,ink,alpha);
        m.wall(Vec3.ZERO,radius,radius-.24,.08,1.35,0,48,ink,.51f*alpha,0);
    }

    private static void gear(Mesh m, double r, float turn, int ink, float alpha) {
        m.ring(Vec3.ZERO,r*.8,.13,.085,turn,48,ink,alpha);
        for (int i=0; i<12; i++) {
            float a=turn+i*Mth.PI/6;
            Vec3 tip=polar(r,.16,a+.36f), root=polar(.78*r,.08,a);
            m.quad(root,polar(.79*r,.08,a+.47f),tip,tip,ink,WHITE,.24f*alpha,alpha);
            m.ribbon(root, tip, polar(.18, 0, a + Mth.HALF_PI), Vec3.ZERO, ink, WHITE, alpha);
        }
    }

    private static void electric(Mesh m, Vec3 cam, Vec3 from, Vec3 to, float alpha) {
        m.beam(from,to,cam,.104,RED,.24f*alpha);
        m.beam(from,to,cam,.055,BLUE,.87f*alpha);
        m.beam(from,to,cam,.017,WHITE,alpha);
    }

    private static void bolt(Mesh m, Vec3 cam, Vec3 start, Vec3 end, int seed, boolean spiral, float spin, float alpha) {
        var rng = new java.util.Random(seed);
        Vec3 last = start;
        for (int i=1;i<=32;i++) {
            float f=i/32f, a=spin+f*Mth.TWO_PI*1.6f;
            Vec3 next = start.lerp(end,f);
            if (i<32) {
                if (spiral) next=next.add(polar(.81+.25*f,0,a));
                next=next.add(rng.nextDouble()*.54-.27,0,rng.nextDouble()*.54-.27);
            }
            electric(m,cam,last,next,alpha);
            if (i%7==3) {
                Vec3 branch=next;
                for (int j=0;j<4;j++) {
                    Vec3 fork=branch.add(polar(.24,-.31,a+rng.nextFloat()*1.4f));
                    electric(m,cam,branch,fork,alpha*(4-j)*.17f);
                    branch=fork;
                }
            }
            last=next;
        }
    }

    /** 圣魂使徒三层六翼丰盈炽天使光翼（主翼/副翼/尾羽，饱满羽面渐变与舒展呼吸）。 */
    private static void wings(Mesh m, Vec3 cam, float yaw, float age, float open, float alpha) {
        float breath = Mth.sin(age * .16f), facing = -yaw * Mth.DEG_TO_RAD;
        for (int side = -1; side <= 1; side += 2) {
            for (int tier = 0; tier < 3; tier++) {
                int count = tier == 0 ? 9 : tier == 1 ? 7 : 5;
                double baseSpan = tier == 0 ? 4.65 : tier == 1 ? 3.25 : 2.35;
                double baseY = tier == 0 ? 1.55 : tier == 1 ? 1.25 : 0.95;
                double zSweep = tier == 0 ? -.75 : tier == 1 ? -1.15 : -.95;
                for (int i = 0; i < count; i++) {
                    double f = i / (double) Math.max(1, count - 1);
                    double rise = age * .012 + .11 * breath;
                    Vec3 root = new Vec3(side * (.20 + tier * .06), baseY + rise, -.16 - tier * .08).yRot(facing);
                    double span = (baseSpan - f * baseSpan * .44) * open;
                    double tipY = tier == 0 ? (4.65 - 2.35 * f) : tier == 1 ? (2.85 - 1.95 * f) : (1.15 - 1.15 * f);
                    Vec3 tip = new Vec3(side * span, tipY + rise + .32 * breath * (1 - f * .4),
                            zSweep - .42 * breath - f * .48).yRot(facing);
                    Vec3 ctrl = new Vec3(side * span * .56, (baseY + tipY) * .56 + .55 - f * .42 + rise,
                            -.08 - tier * .12).yRot(facing);
                    Vec3 prev = root, prevW = Vec3.ZERO;
                    int tipCol = tier == 0 ? SUN : tier == 1 ? 0xFFC57B : 0xFFE8B0;
                    for (int j = 1; j <= 10; j++) {
                        float t = j * .1f;
                        Vec3 point = bezier(root, ctrl, tip, t);
                        double featherW = (tier == 0 ? .28 : .21) * Mth.sin(t * Mth.PI) * open;
                        Vec3 across = new Vec3(.08 * side * (tipY - 1.2), -featherW, .11 * featherW * 3).yRot(facing);
                        for (int d = -1; d <= 1; d += 2)
                            m.quad(prev, point, point.add(across.scale(d)), prev.add(prevW.scale(d)),
                                    CREAM, tipCol, (.62f - tier * .10f) * alpha, .03f * alpha);
                        m.beam(prev, point, cam, (.024 - tier * .004) * (1 - .62 * t), CREAM, alpha);
                        prevW = across;
                        prev = point;
                    }
                }
            }
        }
    }

    /** 智天使三轴嵌套旋转神圣光轮（Ophanim Rings）。 */
    private static void ophanimRings(Mesh m, Vec3 cam, Vec3 center, double radius, float age, float alpha) {
        Vec3[] axesU = { new Vec3(1, 0, 0), new Vec3(.707, .5, .5).normalize(), new Vec3(.5, -.5, .707).normalize() };
        Vec3[] axesV = { new Vec3(0, 0, 1), new Vec3(-.5, .866, 0).normalize(), new Vec3(-.707, .5, .5).normalize() };
        for (int k = 0; k < 3; k++) {
            double r = radius * (1.0 - k * .14);
            float spin = age * (k == 1 ? -.075f : .055f + k * .02f);
            Vec3 u = axesU[k], v = axesV[k].subtract(u.scale(axesV[k].dot(u))).normalize();
            int col = k == 0 ? SUN : k == 1 ? CREAM : 0xFFE09E;
            Vec3 prev = center.add(radial(u, v, spin).scale(r));
            for (int i = 1; i <= 36; i++) {
                float a = spin + i * Mth.TWO_PI / 36;
                Vec3 next = center.add(radial(u, v, a).scale(r));
                m.flare(prev, next, cam, radius * .042, col, GOLD, alpha * .78f);
                if (i % 6 == 0) m.halo(next, cam, radius * .079, WHITE, alpha);
                prev = next;
            }
        }
    }

    private static void orb(Mesh m, Vec3 center, double r, int ink, float alpha) {
        for (int i = 0; i < 6; i++) {
            float a = i * Mth.PI / 6, b = (i + 1) * Mth.PI / 6;
            m.wall(center, r * Mth.sin(a), r * Mth.sin(b), -r * Mth.cos(a), r * (Mth.cos(a) - Mth.cos(b)),
                    0, 16, ink, alpha * .46f, alpha * .46f);
        }
        m.wall(center, r * .36, 0, 0, r * .81, 0, 12, WHITE, alpha, .18f * alpha);
        m.wall(center, 0, r * .36, -r * .81, r * .81, 0, 12, WHITE, .18f * alpha, alpha);
    }

    private static void dualAwakening(Mesh m, Effect e, Vec3 cam, float age, float turn, float fade, float partial) {
        boolean soul = e.knight == 4;
        int ink = soul ? SUN : RED;
        float open = Mth.sin(Math.min(1, age / 15f) * Mth.HALF_PI);
        double h = (soul ? 32 : 34) * (1 - Math.exp(-age * .38));
        // 宏伟三层通天光柱
        m.wall(Vec3.ZERO, 1.55, .48, 0, h, turn, 16, ink, .34f * fade, 0);
        m.wall(Vec3.ZERO, .86, .24, 0, h, -2 * turn, 12, soul ? 0xFFBD85 : BLUE, .46f * fade, .06f * fade);
        m.wall(Vec3.ZERO, .32, .05, 0, h, turn, 12, CREAM, .94f * fade, .16f * fade);
        // 沿光柱双螺旋升腾光带
        for (int strand = 0; strand < 2; strand++) {
            Vec3 prev = polar(1.15, 0, strand * Mth.PI + turn * 2.5f);
            for (int i = 1; i <= 40; i++) {
                float f = i / 40f;
                Vec3 next = polar(1.15 * (1 - f * .58), h * f, strand * Mth.PI + turn * 2.5f + f * 15f);
                m.beam(prev, next, cam, .055 * (1 - f * .5), strand == 0 ? (soul ? CREAM : BLUE) : ink, fade * (1 - f * .7f));
                prev = next;
            }
        }
        if (age < 26) {
            float f = age / 26f;
            double r = 14.5 * (1 - (1 - f) * (1 - f));
            shock(m, r, ink, soul ? CREAM : BLUE, 1 - f);
            shock(m, r * .68, soul ? CREAM : BLUE, WHITE, (1 - f) * .8f);
            if (!soul) for (int i = 0; i < 48; i++) {
                float a = i * Mth.PI / 24;
                electric(m, cam, polar(r, .6 + .45 * Mth.sin(i * 17 + age), a),
                        polar(r, .6 + .45 * Mth.sin((i + 1) * 17 + age), a + Mth.PI / 24), 1 - f);
            }
        }
        if (soul) {
            // 直径 7 格双层圣典玫瑰窗地阵 + 12 道圣射线
            double r = 3.55 * open;
            octagram(m, r, turn, fade);
            octagram(m, r * .78, -turn, fade);
            arc(m, r * 1.06, .08, 1, turn, SUN, fade);
            arc(m, r * .55, .10, 1, -turn * 1.5f, CREAM, fade * .85f);
            orbitMarks(m, r * 1.12, .12, turn, 24, CREAM, fade);
            for (int i = 0; i < 12; i++) {
                float a = turn + i * Mth.TWO_PI / 12;
                m.flatLine(polar(r * .55, .09, a), polar(r * 1.06, .09, a), .04, i % 2 == 0 ? CREAM : SUN, fade * .75f);
            }
            Entity caster = world.getEntity(e.entityId);
            float yaw = caster instanceof LivingEntity living ? Mth.rotLerp(partial, living.yBodyRotO, living.yBodyRot)
                    : caster == null ? e.angleOrRadius : caster.getViewYRot(partial);
            wings(m, cam, yaw, age, open, fade * open);
            Vec3 feet = follow(e.entityId, partial, e.origin);
            Vec3 ceiling = world.clip(new ClipContext(feet.add(0, 1.5, 0), feet.add(0, 5.1, 0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty())).getLocation();
            double clearance = ceiling.y - feet.y;
            double height = Math.min(3.4, Math.max(2.15, clearance - .6));
            if (clearance < 2.35) height = clearance - .22;
            double radius = Math.min(1.65, (clearance - height) * .94);
            ophanimRings(m, cam, UP.scale(height), radius * open, age, fade * open);
        } else {
            // 6 道高空分叉血雷 + 直径 7.5 格律法齿轮血月地阵 + 8 座审判铁桩虚影 + 身后巨型血月机械钟表轮
            for (int i = 0; i < 6; i++) {
                float a = i * Mth.TWO_PI / 6 + age * .18f;
                bolt(m, cam, polar(2.6, h, a), polar(2.2 * open, 0, a), (int) age / 2 + i * 97, true, a, fade);
            }
            float step = (int) (age / 5) * Mth.PI / 6;
            gear(m, 3.85 * open, step, RED, fade);
            gear(m, 2.95 * open, -step + Mth.PI / 12, BLUE, fade);
            arc(m, 4.15 * open, .09, 1, -turn, RED, fade * .85f);
            // 8 根拔地而起的审判铁桩与向心锁链光束
            for (int i = 0; i < 8; i++) {
                float a = i * Mth.PI / 4 + .2f;
                Vec3 pillarBase = polar(3.65 * open, 0, a);
                double ph = 3.2 * open;
                m.wall(pillarBase, .18, .05, 0, ph, a, 4, i % 2 == 0 ? RED : BLUE, .65f * fade, .12f * fade);
                m.beam(pillarBase.add(0, ph * .82, 0), new Vec3(0, 1.3, 0), cam, .028, i % 2 == 0 ? BLUE : RED, .72f * fade);
            }
            // 身后直径 5.2 格倾斜巨型血月机械钟表光轮
            float facing = -e.angleOrRadius * Mth.DEG_TO_RAD;
            Vec3 back = new Vec3(0, 2.75, -1.25).yRot(facing);
            Vec3 right = new Vec3(1, 0, 0).yRot(facing);
            Vec3 upTilt = new Vec3(0, .94, .34).yRot(facing);
            double wheelR = 2.6 * open;
            Vec3 prev = back.add(radial(right, upTilt, 0).scale(wheelR));
            for (int i = 1; i <= 48; i++) {
                float a = i * Mth.TWO_PI / 48;
                Vec3 next = back.add(radial(right, upTilt, a).scale(wheelR));
                m.beam(prev, next, cam, .075, RED, fade * .88f);
                if (i % 4 == 0) {
                    Vec3 in = back.add(radial(right, upTilt, a).scale(wheelR * .78));
                    m.beam(in, next, cam, .042, i % 8 == 0 ? WHITE : BLUE, fade * .92f);
                }
                prev = next;
            }
            // 机械钟表双指针咔哒旋转
            m.beam(back, back.add(radial(right, upTilt, step).scale(wheelR * .74)), cam, .06, WHITE, fade);
            m.beam(back, back.add(radial(right, upTilt, -step * 2).scale(wheelR * .52)), cam, .045, BLUE, fade);
        }
    }

    /** 四号角全图级 3D 灾变大浪 */
    private static void trumpetWave(Mesh m, Vec3 cam, int horn, float age, float life, float fade) {
        float eased = 1 - (1 - life) * (1 - life);
        int colMain = switch (horn) {
            case 1 -> 0xFF6B28;
            case 2 -> RED;
            case 3 -> 0x76FF9E;
            default -> 0x7A38CC;
        };
        int colSub = switch (horn) {
            case 1 -> 0xFFD080;
            case 2 -> 0xFF8899;
            case 3 -> CREAM;
            default -> BLUE;
        };
        double r = horn == 4 ? 32.0 * (1 - eased * .88) : 1.5 + 29.0 * eased;
        double wallH = horn == 2 ? 3.8 : horn == 1 ? 3.2 : 2.6;
        m.wall(Vec3.ZERO, r, r + (horn == 4 ? -1.4 : 1.6), 0, wallH * fade, age * .04f, 56, colMain, .58f * fade, 0);
        m.ring(Vec3.ZERO, r, .55, .12, age * .03f, 56, colSub, .92f * fade);
        m.ring(Vec3.ZERO, r * .88, .22, .16, -age * .03f, 48, colMain, .68f * fade);
        for (int i = 0; i < 16; i++) {
            float a = i * Mth.TWO_PI / 16 + age * .04f;
            Vec3 p = polar(r, .2, a);
            m.beam(p, p.add(0, (wallH + 1.5 + .8 * Mth.sin(i * 3 + age * .3f)) * fade, 0), cam, .09, colSub, .72f * fade);
        }
    }

    /** 第三幕·天上寂静 3D 苍穹银白审判穹顶（悬于高空，玩家自由抬头仰望可见旋转星盘、7 道银白星瀑与巨型天平！） */
    private static void silenceDome(Mesh mesh, Vec3 camera, float age, float fade, boolean light) {
        float alpha = fade * Math.min(1, age / 16);
        float turn = age * .004f;
        int silver = 0xD8E6FF;
        if (light) {
            mesh.ring(Vec3.ZERO, 23.5, 1.45, 0, turn, 64, silver, .45f * alpha);
            mesh.ring(Vec3.ZERO, 20.9, .85, .35, -turn, 64, GOLD, .54f * alpha);
            for (int index = 0; index < 7; index++) {
                float angle = -turn + index * Mth.TWO_PI / 7;
                Vec3 start = polar(20.3, .15, angle);
                mesh.flare(start, polar(20.3, .15, angle + 3 * Mth.TWO_PI / 7), camera, .68, silver, GOLD, .32f * alpha);
                mesh.wall(start, .82, .38, -22, 22, angle, 6, silver, 0, .32f * alpha);
            }
        }
        double tilt = SeventhSealVoteHud.domeScaleTilt();
        Vec3 pivot = new Vec3(0, -1.5, 0);
        forged(mesh, camera, UP.scale(3.8), UP.scale(-4.5), .53, GOLD, alpha, light);
        if (light) mesh.halo(pivot, camera, 2.25, CREAM, .7f * alpha);
        for (int sign = -1; sign <= 1; sign += 2) {
            Vec3 tip = pivot.add(sign * 7.2 * Math.cos(tilt), sign * 7.2 * Math.sin(tilt), 0);
            int tint = sign < 0 ? GOLD : silver;
            forged(mesh, camera, pivot, tip, .52, tint, alpha, light);
            pan(mesh, camera, tip, 1, tint, turn * 3, alpha, light);
        }
    }

    private static void pan(Mesh mesh, Vec3 camera, Vec3 tip, double scale, int tint, float turn,
                            float alpha, boolean light) {
        Vec3 center = tip.add(0, -4.4 * scale, 0);
        for (int index = 0; index < 3; index++) {
            Vec3 rim = center.add(polar(2.1 * scale, 0, index * Mth.TWO_PI / 3 + turn));
            forged(mesh, camera, tip, rim, .125 * scale, tint, alpha, light);
        }
        if (!light) {
            mesh.wall(center, 0, 1.4 * scale, -1.25 * scale, .46 * scale, turn, 20, 0x110D1C, alpha, alpha);
            mesh.wall(center, 1.4 * scale, 2.2 * scale, -.79 * scale, .79 * scale, turn, 20, 0x463348, alpha, alpha);
            mesh.ring(center, 2.22 * scale, .42 * scale, 0, turn, 20, 0x100918, alpha);
            return;
        }
        mesh.wall(center, 1.4 * scale, 2.2 * scale, -.79 * scale, .79 * scale, turn, 20, tint, 0, .62f * alpha);
        mesh.ring(center, 2.34 * scale, .68 * scale, 0, turn, 24, tint, .75f * alpha);
        mesh.halo(center, camera, 2.6 * scale, tint, .42f * alpha);
        for (int index = 0; index < (scale < 1 ? 3 : 12); index++) {
            float angle = index * 2.4f + turn * 2;
            Vec3 star = center.add(polar((.55 + index % 5 * .31) * scale, (.58 + .47 * Mth.sin(angle * 3)) * scale, angle));
            mesh.halo(star, camera, (.35 + .11 * (index % 3)) * scale, index % 3 == 0 ? WHITE : tint, .8f * alpha);
        }
    }

    /** 玩家落印瞬间冲天飞入高空巨天平的灵魂契石光束 */
    private static void vowAscend(Mesh m, Vec3 cam, Effect e, float age, float life, float fade) {
        boolean lightVow = e.angleOrRadius > 0.5f;
        int mainCol = lightVow ? GOLD : RED;
        int accentCol = lightVow ? WHITE : 0xFF7B44;
        double topY = 38.0 * Mth.clamp(life * 2.2f, 0f, 1f);
        m.wall(Vec3.ZERO, .55 * fade, .18 * fade, 0, topY, age * .22f, 12, mainCol, .62f * fade, .18f * fade);
        m.wall(Vec3.ZERO, .18 * fade, .06 * fade, 0, topY, -age * .3f, 8, accentCol, .95f * fade, .32f * fade);
        // 冲天而起的棱晶核心
        Vec3 orbPos = new Vec3(0, topY * 0.92, 0);
        orb(m, orbPos, .42 * fade, accentCol, fade);
        if (age < 16) shock(m, 4.5 * (age / 16f), mainCol, accentCol, 1 - age / 16f);
    }

    /** 第三幕·灰烬终局苍穹奇观：高空裂解流血的巨型破碎血蚀日 + 24 道燃烧陨石火雨 */
    private static void ashesEclipse(Mesh mesh, Vec3 camera, float age, float fade, boolean light) {
        float alpha = fade * Math.min(1, age / 32);
        if (alpha < .005f) return;
        float turn = age * .014f;
        double radius = 14.2;
        if (!light) {
            for (int band = 0; band < 12; band++) {
                float start = band * Mth.PI / 12, end = (band + 1) * Mth.PI / 12;
                mesh.wall(Vec3.ZERO, radius * Mth.sin(start), radius * Mth.sin(end), radius * Mth.cos(start),
                        radius * (Mth.cos(end) - Mth.cos(start)), turn * .28f, 40,
                        band < 7 ? 0x250C1B : band < 10 ? 0x100716 : 0x04020A, alpha, alpha);
            }
            return;
        }
        Vec3 normal = camera.normalize();
        Vec3 side = normal.cross(Math.abs(normal.y) > .95 ? new Vec3(1, 0, 0) : UP).normalize();
        Vec3 vertical = normal.cross(side);
        double distance = Math.max(radius + 1, camera.length());
        double limb = radius / Math.sqrt(1 - radius * radius / (distance * distance));
        for (int layer = 0; layer < 3; layer++) {
            float spin = layer == 1 ? -turn : turn * (.5f + layer * .42f);
            int color = layer == 0 ? 0xFF8536 : layer == 1 ? 0xFF3419 : RED;
            Vec3 last = null, outer = null;
            for (int index = 0; index <= 64; index++) {
                double angle = spin + index * Math.TAU / 64;
                double plume = 1.8 + layer * 2.8 + (1 + Math.sin(7 * angle - spin * 5)) * (1 + layer);
                Vec3 base = radial(side, vertical, angle).scale(limb - .45 + layer * .35);
                Vec3 crest = radial(side, vertical, angle + .05 * layer).scale(limb + plume);
                if (last != null) mesh.quad(last, base, crest, outer, color, RED, alpha * (.78f - layer * .22f), 0);
                last = base;
                outer = crest;
            }
        }
        for (int index = 0; index < 7; index++) {
            double angle = turn * .38 + index * Math.TAU / 7;
            Vec3 last = null;
            for (int step = 0; step <= 6; step++) {
                double fraction = step / 6.0;
                double arc = .23 + fraction * 1.02 + .17 * Math.sin(index * 3.7) * (1 - fraction);
                Vec3 direction = radial(side, vertical, angle + .12 * Math.sin(step * 2.3 + index + turn));
                Vec3 point = normal.scale(radius * Math.cos(arc)).add(direction.scale(radius * Math.sin(arc)));
                if (last != null) {
                    mesh.flare(last, point, camera, 1.18 * fraction, RED, 0xFF4518, .68f * alpha);
                    mesh.flare(last, point, camera, .42 * fraction, 0xFFB254, RED, alpha);
                }
                last = point;
            }
        }
        for (int index = 0; index < 24; index++) {
            double cycle = (age * .019 + index * .29) % 1;
            Vec3 head = polar(21 + index % 7 * 4.6, 6 - cycle * 32, index * 2.39996f + turn * .25f)
                    .add(cycle * 13, 0, cycle * 5);
            Vec3 tail = head.add(-5.2, 12.8, -2);
            float strength = (float) Math.sin(cycle * Math.PI) * alpha;
            Vec3 wing = tail.subtract(head).cross(camera.subtract(head)).normalize();
            mesh.ribbon(head, tail, wing.scale(1.35), Vec3.ZERO, RED, 0xFF5C19, .76f * strength);
            mesh.ribbon(head, head.lerp(tail, .6), wing.scale(.59), Vec3.ZERO, 0xFFB04A, RED, strength);
            mesh.halo(head, camera, 1.34, CREAM, strength);
        }
    }

    static void ensureSilenceDome(ClientLevel level, Vec3 center) {
        useLevel(level);
        if (effects.stream().noneMatch(e -> e.kind == Kind.SILENCE_DOME))
            add(level, Kind.SILENCE_DOME, center, 400, 4, 0, -1, null);
    }

    static void clearSeventh() {
        effects.removeIf(e -> seventh(e.kind));
    }

    private static void feather(Mesh mesh, Vec3 root, Vec3 control, Vec3 tip, Vec3 wing, double width,
                                int tint, float alpha, int steps) {
        Vec3 side = wing.normalize().scale(width);
        Vec3 fold = tip.subtract(root).cross(side).normalize().scale(width * .36);
        Vec3 last = root, left = root, right = root;
        for (int step = 1; step <= steps; step++) {
            float fraction = (float) step / steps;
            float swell = Mth.sin(fraction * Mth.PI);
            Vec3 point = bezier(root, control, tip, fraction);
            Vec3 ridge = point.add(fold.scale(swell));
            Vec3 nextLeft = point.subtract(side.scale(swell));
            Vec3 nextRight = point.add(side.scale(swell * .74));
            mesh.quad(last, ridge, nextLeft, left, WHITE, tint, alpha, 0);
            mesh.quad(last, ridge, nextRight, right, CREAM, tint, alpha * .82f, 0);
            last = ridge;
            left = nextLeft;
            right = nextRight;
        }
    }

    /** 第三幕·破晓创世 3D 苍穹圣殿奇观（锚定于玩家上方 22 格：52 格多层立体机械星仪 → 创世白昼太阳 → 72 格七彩日晕 + 12 对 34 格苍穹炽天使巨翼 + 62 格地平线金色黎明海浪！） */
    private static void dominion(Mesh mesh, Vec3 camera, float age, float fade) {
        float turn = age * .014f;
        float gather = Mth.clamp(age / 70, 0, 1);
        float bloom = SeventhSealVoteHud.smooth((age - 70) / 94);
        float opening = Math.min(1, age / 10) * (1 - SeventhSealVoteHud.smooth((age - 70) / 32));
        if (opening > 0) {
            for (int sign = -1; sign <= 1; sign += 2) {
                double radius = sign > 0 ? 26 : 21;
                mesh.ring(Vec3.ZERO, radius, 1.35, sign * .35, sign * turn, 64, GOLD, .68f * opening);
                mesh.wall(Vec3.ZERO, radius, radius - .82, sign * .35, 2.25, sign * turn, 64, CREAM, .42f * opening, 0);
            }
            ophanimRings(mesh, camera, Vec3.ZERO, 24.5, age * .42f, opening * .75f);
            for (int index = 0; index < 12; index++) {
                float angle = turn * .7f + index * Mth.TWO_PI / 12;
                Vec3 center = polar(23.5, 0, angle);
                mesh.wall(center, 0, .95, -5.8, 5.8, turn, 4, GOLD, .04f * opening, .82f * opening);
                mesh.wall(center, .95, 0, 0, 6.2, turn, 4, WHITE, .82f * opening, 0);
            }
            for (int index = 0; index < 6; index++) {
                float angle = index * Mth.TWO_PI / 6 + gather * 1.4f + 6.5f * gather * gather * gather;
                double radius = 24 * (1 - gather * gather);
                Vec3 center = polar(radius, (1 - gather) * 1.1 * Mth.sin(3 * angle), angle);
                int color = ApocalypseClient.SEAL_COLORS[index];
                Vec3 last = center;
                for (int step = 1; step <= 10; step++) {
                    float strength = 1 - step / 11f;
                    Vec3 point = polar(radius + step * .46, center.y, angle - step * .11f);
                    mesh.flare(last, point, camera, 1.25 * strength, color, GOLD, opening * strength);
                    last = point;
                }
                mesh.wall(center, 0, 1.25, -2.4, 2.4, angle * 3, 4, color, .25f * opening, opening);
                mesh.wall(center, 1.25, 0, 0, 2.4, angle * 3, 4, WHITE, opening, .45f * opening);
                mesh.halo(center, camera, 3.6, color, opening * .65f);
            }
        }
        double sun = 1.6 + 4.8 * gather * gather + 1.6 * bloom;
        orb(mesh, Vec3.ZERO, sun, WHITE, fade * (.42f + .42f * gather));
        mesh.halo(Vec3.ZERO, camera, sun * 2.15, GOLD, .56f * fade);
        if (age < 70) return;
        float burst = age - 70;
        float spread = Mth.sin(Math.min(1, burst / 94) * Mth.HALF_PI);
        float strength = fade * Math.min(1, burst / 14);
        if (burst < 28) shock(mesh, 38 * burst / 28, GOLD, WHITE, 1 - burst / 28);
        mesh.wall(Vec3.ZERO, 3.2, .75, -24, 64, turn, 24, GOLD, .22f * strength, .03f * strength);
        mesh.wall(Vec3.ZERO, 1.15, .36, -24, 64, -turn, 16, WHITE, .56f * strength, .2f * strength);
        for (int index = 0; index < 7; index++) {
            double radius = 12 + 14.4 * spread + index * 1.6;
            int color = Mth.hsvToRgb((index / 7f + age * .002f) % 1, .48f, 1);
            mesh.ring(Vec3.ZERO, radius, 1.72, .4 * (index - 3), turn * .3f, 64, color, .46f * strength);
        }
        for (int index = 0; index < 12; index++) {
            float angle = index * Mth.TWO_PI / 12 + turn * .22f;
            Vec3 side = polar(1, 0, angle + Mth.HALF_PI);
            for (int sign = -1; sign <= 1; sign += 2) {
                Vec3 root = polar(4.2, -1, angle);
                Vec3 control = polar(5 + 14 * spread, 6.5 + 1.5 * Mth.sin(age * .08f + index), angle + sign * .05f);
                Vec3 tip = polar(5 + 29 * spread, 2 + sign * 1.5, angle + sign * .19f);
                feather(mesh, root, control, tip, side, 2.85 * spread, GOLD, .62f * strength, 8);
                feather(mesh, root, control.add(0, -2, 0), root.lerp(tip, .82).add(0, -2.8, 0),
                        side, 2.15 * spread, 0xFFBA66, .4f * strength, 7);
            }
        }
        if (age < 164) return;
        Vec3 ground = new Vec3(0, -21.85, 0);
        float sweep = Mth.clamp((age - 164) / 116, 0, 1);
        double front = 62 * (1 - (1 - sweep) * (1 - sweep));
        for (int index = 0; index < 3; index++) {
            double radius = front - index * 4.8;
            if (radius <= 0) continue;
            float crest = fade * (1 - index * .25f) * (float) Math.min(1, radius / 6);
            mesh.ring(ground, radius, 3.8, .1, turn, 72, GOLD, .72f * crest);
            mesh.wall(ground, radius, radius + 2, 0, 5.6 - index, turn, 72, CREAM, .46f * crest, 0);
        }
    }

    private static void pillar(Mesh mesh, Vec3 camera, float age, float turn, float fade) {
        double height = 48 * Math.min(1, age / 12);
        float alpha = fade * (camera.horizontalDistanceSqr() < 1.44 ? .22f : 1);
        mesh.wall(Vec3.ZERO, 1.15, .34, 0, height, turn, 14, GOLD, .25f * alpha, .03f * alpha);
        mesh.wall(Vec3.ZERO, .62, .20, 0, height, -turn, 10, CREAM, .32f * alpha, .08f * alpha);
        mesh.wall(Vec3.ZERO, .24, .05, 0, height, turn, 8, WHITE, .54f * alpha, .22f * alpha);
        int count = camera.lengthSqr() > 48 * 48 ? 4 : 9;
        for (int index = 0; index < count; index++) {
            float phase = (age / 168 + index / (float) count) % 1;
            float angle = turn + index * 2.4f + phase * Mth.TWO_PI;
            float glow = Mth.sin(phase * Mth.PI) * alpha;
            Vec3 soul = polar(.48 - phase * .28, phase * height, angle);
            mesh.halo(soul, camera, .76, GOLD, .62f * glow);
            mesh.halo(soul, camera, .31, WHITE, glow);
            Vec3 root = polar(1.12 - phase * .45, phase * height, angle + 2);
            Vec3 tip = polar(1.22 - phase * .45, phase * height + 1.35, angle + 2.85f);
            feather(mesh, root, root.lerp(tip, .5).add(polar(.52, .18, angle + 2.4f)), tip,
                    polar(1, 0, angle + .82f), .32, GOLD, glow, 4);
        }
        octagram(mesh, 2.35, turn, alpha);
        octagram(mesh, 1.68, -turn, alpha);
        if (age < 24) shock(mesh, age * .42, GOLD, WHITE, 1 - age / 24);
    }

    private static void lightning(Mesh m, Vec3 cam, Vec3 from, Vec3 to, double width, float alpha) {
        m.beam(from, to, cam, width * 4.2, RED, .42f * alpha);
        m.beam(from, to, cam, width * 2.0, 0xff6121, .86f * alpha);
        m.beam(from, to, cam, width, WHITE, alpha);
    }

    /** 58 格灭世天罚血雷 + 3 道螺旋暗紫副电弧 + 12 格双层熔岩地面冲击波 + 18 格焦黑烟柱 + 16 块悬浮旋转熔岩碎岩 */
    private static void sacrifice(Mesh m, Effect e, Vec3 cam, float age, float life, float fade) {
        float arc = Math.max(0, 1 - age / 15f);
        if (arc > 0) {
            var random = new java.util.Random(e.origin.hashCode() + (int) age / 2);
            Vec3 prev = Vec3.ZERO;
            for (int i = 1; i <= 36; i++) {
                double y = i * (58.0 / 36.0);
                Vec3 next = new Vec3((random.nextDouble() - .5) * 1.45, y, (random.nextDouble() - .5) * 1.45);
                lightning(m, cam, prev, next, .13, arc);
                if (i % 6 == 0 && i < 34) {
                    Vec3 branch = next;
                    float a = random.nextFloat() * Mth.TWO_PI;
                    for (int j = 0; j < 7; j++) {
                        Vec3 tip = branch.add(polar(.85, -1.1, a + random.nextFloat() * 1.8f - .9f));
                        lightning(m, cam, branch, tip, .055, arc * (1 - j / 8f));
                        branch = tip;
                    }
                }
                prev = next;
            }
            // 3 道螺旋缠绕的暗紫/血红副电弧
            for (int s = 0; s < 3; s++) {
                Vec3 sp = Vec3.ZERO;
                for (int i = 1; i <= 24; i++) {
                    float f = i / 24f;
                    float ang = s * Mth.TWO_PI / 3 + age * .35f + f * 12f;
                    Vec3 sn = polar(.95 + .85 * f, f * 44.0, ang);
                    m.beam(sp, sn, cam, .08, s == 0 ? 0xB829FF : RED, .72f * arc * (1 - f * .4f));
                    sp = sn;
                }
            }
        }
        // 双层 12 格熔岩地面冲击环 + 焦黑地面烙印十字阵
        shock(m, 12.5 * life, RED, 0xff6820, fade);
        shock(m, 7.6 * life, 0xff441c, WHITE, fade);
        gear(m, 3.2 * Math.min(1, life * 2.5f), age * .09f, RED, fade * .85f);
        // 16 块冲天弹射旋转的赤红熔岩碎岩
        for (int i = 0; i < 16; i++) {
            float b = i * Mth.TWO_PI / 16 + .2f;
            Vec3 c = polar((4.8 + i % 4 * 1.6) * life, .22 + (11.5 + i % 5 * 1.8) * life * (1 - life), b);
            Vec3 u = polar(.42 * Mth.cos(age * .36f + i), .42 * Mth.sin(age * .36f + i), b);
            Vec3 v = polar(.15, 0, b + Mth.HALF_PI);
            m.quad(c.subtract(u), c.add(v), c.add(u), c.subtract(v), 0xff4218, 0x260510, fade, fade);
            m.beam(c.add(v), c.add(u), cam, .042, 0xff944d, fade);
        }
        // 18 格焦黑血红翻涌柱
        m.wall(Vec3.ZERO, 1.35, .32, 0, 18, age * .15f, 16, RED, .62f * fade, 0);
        m.wall(Vec3.ZERO, .55, .12, 0, 22, -age * .22f, 12, 0xff8030, .75f * fade, 0);
    }

    private static void forged(Mesh mesh, Vec3 camera, Vec3 start, Vec3 end, double width,
                               int tint, float alpha, boolean light) {
        Vec3 axis = end.subtract(start).normalize();
        Vec3 side = axis.cross(camera.subtract(start));
        if (side.lengthSqr() < 1e-6) side = axis.cross(Math.abs(axis.y) > .9 ? new Vec3(1, 0, 0) : UP);
        side = side.normalize().scale(width);
        Vec3 front = side.cross(axis).scale(.66);
        for (int sign = -1; sign <= 1; sign += 2) {
            Vec3 rim = side.scale(sign);
            Vec3 from = start.add(rim), to = end.add(rim);
            if (light) {
                mesh.quad(from, to, to.add(rim.scale(1.8)), from.add(rim.scale(1.8)), tint, tint, .72f * alpha, 0);
                mesh.quad(from, to, to.subtract(rim.scale(.54)), from.subtract(rim.scale(.54)),
                        sign > 0 ? WHITE : tint, tint, .62f * alpha, 0);
            } else {
                mesh.quad(from, to, end.subtract(front), start.subtract(front), 0x291E37, 0x090713, alpha, alpha);
                mesh.quad(from, to, end.add(front), start.add(front), 0x090613, sign > 0 ? 0x51435B : 0x21182C, alpha, alpha);
            }
        }
    }

    private static void judgement(Mesh mesh, Effect effect, Vec3 camera, float age, float life,
                                  float partial, float fade, boolean light) {
        float turn = age * .045f;
        boolean local = camera.horizontalDistanceSqr() < .55 && camera.y < 2.2 && camera.y > 0;
        ChainMesh chain = new ChainMesh(mesh, camera, light);
        switch (effect.kind) {
            case PRESSURE -> {
                float pulse = age % 28 / 28;
                for (int index = 0; index < 16; index++) {
                    float angle = turn + index * Mth.PI / 8, next = angle + Mth.PI / 8;
                    int tint = index % 2 == 0 ? RED : BLUE;
                    Vec3 start = polar(.83, .94 + .15 * Mth.sin(angle), angle);
                    Vec3 end = polar(.83, .94 + .15 * Mth.sin(next), next);
                    Vec3 tooth = polar(1.04, start.y + .22, angle + .28f);
                    float strength = local ? fade * .24f : fade;
                    forged(mesh, camera, start, end, .094, tint, strength, light);
                    mesh.quad(start, end, tooth, tooth, light ? tint : 0x0D0917, light ? WHITE : 0x48384D,
                            light ? .06f * strength : strength, strength);
                    if (index % 2 == 0) for (int link = 0; link < 3; link++)
                        chain.link(start.add(0, -.16 - link * .21, 0), UP, polar(1, 0, angle), link, .64,
                                strength * (1 - .2f * link), index % 4 == 0 ? RED : BLUE);
                }
                if (light) shock(mesh, 1.28 * pulse, RED, BLUE, .46f * fade * (1 - pulse));
            }
            case JUDGE_EXECUTE -> {
                float drop = Math.min(1, age / 8);
                if (age < 18) forged(mesh, camera, UP.scale(32), UP.scale(32 * (1 - drop)), .34,
                        BLUE, fade * Math.min(1, (18 - age) / 6), light);
                double radius = 3.1 * drop;
                for (int index = 0; index < 24; index++) {
                    float angle = index * Mth.PI / 12 + turn * 2;
                    int tint = index % 2 == 0 ? RED : BLUE;
                    Vec3 start = polar(.8 * radius, .09, angle), end = polar(.8 * radius, .09, angle + .255f);
                    Vec3 tip = polar(radius, .28, angle + .34f);
                    mesh.quad(start, end, tip, tip, light ? tint : 0x100C1A, light ? WHITE : 0x5B465B,
                            light ? .08f * fade : fade, fade);
                    forged(mesh, camera, start, end, .115 * drop, tint, fade, light);
                }
                Vec3 right = UP.cross(camera).normalize();
                if (right.lengthSqr() < .01) right = new Vec3(1, 0, 0);
                float slash = Mth.clamp((age - 6) / 4, 0, 1);
                for (int sign = -1; sign <= 1; sign += 2) {
                    Vec3 reach = right.scale(2.15).add(0, sign * 1.48, 0).scale(slash);
                    Vec3 chest = UP.scale(1.22);
                    if (!local) forged(mesh, camera, chest.subtract(reach), chest.add(reach), .19 * slash,
                            sign < 0 ? RED : BLUE, fade, light);
                }
                if (light && age < 16) shock(mesh, 6.5 * age / 16, RED, BLUE, 1 - age / 16);
            }
            case WARRANT_DONE -> {
                float open = Mth.sin(Math.min(1, age / 5) * Mth.HALF_PI);
                Vec3 right = UP.cross(camera).normalize();
                if (right.lengthSqr() < .01) right = new Vec3(1, 0, 0);
                Vec3 pivot = UP.scale(1.7 + .35 * open);
                if (light) {
                    shock(mesh, 4.2 * (1 - (1 - life) * (1 - life)), RED, GOLD, fade * (1 - life));
                    Vec3 previous = null;
                    for (int index = 0; index <= 28; index++) {
                        float angle = (.2f + 1.6f * index / 28) * Mth.PI;
                        Vec3 point = pivot.add(radial(right, UP, angle).scale(.49 * open));
                        if (previous != null) mesh.flare(previous, point, camera,
                                .1 * Mth.sin(index * Mth.PI / 28), RED, 0xFF6138, fade);
                        previous = point;
                    }
                    mesh.halo(pivot, camera, .32, GOLD, fade);
                }
                forged(mesh, camera, pivot.add(0, -.95, 0), pivot.add(0, .35, 0), .045, GOLD, fade, light);
                for (int sign = -1; sign <= 1; sign += 2) {
                    Vec3 tip = pivot.add(right.scale(sign * 1.12 * open)).add(0, sign * .28 * (1 - open), 0);
                    forged(mesh, camera, pivot, tip, .047, GOLD, fade, light);
                    pan(mesh, camera, tip, .145 * open, sign < 0 ? RED : GOLD, turn, fade, light);
                }
            }
            case CONTEMPT -> {
                float lock = Math.min(1, age / 5);
                if (light && age < 9) shock(mesh, .3 + age * .16, RED, BLUE, 1 - age / 9);
                for (int sign = -1; sign <= 1; sign += 2) {
                    int color = sign < 0 ? RED : BLUE;
                    for (int index = 0; index < 16; index++) {
                        float angle = index * Mth.PI / 8 + sign * (lock * .8f + turn);
                        Vec3 center = polar(.49 + .58 * (1 - lock), .10 + lock * (.27 + sign * .22 * Mth.sin(angle)), angle);
                        chain.link(center, polar(1, 0, angle + Mth.HALF_PI), UP, index, .69, fade, color);
                        if (light && index % 4 == 0) electric(mesh, camera, center, polar(.78, .03, angle + .38f), fade * .65f);
                    }
                }
            }
            case GAVEL -> gavel(mesh, effect, camera, age, partial, turn, fade, light);
            case CHAIN_BOLT -> {
                Vec3 top = new Vec3(3.5, 16, -1.2);
                Vec3 last = top;
                for (int index = 1; index <= 24; index++) {
                    float progress = index / 24f;
                    Vec3 next = top.scale(1 - progress).add(polar(.44 * Mth.sin(progress * Mth.PI), 0, index * .68f + turn));
                    chain.link(last.lerp(next, .5), last.subtract(next), new Vec3(1, 0, 0), index, 1.92, fade,
                            index % 2 == 0 ? RED : BLUE);
                    last = next;
                }
                if (light) {
                    shock(mesh, 3.6 * life, BLUE, WHITE, fade);
                    gear(mesh, 1.95, turn, RED, fade);
                }
            }
            case CHAIN_BIND -> {
                for (int sign = -1; sign <= 1; sign += 2) {
                    Vec3 slope = new Vec3(0, sign * .643, .766), normal = new Vec3(0, .766, -sign * .643);
                    for (int index = 0; index < 16; index++) {
                        float angle = index * Mth.PI / 8 + sign * turn;
                        Vec3 center = slope.scale(.58 * Mth.sin(angle)).add(.58 * Mth.cos(angle), .96, 0);
                        Vec3 tangent = slope.scale(Mth.cos(angle)).add(-Mth.sin(angle), 0, 0);
                        float pulse = .76f + .24f * Mth.cos(2 * angle - age * .38f);
                        chain.link(center, tangent, normal, index, .72, fade * (local ? .16f : pulse), sign < 0 ? RED : BLUE);
                    }
                }
            }
            default -> { }
        }
    }

    private static void gavel(Mesh mesh, Effect effect, Vec3 camera, float age, float partial,
                              float turn, float fade, boolean light) {
        Entity caster = world.getEntity(effect.entityId);
        Vec3 pivot = caster == null ? new Vec3(0, 4.4, 0) : caster.getEyePosition(partial)
                .add(caster.getViewVector(partial).scale(2.8)).add(0, 1.85, 0).subtract(effect.origin);
        Vec3 right = UP.cross(camera.subtract(pivot)).normalize();
        if (right.lengthSqr() < .01) right = new Vec3(1, 0, 0);
        if (light && age < 22) shock(mesh, 18 * age / 22, RED, BLUE, 1 - age / 22);
        for (int index = 0; index < 4; index++) {
            Vec3 base = pivot.add(polar(2.45, -2.4, turn + index * Mth.HALF_PI));
            forged(mesh, camera, base, base.add(0, 8.5, 0), .105, index % 2 == 0 ? RED : BLUE, fade * .62f, light);
        }
        double tilt = .12 + .58 * Math.cos(age * .45) * Math.exp(-age * .13);
        forged(mesh, camera, pivot.add(0, -1.65, 0), pivot.add(0, .38, 0), .16, GOLD, fade, light);
        for (int sign = -1; sign <= 1; sign += 2) {
            Vec3 edge = pivot.add(right.scale(2.1 * sign * Math.cos(tilt))).add(0, 1.7 * sign * Math.sin(tilt), 0);
            int tint = sign < 0 ? RED : BLUE;
            forged(mesh, camera, pivot, edge, .14, tint, fade, light);
            pan(mesh, camera, edge, .26, tint, turn, fade, light);
        }
        for (int strike = 0; strike < 3; strike++) {
            float elapsed = age - strike * 4.2f;
            if (elapsed < 0 || elapsed >= 8) continue;
            float slam = Math.min(1, elapsed / 2.2f), strength = (1 - elapsed / 8) * fade;
            Vec3 head = pivot.add(0, 2.6 - 1.5 * slam * slam, 0);
            int tint = strike % 2 == 0 ? RED : BLUE;
            forged(mesh, camera, head, head.add(right.scale(.42)).add(0, 1.5, 0), .12, GOLD, strength, light);
            forged(mesh, camera, head.subtract(right.scale(.68)), head.add(right.scale(.68)), .38, tint, strength, light);
            for (int sign = -1; sign <= 1; sign += 2)
                forged(mesh, camera, head.add(right.scale(sign * .51)), head.add(right.scale(sign * .77)), .47, tint, strength, light);
            if (light && elapsed >= 2) mesh.ring(pivot, .5 + (elapsed - 2) * 1.15, .44, .9, turn, 32, tint, strength);
        }
    }

    private static void sanctuary(Mesh mesh, Vec3 camera, float age, float turn, float life) {
        double radius = DualityHud.radius();
        float alpha = Math.min(1, (1 - life) * 6);
        Vec3 zenith = UP.scale(6.4);
        octagram(mesh, radius - .68, turn * .12f, alpha);
        mesh.ring(Vec3.ZERO, radius, .54, .07, turn, 56, SUN, .65f * alpha);
        mesh.halo(zenith, camera, 1.65, CREAM, .7f * alpha);
        for (int index = 0; index < 3; index++) {
            float wave = (age / 78 + index / 3f) % 1;
            mesh.ring(Vec3.ZERO, radius * wave, .68, .08, turn, 48, GOLD, .38f * alpha * Mth.sin(wave * Mth.PI));
        }
        for (int index = 0; index < 8; index++) {
            float angle = index * Mth.PI / 4, next = angle + Mth.PI / 4;
            Vec3 foot = polar(radius - .41, .11, angle), end = polar(radius - .41, .11, next);
            Vec3 cap = foot.add(0, 4.25, 0), nextCap = end.add(0, 4.25, 0);
            mesh.wall(foot, .32, .16, 0, 4.25, angle, 8, SUN, .42f * alpha, .15f * alpha);
            mesh.wall(foot, .13, .07, 0, 4.25, angle, 6, CREAM, .62f * alpha, .22f * alpha);
            mesh.halo(cap, camera, .62, CREAM, alpha);
            mesh.quad(foot, end, nextCap, cap, SUN, CREAM, .084f * alpha, 0);
            mesh.quad(foot, end, end.add(0, .82, 0), foot.add(0, .82, 0), GOLD, SUN, .16f * alpha, 0);
            Vec3 apex = polar(radius - .48, 5.62, (angle + next) * .5f);
            Vec3 last = cap;
            for (int step = 1; step <= 10; step++) {
                float fraction = step / 10f;
                Vec3 start = fraction <= .5 ? cap : nextCap;
                Vec3 point = bezier(start, start.add(0, .94, 0), apex, 2 * Math.min(fraction, 1 - fraction));
                mesh.flare(last, point, camera, .27, CREAM, SUN, .54f * alpha);
                mesh.quad(last, point, point.add(0, -.78, 0), last.add(0, -.78, 0), SUN, GOLD, .22f * alpha, 0);
                last = point;
            }
            feather(mesh, cap, polar(radius * .48, 6.85, angle), zenith, polar(1, 0, angle + Mth.HALF_PI),
                    .42, SUN, .28f * alpha, 7);
            for (int plume = 0; plume < 3; plume++) {
                float phase = (age / 92 + index * .38f + plume / 3f) % 1;
                float spin = angle + .18f + plume * .2f + .12f * Mth.sin(phase * 8);
                Vec3 root = polar(radius - 1.05 + .35 * Mth.sin(spin + age * .05f), 4.8 * (1 - phase), spin);
                Vec3 side = polar(1, 0, spin + Mth.HALF_PI);
                feather(mesh, root, root.add(side.scale(.34)).add(0, .3, 0), root.add(0, .81, 0),
                        side, .19, SUN, .54f * alpha * Mth.sin(phase * Mth.PI), 4);
            }
        }
    }

    private static void dual(Mesh m, Effect e, Vec3 cam, float age, float life, float partial) {
        float fade = Math.min(1, (1 - life) * 3), turn = age * .045f;
        switch (e.kind) {
            case AWAKENING -> dualAwakening(m, e, cam, age, turn, fade, partial);
            case TRUMPET_WAVE -> trumpetWave(m, cam, Math.round(e.angleOrRadius), age, life, fade);
            case VOW_ASCEND -> vowAscend(m, cam, e, age, life, fade);
            case MOURNING -> {
                octagram(m, .78, turn, .60f);
                octagram(m, .60, -turn, life);
                arc(m, .90, .14, life, -Mth.HALF_PI, SUN, 1);
                arc(m, .96, .11, life, -Mth.HALF_PI, CREAM, .68f);
                Vec3 soul = new Vec3(0, .86 + .10 * Mth.sin(age * .14f), 0);
                orb(m, soul, .12 + .11 * life, CREAM, fade);
                Entity caster = world.getEntity(e.entityId);
                Vec3 chest = follow(e.entityId, partial, e.origin).subtract(e.origin)
                        .add(0, caster == null ? 1.25 : caster.getBbHeight() * .7, 0);
                for (int i = 0; i < 6; i++) {
                    float t = (age / 32 + i / 6f) % 1;
                    Vec3 at = bezier(soul, polar(.84, 1.85, i * 2.4f), chest, t);
                    m.beam(at, at.add(.04, .12, 0), cam, .028, SUN, Mth.sin(t * Mth.PI));
                }
            }
            case WAVE -> {
                for (int j = 0; j < 3; j++) {
                    float f = Math.max(0, life - j * .09f), opacity = (1 - life * life) * (1 - j * .22f);
                    double r = 6.05 * f;
                    Vec3 last = null, crest = null;
                    for (int i = 0; i <= 40; i++) {
                        float t = i / 40f, a = (90 + e.angleOrRadius - 39f + 78 * t) * Mth.DEG_TO_RAD;
                        float swell = Mth.sin(t * Mth.PI);
                        Vec3 foot = polar(r, .18, a);
                        Vec3 top = polar(r - .28 * f, .32 + swell * (.80 + f * (.62 + .22 * Mth.sin(t * 22 - age))), a);
                        if (i > 0) {
                            m.quad(last, foot, top, crest, SUN, CREAM, .12f * opacity, swell * .54f * opacity);
                            m.beam(crest, top, cam, .16, SUN, .40f * swell * opacity);
                            m.beam(crest, top, cam, .072, CREAM, swell * opacity);
                            m.quad(crest, top, top.add(0, .46, 0), crest.add(0, .46, 0), SUN, SUN, .40f * opacity, 0);
                        }
                        if (i % 5 == 0 && j == 0) {
                            Vec3 sparkle = top.add(0, (age * .09 + i * .13) % 1, 0);
                            m.beam(sparkle.add(0, -.25, 0), sparkle.add(0, .25, 0), cam, .026, WHITE, swell * opacity);
                            m.beam(sparkle.subtract(polar(.18, 0, a + 1.57f)), sparkle.add(polar(.18, 0, a + 1.57f)), cam, .026, WHITE, swell * opacity);
                        }
                        last = foot;
                        crest = top;
                    }
                }
            }
            case REVIVE -> {
                // 24 格圣殿光瀑 + 双层法阵 + 随读条张开环抱遗体的半透明圣光双翼！
                octagram(m, 1.38, turn, .88f);
                octagram(m, 1.05, -turn, .76f);
                arc(m, 1.55, .09, life, -Mth.HALF_PI, CREAM, 1);
                m.wall(Vec3.ZERO, .62, .20, 0, 24, turn, 16, SUN, .54f, 0);
                m.wall(Vec3.ZERO, .19, .06, 0, 24, -turn, 12, CREAM, .92f, .06f);
                // 环抱遗体舒展的立体圣光双翼
                float wingOpen = .18f + .82f * SeventhSealVoteHud.smooth(life);
                Entity caster = world.getEntity(e.entityId);
                Vec3 relative = follow(e.entityId, partial, e.origin).subtract(e.origin);
                float facing = relative.horizontalDistanceSqr() < 1e-5 ? -e.angleOrRadius * Mth.DEG_TO_RAD
                        : (float) Math.atan2(-relative.x, -relative.z);
                for (int sign = -1; sign <= 1; sign += 2) {
                    for (int index = 0; index < 6; index++) {
                        double fan = index / 5.0;
                        Vec3 root = new Vec3(sign * .28, .42 + fan * .22, .12).yRot(facing);
                        Vec3 control = new Vec3(sign * (1.05 + wingOpen - fan * .24),
                                2.3 + .58 * wingOpen - fan * .92, .95 * (1 - wingOpen)).yRot(facing);
                        Vec3 tip = new Vec3(sign * (1.05 + wingOpen * 1.98 - fan * .56),
                                2.92 - fan * 2.05 + .14 * Mth.sin(age * .12f + index), 1.25 - 1.95 * wingOpen + fan * .44).yRot(facing);
                        Vec3 side = new Vec3(-sign * .38, 1, .62 - fan).yRot(facing);
                        feather(m, root, control, tip, side, .32 + .14 * wingOpen, SUN, .48f + .23f * life, 8);
                        feather(m, root, control.add(new Vec3(0, -.25, -.2).yRot(facing)),
                                root.lerp(tip, .82).add(new Vec3(0, -.29, -.22).yRot(facing)),
                                side, .29, 0xFFAE48, .36f, 6);
                    }
                }
                float yaw = caster == null ? e.angleOrRadius : caster.getViewYRot(partial);
                Vec3 forward = Vec3.directionFromRotation(0, yaw);
                Vec3 hand = relative.add(forward.scale(.42)).add(forward.cross(UP).scale(.28)).add(0, 1.12, 0);
                for (int i = 0; i < 6; i++) {
                    float a = i * Mth.PI / 3 + turn;
                    Vec3 ctrl = polar(1.42, 2.25 + .62 * Mth.sin(a), a);
                    Vec3 prev = Vec3.ZERO;
                    for (int j = 1; j <= 24; j++) {
                        float t = j / 24f;
                        Vec3 next = bezier(Vec3.ZERO, ctrl, hand, t);
                        float pulse = (age / 21 + i / 6f + 1 - t) % 1;
                        m.beam(prev, next, cam, .016 + .020 * (1 - pulse), i % 2 == 0 ? SUN : CREAM, .18f + .82f * (1 - pulse) * (1 - pulse));
                        prev = next;
                    }
                    if (i % 2 != 0) continue;
                    prev = polar(.62, 0, a);
                    for (int j = 1; j <= 48; j++) {
                        float t = j / 48f;
                        Vec3 next = polar(.62 - .38 * t, 24 * t, a + t * 16 + turn * 3);
                        m.beam(prev, next, cam, .032, SUN, .82f * (1 - t));
                        prev = next;
                    }
                }
                orb(m, hand, .12 + .24 * life, CREAM, .90f);
            }
            case BREAK -> {
                // 复苏折断：光翼碎成 28 片暗银飞羽与崩裂光环四散炸飞！
                float f = 1 - life;
                arc(m, 1.45, .07, e.angleOrRadius * f, 0, 0x8C93A3, fade);
                m.wall(Vec3.ZERO, .42, .92, 0, 1.8 * f, turn, 18, SUN, f, 0);
                m.wall(Vec3.ZERO, .75, .16, 1.8 + life * 5, 14, turn, 18, CREAM, f, 0);
                Vec3 pivot = new Vec3(0, 1.65, 0);
                m.ring(pivot, life * 4.2, .22, 0, turn, 40, CREAM, f);
                for (int i = 0; i < 28; i++) {
                    float a = i * 2.39996f;
                    Vec3 point = polar(life * (1.2 + i % 5 * .65), 1.65 + life * (1.2 + i % 4 * .7) - 3.4 * life * life, a);
                    Vec3 tip = point.add(polar(.32, .26 * Mth.sin(age + i), a + age * .52f));
                    Vec3 side = polar(.21, .12, a + age * .52f + 1.57f);
                    feather(m, point, point.lerp(tip, .5).add(0, .22, 0), tip.add(0, .36, 0), side,
                            .18, i % 3 == 0 ? 0xA8B0C4 : SUN, f, 4);
                    if (i % 4 == 0) m.halo(point, cam, .48, CREAM, f * f);
                }
                m.halo(pivot, cam, 2.8, SUN, f * f * .55f);
            }
            case SOUL_RING -> {
                float a = fade * (life > .85 ? .55f + .4f * Mth.cos(age * .6f) : 1);
                m.ring(Vec3.ZERO, .68, .058, .04, turn, 40, SUN, a);
                m.ring(Vec3.ZERO, .52, .028, .09, -turn, 32, CREAM, a);
                for (int i = 0; i < 3; i++) {
                    float angle = age * Mth.TWO_PI / 40 + i * Mth.TWO_PI / 3;
                    double y = .52 + .32 * Mth.sin(angle * 2);
                    orb(m, polar(.62, y, angle), .065, CREAM, a);
                    for (int j = 0; j < 7; j++)
                        m.beam(polar(.62, y, angle - j * .08f), polar(.62, y, angle - (j + 1) * .08f), cam, .020, SUN, a * (1 - j / 7f));
                }
                if (age < 20) {
                    float t = age / 20f;
                    shock(m, 6.2 * t, SUN, CREAM, 1 - t);
                    for (int i = 0; i < 10; i++) {
                        float u = i * Mth.PI / 10, v = (i + 1) * Mth.PI / 10;
                        m.wall(Vec3.ZERO, .75 * Mth.sin(u) * (1 - t), .75 * Mth.sin(v) * (1 - t),
                                .21 * i, .21, turn, 24, CREAM, 1 - t, (1 - t) * .72f);
                    }
                }
            }
            case SANCTUARY -> sanctuary(m, cam, age, turn, life);
            case TRACER -> judgementBeam(m, cam, e.target, age, life);
            case SHATTER -> {
                Vec3 axis = e.target.lengthSqr() < 1e-8 ? UP : e.target.normalize();
                Vec3 u = axis.cross(Math.abs(axis.y) > .9 ? new Vec3(1, 0, 0) : UP).normalize();
                Vec3 v = axis.cross(u);
                for (int i = 0; i < 56; i++) {
                    float a = i * Mth.PI / 28 + turn, b = a + Mth.PI / 28;
                    Vec3 d = u.scale(Mth.cos(a)).add(v.scale(Mth.sin(a)));
                    Vec3 n = u.scale(Mth.cos(b)).add(v.scale(Mth.sin(b)));
                    double r = .18 + 1.85 * life;
                    m.beam(d.scale(r), n.scale(r), cam, .042, BLUE, fade);
                    m.beam(d.scale(.74 * r), n.scale(.74 * r), cam, .028, RED, fade);
                    if (i % 4 != 0) continue;
                    Vec3 at = d.scale(r * (1 + i % 3 * .28)).subtract(axis.scale(.36 * life));
                    Vec3 side = axis.cross(d).scale(.11), tip = d.scale(.29);
                    m.quad(at.subtract(tip), at.add(side), at.add(tip), at.subtract(side), BLUE, WHITE, fade, .74f * fade);
                    Vec3 bend = d.scale(.54 * r).add(side);
                    m.beam(Vec3.ZERO, bend, cam, .022, BLUE, fade);
                    m.beam(bend, at, cam, .014, WHITE, fade);
                }
            }
            case DAWN_DOMINION -> dominion(m, cam, age, Math.min(1, (e.duration - age) / 16));
            case DAWN_PILLAR -> pillar(m, cam, age, turn, Math.min(1, (e.duration - age) / 14));
            case SACRIFICE_BOLT -> sacrifice(m, e, cam, age, life, fade);
            default -> {}
        }
    }

    private static Vec3 radial(Vec3 u, Vec3 v, double angle) {
        return u.scale(Math.cos(angle)).add(v.scale(Math.sin(angle)));
    }

    private static void glassImpact(Mesh m, Vec3 center, Vec3 u, Vec3 v, float fade, float heat) {
        for (int i=0; i<32; i++) {
            double angle = i*Math.PI/16;
            Vec3 dir = radial(u,v,angle), next = radial(u,v,angle+Math.PI/16);
            m.quad(center,center,center.add(dir.scale(.065)),center.add(next.scale(.065)),
                    WHITE,0xB6DEFF,fade,.28f*fade);
            for (int j=0; j<2; j++) {
                if ((i+3*j)%7 < 2) continue;
                double radius = .085 + .065*j;
                Vec3 a = center.add(dir.scale(radius+.012*Math.sin(i*5)));
                Vec3 b = center.add(next.scale(radius+.012*Math.sin((i+1)*5)));
                m.beam(a,b,Vec3.ZERO,.004,0xDCF2FF,.68f*fade);
                m.beam(a,b,Vec3.ZERO,.009,j==0 ? BLUE : RED,.36f*heat);
            }
            if (i%4 != 0) continue;
            Vec3 prev = center;
            for (int j=1; j<=5; j++) {
                Vec3 point = center.add(radial(u,v,angle+.14*Math.sin(i+j*4))
                        .scale(j*(.044+.012*Math.cos(i))));
                m.beam(prev,point,Vec3.ZERO,.009-.0013*j,0xE6F7FF,fade);
                prev = point;
            }
        }
    }

    private static void judgementBeam(Mesh m, Vec3 cam, Vec3 end, float age, float life) {
        double length = end.length();
        if (length < .001) return;
        Vec3 axis = end.normalize();
        Vec3 u = axis.cross(Math.abs(axis.y)>.9 ? new Vec3(1,0,0) : UP).normalize(), v = axis.cross(u);
        Vec3 side = axis.cross(cam).normalize();
        if (side.lengthSqr()<.001) side = u;
        float flash = Math.max(0,1-age/6);
        tracerLayer(m,end,side,.068+.13*life,0xFA1459,.62f*(1-life)*(1-life));
        if (flash <= 0) return;
        tracerLayer(m,end,side,.033,0xFF7425,flash);
        tracerLayer(m,end,side,.013,0xFFFFF4,flash);
        int steps = Mth.clamp((int)Math.ceil(length*6),8,180);
        for (int j=0; j<2; j++) {
            int color = j==0 ? BLUE : 0xFF174D;
            Vec3 prev = Vec3.ZERO;
            for (int i=1; i<=steps; i++) {
                double t = (double)i/steps, distance = t*length;
                double angle = distance*4.6 + age*2.4 + j*Math.PI;
                double radius = (.064+.025*Math.sin(i*13+age*8))*Math.min(1,distance/.42);
                Vec3 point = i==steps ? end : end.scale(t).add(radial(u,v,angle).scale(radius));
                m.beam(prev,point,cam,.009,color,flash*(float)Math.min(1,(distance-length/steps)/.42));
                prev = point;
            }
            double offset = length*(j==0 ? .22 : .48);
            if (offset < 1.6) continue;
            Vec3 center = axis.scale(offset);
            double radius = .12 + age*.046;
            for (int i=0; i<32; i++) {
                Vec3 a = center.add(radial(u,v,i*Math.PI/16).scale(radius));
                Vec3 b = center.add(radial(u,v,(i+1)*Math.PI/16).scale(radius));
                m.beam(a,b,cam,.012,color,flash);
            }
        }
    }

    private static void tracerLayer(Mesh m, Vec3 end, Vec3 side, double width, int color, float alpha) {
        Vec3 edge = side.scale(width);
        Vec3 ramp = end.normalize().scale(Math.min(.42,end.length()));
        m.quad(edge.scale(-1),edge,ramp.add(edge),ramp.subtract(edge),color,color,0,alpha);
        m.quad(ramp.subtract(edge),ramp.add(edge),end.add(edge),end.subtract(edge),color,color,alpha,alpha);
    }

    private static int theme(int knight) {
        return ApocalypseClient.SEAL_COLORS[knight];
    }

    static final class Mesh {
        private PoseStack.Pose pose;
        private final VertexConsumer vertices;

        Mesh(PoseStack.Pose pose, VertexConsumer vertices) {
            this.pose = pose;
            this.vertices = vertices;
        }

        void ribbon(Vec3 start, Vec3 end, Vec3 startWing, Vec3 endWing, int ridge, int edge, float alpha) {
            quad(start, end, end.add(endWing), start.add(startWing), ridge, edge, alpha, 0);
            quad(start, end, end.subtract(endWing), start.subtract(startWing), ridge, edge, alpha, 0);
        }

        void flare(Vec3 start, Vec3 end, Vec3 camera, double width, int ridge, int edge, float alpha) {
            Vec3 span = end.subtract(start).cross(camera.subtract(start)).normalize().scale(width);
            ribbon(start, end, span, span, ridge, edge, alpha);
        }

        void halo(Vec3 center, Vec3 camera, double radius, int color, float alpha) {
            Vec3 normal = camera.subtract(center).normalize();
            Vec3 side = normal.cross(Math.abs(normal.y) > .95 ? new Vec3(1, 0, 0) : UP).normalize().scale(radius);
            Vec3 vertical = normal.cross(side);
            Vec3 last = center.add(side);
            for (int index = 1; index <= 8; index++) {
                Vec3 next = center.add(radial(side, vertical, index * Mth.PI / 4));
                quad(center, center, last, next, color, color, alpha, 0);
                last = next;
            }
        }

        void ring(Vec3 center, double radius, double width, double y, float angle, int sides, int color, float alpha) {
            double innerRadius = Math.max(0, radius - width);
            for (int i = 0; i < sides; i++) {
                float a = angle + i * Mth.TWO_PI / sides;
                float b = angle + (i + 1) * Mth.TWO_PI / sides;
                quad(center.add(polar(innerRadius, y, a)), center.add(polar(innerRadius, y, b)),
                        center.add(polar(radius, y, b)), center.add(polar(radius, y, a)), color, color, alpha * 0.35F, alpha);
            }
        }

        void wall(Vec3 center, double bottom, double top, double y, double height, float angle, int sides,
                  int color, float lowerAlpha, float upperAlpha) {
            for (int i = 0; i < sides; i++) {
                float a = angle + i * Mth.TWO_PI / sides;
                float b = angle + (i + 1) * Mth.TWO_PI / sides;
                quad(center.add(polar(bottom, y, a)), center.add(polar(bottom, y, b)),
                        center.add(polar(top, y + height, b)), center.add(polar(top, y + height, a)),
                        color, color, lowerAlpha, upperAlpha);
            }
        }

        void beam(Vec3 from, Vec3 to, Vec3 camera, double width, int color, float alpha) {
            Vec3 direction = to.subtract(from);
            if (direction.lengthSqr() < 1e-8 || alpha <= 0 || width <= 0) return;
            Vec3 side = direction.cross(camera.subtract(from));
            if (side.lengthSqr() < 1e-8)
                side = direction.cross(direction.horizontalDistanceSqr() < 1e-8 ? new Vec3(1, 0, 0) : UP);
            side = side.normalize().scale(width);
            quad(from.subtract(side), to.subtract(side), to.add(side), from.add(side), color, color, alpha, alpha);
        }

        void flatLine(Vec3 from, Vec3 to, double width, int color, float alpha) {
            Vec3 direction = to.subtract(from);
            if (direction.horizontalDistanceSqr() < 1e-8) return;
            Vec3 offset = direction.cross(UP).normalize().scale(width);
            quad(from.subtract(offset), to.subtract(offset), to.add(offset), from.add(offset), color, color, alpha, alpha);
        }

        void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int lower, int upper, float lowerAlpha, float upperAlpha) {
            vertex(a, lower, lowerAlpha);
            vertex(b, lower, lowerAlpha);
            vertex(c, upper, upperAlpha);
            vertex(d, upper, upperAlpha);
        }

        void vertex(Vec3 v, int color, float alpha) {
            vertices.addVertex(pose, (float) v.x, (float) v.y, (float) v.z)
                    .setColor(color >> 16 & 255, color >> 8 & 255, color & 255,
                            Mth.clamp(Math.round(255F * alpha), 0, 255));
        }
    }

    private record Effect(Kind kind, Vec3 origin, long start, int duration, int knight, float angleOrRadius,
                          int entityId, Vec3 target, boolean preview) { }

    private record Zone(long until, float radius) { }
}
