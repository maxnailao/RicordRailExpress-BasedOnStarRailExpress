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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import org.agmas.noellesroles.game.apocalypse.HookPhase;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ApocalypseWorldRenderer {
    enum Kind { AWAKENING, SLASH, PULSE, DEVOUR, DIGEST, REAP, RAGE, SOULBURN,
        MOURNING, PRESSURE, WAVE, REVIVE, BREAK, SANCTUARY, SOUL_RING, TRACER, SHATTER, JUDGE_EXECUTE, GAVEL, CHAIN_BOLT, CHAIN_BIND, SACRIFICE_BOLT, DAWN_PILLAR, DAWN_DOMINION }

    private static final int WHITE = 0xFFF7FDFF;
    private static final int GOLD = 0xFFFFCC68;
    private static final int VOID = 0xFF482078;
    private static final int SEGMENTS = 40;

    private static final RenderType DARK_SOLID = RenderType.create("apocalypse_dark_iron", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 16_384, false, false, RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setOutputState(RenderStateShard.WEATHER_TARGET)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .createCompositeState(false));

    // Reuse lightning's additive blend and keep depth testing without writing depth into other translucent effects.
    private static final RenderType GLOW = RenderType.create("apocalypse_glow", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 16_384, false, false, RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                    .setOutputState(RenderStateShard.WEATHER_TARGET)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .createCompositeState(false));

    // AFTER_TRANSLUCENT runs after the shared world consumers have been flushed.
    private static final MultiBufferSource.BufferSource BUFFER = MultiBufferSource.immediate(new ByteBufferBuilder(16_384));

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
        ApocalypseRifts.clear();
        world = level;
    }

    // 服务端冻结世界时仍按演出时钟推进，避免校时包把圣阵退回到破印前。
    private static boolean seventh(Kind kind) {
        return kind==Kind.DAWN_DOMINION || kind==Kind.DAWN_PILLAR || kind==Kind.SACRIFICE_BOLT;
    }

    private static float elapsed(Effect e,long ticks,float partial) {
        return seventh(e.kind) ? (net.minecraft.Util.getMillis()-e.start)/50f : ticks-e.start+partial;
    }

    static void tick(ClientLevel level) {
        ApocalypseRifts.tick(level);
        long time = level.getGameTime();
        decals.removeIf(d -> time-d.start>=100);
        hooks.values().removeIf(hook -> time >= hook.start + hook.duration);
        for (HookVisual hook : hooks.values()) ApocalypseParticles.tickHook(level, hook, time - hook.start);
        if (DualityHud.paused() || SeventhSealVoteHud.silentVote()) effects.replaceAll(e ->
                e.knight < 4 || seventh(e.kind) ? e :
                new Effect(e.kind,e.origin,e.start+1,e.duration,e.knight,e.angleOrRadius,e.entityId,e.target,e.preview));
        if (SeventhSealVoteHud.ashes()) for (var e : effects) {
            if (e.kind==Kind.SACRIFICE_BOLT && elapsed(e,time,0)<22) ApocalypseParticles.smoke(e.origin);
        }
        effects.removeIf(effect -> elapsed(effect,time,0) >= effect.duration());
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
        if (effects.size()+hooks.size()+mists.size()+famineAuras.size() < 24) return;
        if (effects.size()>1 && effects.getFirst().kind==Kind.DAWN_DOMINION) effects.remove(1);
        else if (!effects.isEmpty() && effects.getFirst().kind!=Kind.DAWN_DOMINION) effects.removeFirst();
        else if (!mists.isEmpty()) mists.remove(mists.keySet().iterator().next());
        else if (!famineAuras.isEmpty()) famineAuras.remove(famineAuras.keySet().iterator().next());
        else hooks.remove(hooks.keySet().iterator().next());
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
                || decals.isEmpty() && hooks.isEmpty() && effects.isEmpty() && mists.isEmpty() && famineAuras.isEmpty() && !ApocalypseRifts.hasRifts()) return;
        Vec3 camera = context.camera().getPosition();
        PoseStack matrices = context.matrixStack();
        float partial = context.tickCounter().getGameTimeDeltaPartialTick(false);
        long ticks = world.getGameTime();
        float rotation = (ticks % 4800 + partial) * (Mth.TWO_PI / 120F);
        renderHooks(matrices, camera, partial, DARK_SOLID);
        darkChains(matrices, camera, ticks, partial);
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
                new Mesh(matrices.last(), BUFFER.getBuffer(DARK_SOLID)), camera, ticks, partial, false);
        BUFFER.endBatch(DARK_SOLID);
        renderHooks(matrices, camera, partial, GLOW);
        var vertices = BUFFER.getBuffer(GLOW);
        var mesh = new Mesh(matrices.last(), vertices);
        ApocalypseRifts.render(mesh, camera, ticks, partial, true);
        for (Effect effect : effects) {
            float age = elapsed(effect,ticks,partial);
            if (age < 0 || age >= effect.duration()) continue;
            Vec3 origin = follows(effect.kind())
                    ? follow(effect.entityId(), partial, effect.origin()) : effect.origin();
            if (origin.distanceToSqr(camera) > 88 * 88) continue;
            matrices.pushPose();
            try {
                moveToCamera(matrices, origin, camera);
                mesh.pose = matrices.last();
                float life = age / effect.duration();
                int color = theme(effect.knight());
                if (effect.knight() >= 4) dual(mesh, effect, camera.subtract(origin), age, life, partial);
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
                    float t = Mth.clamp((age - delay) / (duration - delay), 0F, 1F);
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
            float life = age / hook.duration;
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
                        : 0.62 + 0.53 * Math.pow(Math.max(0, 1 - age / hook.latch), 3);
                for (int sign = -1; sign <= 1; sign += 2) {
                    shackle(end, sign, radius, release ? life : 0, fade);
                    if (caught && glow) strand(end, right.scale(sign), age);
                }
            }
        }

        void link(Vec3 center, Vec3 tangent, Vec3 side, int index, double scale, float fade) {
            Vec3 axis = tangent.normalize();
            Vec3 normal = axis.cross(side).normalize();
            Vec3 span = (index & 1) == 0 ? normal.cross(axis) : normal;
            Vec3 half = axis.scale(0.235 * scale);
            Vec3 width = span.scale(0.092 * scale);
            Vec3 a = center.subtract(half).subtract(width), b = center.add(half).subtract(width);
            Vec3 c = center.add(half).add(width), d = center.subtract(half).add(width);
            if (glow) {
                mesh.beam(a, b, camera, 0.006 * scale, CYAN, 0.42F * fade);
                mesh.beam(c, d, camera, 0.005 * scale, theme(3), 0.36F * fade);
                return;
            }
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
                || kind == Kind.CHAIN_BIND || kind == Kind.PRESSURE;
    }

    private static final int SUN = 0xF4C860, CREAM = 0xFFF6E0, RED = 0xC81E32, BLUE = 0x2E7BFF;

    private static void darkChains(PoseStack poses, Vec3 camera, long ticks, float partial) {
        for (var e : effects) {
            boolean bind = e.kind == Kind.CHAIN_BIND;
            if (!bind && !(e.kind == Kind.AWAKENING && e.knight == 5)) continue;
            float age = ticks-e.start+partial;
            Vec3 origin = bind ? follow(e.entityId,partial,e.origin) : e.origin;
            if (origin.distanceToSqr(camera)>88*88 || age<0 || age>=e.duration) continue;
            poses.pushPose();
            try {
                moveToCamera(poses,origin,camera);
                Mesh m = new Mesh(poses.last(), BUFFER.getBuffer(DARK_SOLID));
                ChainMesh chain = new ChainMesh(m,camera.subtract(origin),false);
                float fade = Math.min(1,(e.duration-age)/6);
                if (bind) {
                    for (int sign=-1; sign<=1; sign+=2)
                        chain.shackle(new Vec3(0,.96,0),sign,.58,Math.max(0,1-fade),fade);
                } else {
                    double r = .68 + 2.36*Math.exp(-age*.16);
                    int n = 2*Mth.clamp(Mth.ceil(r*7),8,24);
                    for (int i=0; i<n; i++) {
                        float a = age*.062f+Mth.TWO_PI*i/n;
                        chain.link(polar(r,.28,a),polar(1,0,a+Mth.HALF_PI),UP,i,16*r/n,fade);
                    }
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
            m.flatLine(u,v,.085,color,.32f*alpha);
            m.flatLine(u,v,.032,color,alpha);
            m.flatLine(u,v,.012,WHITE,alpha);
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
            m.flatLine(root,tip,.035,ink,alpha);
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

    private static void wings(Mesh m, Vec3 cam, float yaw, float age, float open, float alpha) {
        float breath=Mth.sin(age*.18f), facing=-yaw*Mth.DEG_TO_RAD;
        for (int side=-1; side<=1; side+=2) {
            for (int i=0;i<12;i++) {
                boolean upper=i<7;
                double f=upper ? i/6. : (i-7)/4.;
                double rise=age*.014+.09*breath;
                Vec3 root=new Vec3(side*.18,1.36+rise,-.17).yRot(facing);
                double span=(upper ? 3.2-.76*f : 2.39-1.26*f)*open;
                double y=upper ? 3.86-2.17*f : 1.59-1.36*f;
                Vec3 tip=new Vec3(side*span,y+rise+.25*breath,-.82-.36*breath-f*.38).yRot(facing);
                Vec3 ctrl=new Vec3(side*span*.56,(upper ? 3.42 : 2.04)-f*.52+rise,-.11).yRot(facing);
                Vec3 prev=root, width=Vec3.ZERO;
                for (int j=1;j<=10;j++) {
                    float t=j*.1f;
                    Vec3 point=bezier(root,ctrl,tip,t);
                    Vec3 across=new Vec3(.09*side*(y-1.4),-.205,.095).scale(Mth.sin(t*Mth.PI)*open).yRot(facing);
                    for (int d=-1;d<=1;d+=2)
                        m.quad(prev,point,point.add(across.scale(d)),prev.add(width.scale(d)),
                                CREAM,upper ? SUN : 0xFFB77A,.53f*alpha,.025f*alpha);
                    m.beam(prev,point,cam,.016*(1-.68*t),CREAM,alpha);
                    width=across;
                    prev=point;
                }
            }
        }
    }

    private static void orb(Mesh m, Vec3 center, double r, int ink, float alpha) {
        for (int i=0;i<6;i++) {
            float a=i*Mth.PI/6, b=(i+1)*Mth.PI/6;
            m.wall(center,r*Mth.sin(a),r*Mth.sin(b),-r*Mth.cos(a),r*(Mth.cos(a)-Mth.cos(b)),
                    0,16,ink,alpha*.46f,alpha*.46f);
        }
        m.wall(center,r*.36,0,0,r*.81,0,12,WHITE,alpha,.18f*alpha);
        m.wall(center,0,r*.36,-r*.81,r*.81,0,12,WHITE,.18f*alpha,alpha);
    }

    private static void dualAwakening(Mesh m, Effect e, Vec3 cam, float age, float turn, float fade) {
        boolean soul=e.knight==4;
        int ink=soul ? SUN : RED;
        float open=Mth.sin(Math.min(1,age/16)*Mth.HALF_PI);
        double h=18*(1-Math.exp(-age*.42));
        m.wall(Vec3.ZERO,1.08,.36,0,h,turn,12,ink,.31f*fade,0);
        m.wall(Vec3.ZERO,.64,.19,0,h,-2*turn,8,soul ? 0xFFBD85 : RED,.47f*fade,.04f*fade);
        m.wall(Vec3.ZERO,.235,.04,0,h,turn,12,CREAM,.91f*fade,.12f*fade);
        if (age<22) {
            float f=age/22;
            double r=8.5*(1-(1-f)*(1-f));
            shock(m,r,ink,soul ? CREAM : BLUE,1-f);
            if (!soul) for (int i=0;i<48;i++) {
                float a=i*Mth.PI/24;
                electric(m,cam,polar(r,.5+.33*Mth.sin(i*17+age),a),
                        polar(r,.5+.33*Mth.sin((i+1)*17+age),a+Mth.PI/24),1-f);
            }
        }
        if (soul) {
            octagram(m,2.65*open,turn,fade);
            octagram(m,2.13*open,-turn,fade);
            arc(m,2.8*open,.08,1,turn,SUN,fade);
            orbitMarks(m,2.98*open,.12,turn,16,CREAM,fade);
            wings(m,cam,e.angleOrRadius,age,open,fade*open);
        } else {
            for (int i=0;i<4;i++) bolt(m,cam,new Vec3(0,h,0),Vec3.ZERO,(int)age/2+i*97,true,
                    i*Mth.HALF_PI+age*.25f,fade);
            float step=(int)(age/6)*Mth.PI/6;
            gear(m,2.74,step,RED,fade);
            gear(m,2.13,-step+Mth.PI/12,BLUE,fade);
        }
    }

    static void clearSeventh() {
        effects.removeIf(e -> seventh(e.kind));
    }

    private static void dominion(Mesh m, Vec3 cam, float age, float fade) {
        float turn=age*.012f, p=Math.min(1,age/90), burst=Math.max(0,age-90);
        float a=fade*Math.min(1,age/12)*Math.max(0,1-burst/28);
        if (a>0) {
            for (int d=-1;d<=1;d+=2) {
                double r=d>0?18:14.8;
                m.ring(Vec3.ZERO,r,.12,d*.22,d*turn,48,GOLD,a);
                m.wall(Vec3.ZERO,r,r-.16,d*.22,.66,d*turn,48,CREAM,.38f*a,0);
                for (int i=0;i<48;i++) {
                    float b=d*turn+i*Mth.TWO_PI/48;
                    Vec3 u=polar(r-.42,d*.22,b);
                    m.flatLine(u,polar(r-.42,d*.22,b+.093f),.09,WHITE,.83f*a);
                    m.flatLine(u,polar(r-.94,d*.22,b+.026f),.06,GOLD,a);
                }
            }
            for (int i=0;i<24;i++) {
                Vec3 c=polar(16.2,0,turn+i*Mth.TWO_PI/24);
                m.wall(c,0,.33,-.62,.62,turn,4,GOLD,0,a);
                m.wall(c,.33,0,0,.62,turn,4,WHITE,a,0);
            }
            for (int i=0;i<7;i++) {
                float b=-turn+i*Mth.TWO_PI/7;
                Vec3 u=polar(14,.18,b), v=polar(14,.18,b+3*Mth.TWO_PI/7);
                m.flatLine(u,v,.45,GOLD,.23f*a);
                m.beam(u,v,cam,.16,GOLD,.64f*a);
                m.flatLine(u,v,.075,WHITE,a);
            }
            if (age<90) for (int i=0;i<6;i++) {
                float b=i*Mth.TWO_PI/6+p+6*p*p*p;
                Vec3 c=polar(16-13.5*p*p,.6*Mth.sin(3*b),b);
                int ink=ApocalypseClient.SEAL_COLORS[i];
                m.wall(c,.61,.2,-6,12,b,8,ink,.08f*a,.46f*a);
                m.beam(c.add(0,-5,0),c.add(0,6,0),cam,.11,ink,a);
                m.wall(c,0,.84,-1.55,1.55,b*3,4,ink,.2f*a,a);
                m.wall(c,.84,0,0,1.55,b*3,4,i==5?BLUE:WHITE,a,.35f*a);
                m.ring(c,1.2,.085,0,b,6,ink,a);
            }
        }
        if (age<90) return;
        float wave=Math.min(1,burst/24);
        shock(m,24*wave,GOLD,WHITE,1-wave);
        m.wall(Vec3.ZERO,1.75,.42,-16,44,turn,24,GOLD,.23f*fade,.04f*fade);
        m.wall(Vec3.ZERO,.45,.22,-16,44,-turn,12,WHITE,.8f*fade,.25f*fade);
        for (int i=0;i<14;i++) {
            float b=i*Mth.TWO_PI/14+turn*.25f;
            Vec3 tip=polar(19,5+4*(i%2),b);
            m.quad(Vec3.ZERO,Vec3.ZERO,tip.add(polar(2,2,b+1.57f)),tip,CREAM,GOLD,.37f*fade,0);
            m.beam(Vec3.ZERO,tip,cam,.09,CREAM,.55f*fade);
            m.wall(tip,.48,.06,-20,24,b,6,GOLD,.24f*fade,0);
        }
    }

    private static void pillar(Mesh m,float age,float turn,float fade) {
        double h=34*Math.min(1,age/6);
        m.wall(Vec3.ZERO,.85,.25,0,h,turn,12,GOLD,.23f*fade,.025f*fade);
        m.wall(Vec3.ZERO,.47,.16,0,h,-turn,10,CREAM,.37f*fade,.08f*fade);
        m.wall(Vec3.ZERO,.17,.04,0,h,turn,8,WHITE,.89f*fade,.24f*fade);
        for (int d=0;d<2;d++) {
            Vec3 prev=polar(.84,0,d*Mth.PI-turn*2);
            for (int i=1;i<=48;i++) {
                Vec3 next=polar(.84-i*.009,h*i/48,d*Mth.PI-turn*2+i*.36f);
                m.flatLine(prev,next,.041,d==0?WHITE:GOLD,fade*(1-i/55f));
                prev=next;
            }
        }
        octagram(m,1.78,turn,fade);
        octagram(m,1.31,-turn,fade);
        if (age<20) shock(m,age*.25,GOLD,WHITE,1-age/20);
    }

    private static void lightning(Mesh m,Vec3 cam,Vec3 from,Vec3 to,double width,float alpha) {
        m.beam(from,to,cam,width*4,RED,.38f*alpha);
        m.beam(from,to,cam,width*1.9,0xff6121,.83f*alpha);
        m.beam(from,to,cam,width,WHITE,alpha);
    }

    private static void sacrifice(Mesh m,Effect e,Vec3 cam,float age,float life,float fade) {
        float arc=Math.max(0,1-age/12);
        if (arc>0) {
            var random=new java.util.Random(e.origin.hashCode()+(int)age/2);
            Vec3 prev=Vec3.ZERO;
            for (int i=1;i<=28;i++) {
                Vec3 next=new Vec3(random.nextDouble()-.5,i,random.nextDouble()-.5);
                lightning(m,cam,prev,next,.085,arc);
                if (i%7==0 && i<28) {
                    Vec3 branch=next;
                    float a=random.nextFloat()*Mth.TWO_PI;
                    for (int j=0;j<8;j++) {
                        Vec3 tip=branch.add(polar(.62,-.7,a+random.nextFloat()*2-1));
                        lightning(m,cam,branch,tip,.042,arc*(1-j/9f));
                        branch=tip;
                    }
                }
                prev=next;
            }
        }
        shock(m,6*life,RED,0xff6820,fade);
        shock(m,3.7*life,0xff441c,WHITE,fade);
        for (int i=0;i<8;i++) {
            float b=i*Mth.PI/4;
            Vec3 c=polar((3+i%3)*life,.14+(8+i%4)*life*(1-life),b);
            Vec3 u=polar(.28*Mth.cos(age*.34f+i),.28*Mth.sin(age*.34f+i),b);
            Vec3 v=polar(.095,0,b+Mth.HALF_PI);
            m.quad(c.subtract(u),c.add(v),c.add(u),c.subtract(v),0xff3716,0x340615,fade,fade);
            m.beam(c.add(v),c.add(u),cam,.028,0xff814a,fade);
        }
        m.wall(Vec3.ZERO,.71,.16,0,7,age*.13f,16,RED,.51f*fade,0);
    }

    private static void dual(Mesh m, Effect e, Vec3 cam, float age, float life, float partial) {
        float fade = Math.min(1,(1-life)*3), turn = age*.045f;
        switch (e.kind) {
            case AWAKENING -> dualAwakening(m,e,cam,age,turn,fade);
            case PRESSURE -> {
                float pulse=(age%28)/28;
                for (int i=0;i<16;i++) {
                    float a=turn+i*Mth.PI/8;
                    int ink=i%2==0 ? RED : BLUE;
                    double y=1.06+.22*Mth.sin(a);
                    Vec3 at=polar(.76,y,a), tip=polar(.94,y+.12,a+.15f);
                    m.quad(at,polar(.76,y,a+.39f),polar(.9,y+.11,a+.32f),tip,0x341625,ink,fade,fade);
                    m.beam(at,polar(.76,1.06+.22*Mth.sin(a+.393f),a+.393f),cam,.046,ink,fade);
                    if (i%2==0) for (int j=0;j<6;j++) {
                        Vec3 link=at.add(0,-j*.11,0);
                        m.beam(link,link.add(0,-.09,0),cam,.025,0x433D54,fade*(1-j/7f));
                    }
                }
                shock(m,1.28*pulse,RED,BLUE,.46f*fade*(1-pulse));
            }
            case MOURNING -> {
                octagram(m,.73,turn,.54f);
                octagram(m,.57,-turn,life);
                arc(m,.83,.14,life,-Mth.HALF_PI,SUN,1);
                arc(m,.89,.11,life,-Mth.HALF_PI,CREAM,.63f);
                Vec3 soul=new Vec3(0,.82+.08*Mth.sin(age*.14f),0);
                orb(m,soul,.105+.094*life,CREAM,fade);
                Vec3 chest=follow(e.entityId,partial,e.origin).subtract(e.origin).add(0,1.25,0);
                for (int i=0;i<6;i++) {
                    float t=(age/32+i/6f)%1;
                    Vec3 at=bezier(soul,polar(.78,1.78,i*2.4f),chest,t);
                    m.beam(at,at.add(.04,.1,0),cam,.026,SUN,Mth.sin(t*Mth.PI));
                }
            }
            case WAVE -> {
                for (int j=0;j<3;j++) {
                    float f=Math.max(0,life-j*.09f), opacity=(1-life*life)*(1-j*.22f);
                    double r=.5+6*f;
                    Vec3 last=null, crest=null;
                    for (int i=0;i<=40;i++) {
                        float t=i/40f, a=(90+e.angleOrRadius-37.5f+75*t)*Mth.DEG_TO_RAD;
                        float swell=Mth.sin(t*Mth.PI);
                        Vec3 foot=polar(r,.09,a);
                        Vec3 top=polar(r-.27,.28+swell*(1.36+.24*Mth.sin(t*22-age)),a);
                        if (i>0) {
                            m.quad(last,foot,top,crest,SUN,CREAM,.09f*opacity,swell*.49f*opacity);
                            m.beam(crest,top,cam,.14,SUN,.36f*swell*opacity);
                            m.beam(crest,top,cam,.065,CREAM,swell*opacity);
                            m.quad(crest,top,top.add(0,.4,0),crest.add(0,.4,0),SUN,SUN,.36f*opacity,0);
                        }
                        if (i%5==0 && j==0) {
                            Vec3 sparkle=top.add(0,(age*.09+i*.13)%1,0);
                            m.beam(sparkle.add(0,-.23,0),sparkle.add(0,.23,0),cam,.024,WHITE,swell*opacity);
                            m.beam(sparkle.subtract(polar(.16,0,a+1.57f)),sparkle.add(polar(.16,0,a+1.57f)),cam,.025,WHITE,swell*opacity);
                        }
                        last=foot;
                        crest=top;
                    }
                }
            }
            case REVIVE -> {
                octagram(m,1.05,turn,.82f);
                octagram(m,.84,-turn,.7f);
                arc(m,1.26,.09,life,-Mth.HALF_PI,CREAM,1);
                m.wall(Vec3.ZERO,.48,.16,0,14,turn,16,SUN,.5f,0);
                m.wall(Vec3.ZERO,.14,.05,0,14,-turn,12,CREAM,.86f,.04f);
                Vec3 hand=follow(e.entityId,partial,e.origin).subtract(e.origin).add(.28,1.12,0);
                for (int i=0;i<6;i++) {
                    float a=i*Mth.PI/3+turn;
                    Vec3 ctrl=polar(1.23,2.02+.58*Mth.sin(a),a);
                    Vec3 prev=Vec3.ZERO;
                    for (int j=1;j<=24;j++) {
                        float t=j/24f;
                        Vec3 next=bezier(Vec3.ZERO,ctrl,hand,t);
                        float pulse=(age/21+i/6f+1-t)%1;
                        m.beam(prev,next,cam,.014+.017*(1-pulse),i%2==0 ? SUN : CREAM,.15f+.84f*(1-pulse)*(1-pulse));
                        prev=next;
                    }
                    if (i%2!=0) continue;
                    prev=polar(.48,0,a);
                    for (int j=1;j<=48;j++) {
                        float t=j/48f;
                        Vec3 next=polar(.48-.29*t,14*t,a+t*14+turn*3);
                        m.beam(prev,next,cam,.026,SUN,.78f*(1-t));
                        prev=next;
                    }
                }
                orb(m,hand,.1+.21*life,CREAM,.85f);
            }
            case BREAK -> {
                float f=1-life;
                arc(m,1.2,.07,e.angleOrRadius*f,0,0x8C93A3,fade);
                m.wall(Vec3.ZERO,.32,.73,0,1.45*f,turn,18,SUN,f,0);
                m.wall(Vec3.ZERO,.61,.14,1.45+life*4,10,turn,18,CREAM,f,0);
                Vec3 pivot=new Vec3(0,1.46,0);
                m.ring(pivot,life*3,.18,0,turn,40,CREAM,f);
                for (int i=0;i<18;i++) {
                    float a=i*2.4f;
                    Vec3 point=polar(life*(1+i%4*.56),1.46+life*(1+i%3)-3*life*life,a);
                    Vec3 tip=point.add(polar(.24,.21*Mth.sin(age+i),a+age*.49f));
                    Vec3 side=polar(.075,.05,a+age*.49f+1.57f);
                    m.quad(point,point.add(side),tip,point.subtract(side),SUN,CREAM,f,f*.46f);
                    m.beam(point,tip,cam,.018,WHITE,f);
                    m.beam(point,point.subtract(polar(.38,.16-life*.52,a)),cam,.024,SUN,f*.5f);
                    m.beam(pivot,pivot.add(polar(1.52,Mth.sin(i*7)*1.2,a)),cam,.034,CREAM,f*f);
                }
            }
            case SOUL_RING -> {
                float a=fade*(life>.85 ? .55f+.4f*Mth.cos(age*.6f) : 1);
                m.ring(Vec3.ZERO,.61,.052,.04,turn,40,SUN,a);
                m.ring(Vec3.ZERO,.48,.023,.09,-turn,32,CREAM,a);
                for (int i=0;i<3;i++) {
                    float angle=age*Mth.TWO_PI/40+i*Mth.TWO_PI/3;
                    double y=.49+.28*Mth.sin(angle*2);
                    orb(m,polar(.56,y,angle),.055,CREAM,a);
                    for (int j=0;j<7;j++)
                        m.beam(polar(.56,y, angle-j*.08f),polar(.56,y,angle-(j+1)*.08f),cam,.017,SUN,a*(1-j/7f));
                }
                if (age<18) {
                    float t=age/18;
                    shock(m,5*t,SUN,CREAM,1-t);
                    for (int i=0;i<10;i++) {
                        float u=i*Mth.PI/10, v=(i+1)*Mth.PI/10;
                        m.wall(Vec3.ZERO,.65*Mth.sin(u)*(1-t),.65*Mth.sin(v)*(1-t),
                                .19*i,.19,turn,24,CREAM,1-t,(1-t)*.68f);
                    }
                }
            }
            case SANCTUARY -> {
                double radius=DualityHud.radius();
                float a=life>.833f ? (1-life)*6*(.6f+.4f*Mth.sin(age*.7f)) : 1;
                octagram(m,radius-.68,turn*.12f,a);
                for (int j=0;j<2;j++) {
                    double r=radius-j*.83;
                    m.ring(Vec3.ZERO,r,.075,.07,turn,48,SUN,a);
                    orbitMarks(m,r-.1,.1,j==0 ? turn : -turn,24,CREAM,.67f*a);
                }
                for (int i=0;i<16;i++) {
                    float b=i*Mth.PI/8, light=.28f+.72f*(float)Math.pow(.5+.5*Mth.cos(b-age*.16f),12);
                    Vec3 p=polar(radius-.41,.11,b);
                    m.ring(p,.23,.065,0,b,4,CREAM,a*light);
                    m.flatLine(p,polar(radius-.09,.12,b),.05,SUN,a*light);
                    if (i%2==0) {
                        m.wall(p,.19,.11,0,1.8,b,6,SUN,.44f*a,.1f*a);
                        m.wall(p,.065,.018,0,1.8,b,4,CREAM,.74f*a,.21f*a);
                        orb(m,p.add(0,1.8,0),.085,CREAM,a*light);
                    }
                }
                m.wall(Vec3.ZERO,radius,radius,0,1.86,0,48,SUN,(.22f+.07f*Mth.sin(age*.11f))*a,0);
            }
            case TRACER -> judgementBeam(m, cam, e.target, age, life);
            case SHATTER -> {
                Vec3 axis=e.target, u=axis.cross(Math.abs(axis.y)>.9 ? new Vec3(1,0,0) : UP).normalize();
                Vec3 v=axis.cross(u);
                for (int i=0;i<56;i++) {
                    float a=i*Mth.PI/28+turn,b=a+Mth.PI/28;
                    Vec3 d=u.scale(Mth.cos(a)).add(v.scale(Mth.sin(a)));
                    Vec3 n=u.scale(Mth.cos(b)).add(v.scale(Mth.sin(b)));
                    double r=.16+1.65*life;
                    m.beam(d.scale(r),n.scale(r),cam,.038,BLUE,fade);
                    m.beam(d.scale(.74*r),n.scale(.74*r),cam,.026,RED,fade);
                    if (i%4!=0) continue;
                    Vec3 at=d.scale(r*(1+i%3*.28)).subtract(axis.scale(.32*life));
                    Vec3 side=axis.cross(d).scale(.1), tip=d.scale(.26);
                    m.quad(at.subtract(tip),at.add(side),at.add(tip),at.subtract(side),BLUE,WHITE,fade,.7f*fade);
                    Vec3 bend=d.scale(.54*r).add(side);
                    m.beam(Vec3.ZERO,bend,cam,.019,BLUE,fade);
                    m.beam(bend,at,cam,.012,WHITE,fade);
                }
            }
            case JUDGE_EXECUTE -> {
                float drop=Math.min(1,age/10);
                if (age>0 && age<16) bolt(m,cam,UP.scale(16),UP.scale(16*(1-drop)),(int)age,false,turn,Math.min(1,(16-age)/6));
                double r=2.2*drop;
                m.ring(Vec3.ZERO,.83*r,.095,.055,turn,56,RED,fade);
                for (int i=0;i<24;i++) {
                    float a=i*Mth.PI/12+turn*2;
                    int ink=i%2==0 ? RED : BLUE;
                    Vec3 tip=polar(r,.09,a+.23f);
                    m.quad(polar(.81*r,.07,a),polar(.81*r,.07,a+.22f),tip,tip,ink,WHITE,fade,fade);
                }
                float slash=Mth.clamp((age-8)/4,0,1);
                Vec3 right=UP.cross(cam);
                right = right.lengthSqr() < 0.01 ? new Vec3(1,0,0) : right.normalize();
                for (int side=-1;side<=1;side+=2) {
                    Vec3 d=right.scale(1.38).add(0,side*.98,0).scale(slash);
                    Vec3 chest=UP.scale(1.17);
                    m.beam(chest.subtract(d),chest.add(d),cam,.139,RED,fade);
                    m.beam(chest.subtract(d),chest.add(d),cam,.042,WHITE,fade);
                }
            }
            case GAVEL -> {
                if (age<18) shock(m,14*age/18,RED,BLUE,1-age/18);
                Entity caster=world.getEntity(e.entityId);
                Vec3 pivot=caster==null ? new Vec3(0,3.21,0)
                        : caster.getEyePosition(partial).add(caster.getViewVector(partial).scale(2.4))
                                .add(0,1.1,0).subtract(e.origin);
                for (int i=0;i<3;i++) {
                    Vec3 base=pivot.add(polar(1.65,-1.7,turn+i*2.094f));
                    bolt(m,cam,base.add(0,5,0),base,i*67+(int)age/2,false,turn,.55f*fade);
                }
                Vec3 right=UP.cross(cam.subtract(pivot)).normalize();
                if (right.lengthSqr()<.01) right=new Vec3(1,0,0);
                Vec3 rear=pivot.subtract(cam.subtract(pivot).normalize().scale(.29));
                for (int i=0;i<48;i++) {
                    float a=turn+i*Mth.PI/24,b=a+Mth.PI/24;
                    Vec3 u=right.scale(Mth.cos(a)).add(UP.scale(Mth.sin(a)));
                    Vec3 v=right.scale(Mth.cos(b)).add(UP.scale(Mth.sin(b)));
                    m.quad(rear.add(u.scale(.84)),rear.add(v.scale(.84)),rear.add(v),rear.add(u),RED,RED,0,.61f*fade);
                    m.beam(rear.add(u),rear.add(v),cam,.026,RED,fade);
                    if (i%4==0) m.beam(rear.add(u),rear.add(u.scale(1.13)),cam,.024,RED,fade);
                }
                double tilt=.12+.54*Math.cos(age*.45)*Math.exp(-age*.14);
                m.wall(pivot,.094,.036,-.97,1.19,turn,8,0xFFD6B0,.78f*fade,.45f*fade);
                m.ring(pivot,.37,.26,-.96,turn,16,RED,fade);
                orb(m,pivot,.138,CREAM,fade);
                for (int side=-1;side<=1;side+=2) {
                    Vec3 edge=pivot.add(right.scale(1.1*side*Math.cos(tilt))).add(0,side*Math.sin(tilt),0);
                    int ink=side<0 ? RED : BLUE;
                    m.beam(pivot,edge,cam,.065,ink,fade);
                    m.beam(pivot.add(0,.042,0),edge.add(0,.042,0),cam,.018,WHITE,fade);
                    orb(m,edge,.087,ink,fade);
                    m.wall(edge,.14,.34,-.77,.18,0,24,ink,.41f*fade,.87f*fade);
                    m.ring(edge,.35,.047,-.59,turn,24,WHITE,fade);
                    m.ring(edge,.26,.048,-.74,turn,24,ink,fade);
                    for (int i=0;i<3;i++) m.beam(edge,edge.add(polar(.34,-.59,i*2.094f+turn)),cam,.013,CREAM,fade);
                }
            }
            case DAWN_DOMINION -> dominion(m,cam,age,fade);
            case DAWN_PILLAR -> pillar(m,age,turn,fade);
            case SACRIFICE_BOLT -> sacrifice(m,e,cam,age,life,fade);
            case CHAIN_BOLT -> {
                bolt(m,cam,new Vec3(3,10,-1),Vec3.ZERO,(int)age/2,false,turn,fade);
                shock(m,2.75*life,BLUE,WHITE,fade);
                gear(m,1.48,turn,RED,fade);
            }
            case CHAIN_BIND -> {
                for (int sign=-1;sign<=1;sign+=2) {
                    Vec3 last=null;
                    for (int i=0;i<=24;i++) {
                        float a=i*Mth.PI/12;
                        double r=.58+.04*Mth.sin(13*i+age);
                        Vec3 at=new Vec3(r*Mth.cos(a),.96+sign*.643*r*Mth.sin(a),.766*r*Mth.sin(a));
                        float pulse=.5f+.5f*Mth.cos(a*2-sign*age*.74f);
                        if (last!=null && pulse>.61f) electric(m,cam,last,at,fade*pulse*.56f);
                        last=at;
                    }
                }
            }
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
            Vec3 side = to.subtract(from).cross(camera.subtract(from)).normalize().scale(width);
            quad(from.subtract(side), to.subtract(side), to.add(side), from.add(side), color, color, alpha, alpha);
        }

        void flatLine(Vec3 from, Vec3 to, double width, int color, float alpha) {
            Vec3 offset = to.subtract(from).cross(new Vec3(0, 1, 0)).normalize().scale(width);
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
