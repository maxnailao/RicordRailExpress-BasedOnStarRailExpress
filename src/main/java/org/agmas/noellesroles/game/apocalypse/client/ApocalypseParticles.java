package org.agmas.noellesroles.game.apocalypse.client;

import io.wifi.starrailexpress.cca.PlayerBodyEntityComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.particle.CustomParticleHandlers;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import io.wifi.starrailexpress.util.MatrixParticleManager;
import org.agmas.noellesroles.game.apocalypse.ApocalypseItems;
import org.agmas.noellesroles.game.apocalypse.DualityCombat;
import org.agmas.noellesroles.gunfx.GunTracers;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.client.MomentMusicClient;
import org.agmas.noellesroles.game.apocalypse.HookPhase;
import org.agmas.noellesroles.game.apocalypse.client.ApocalypseWorldRenderer.HookVisual;
import org.agmas.noellesroles.game.apocalypse.client.ApocalypseWorldRenderer.Kind;
import org.agmas.noellesroles.game.moment.MomentType;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

final class ApocalypseParticles {
    private static final ParticleOptions[] KNIGHT_DUST = {
            new DustParticleOptions(new Vector3f(0.56F, 0.96F, 0.52F), 1.35F), // White: plague emerald-white
            new DustParticleOptions(new Vector3f(0.96F, 0.18F, 0.18F), 1.35F), // Red: war crimson
            new DustParticleOptions(new Vector3f(0.55F, 0.20F, 0.85F), 1.40F), // Black: famine void-purple
            new DustParticleOptions(new Vector3f(0.45F, 0.90F, 0.96F), 1.35F), // Pale: death spectral cyan
            dust(0xF4C860), dust(0xC81E32)
    };
    private static final ParticleOptions[] KNIGHT_ACCENT = {
            new DustParticleOptions(new Vector3f(0.92F, 1.00F, 0.94F), 1.15F), // White crown ivory
            new DustParticleOptions(new Vector3f(1.00F, 0.76F, 0.24F), 1.20F), // Red war gold
            new DustParticleOptions(new Vector3f(0.98F, 0.80F, 0.36F), 1.15F), // Black gluttony gold
            new DustParticleOptions(new Vector3f(0.88F, 0.98F, 1.00F), 1.15F), // Pale bone white
            dust(0xFFF6E0), dust(0x2E7BFF)
    };
    private static final ParticleOptions PLAGUE_MARK_DUST =
            new DustParticleOptions(new Vector3f(0.32F, 0.92F, 0.36F), 1.15F);
    private static final ParticleOptions BOUNTY_DUST =
            new DustParticleOptions(new Vector3f(1.00F, 0.16F, 0.20F), 1.25F);

    private static final Map<Integer, Following> auras = new HashMap<>();
    private static final Map<Integer, Following> trials = new HashMap<>();
    private static final Map<Integer, Long> marked = new HashMap<>();
    private static final Map<Integer, Long> bounties = new HashMap<>();
    private static final Map<Vec3, Mist> mists = new HashMap<>();
    private static final List<AnimatedFx> animations = new ArrayList<>();
    private static ClientLevel effectLevel;

    private ApocalypseParticles() { }

    static void register() {
        for (String event : List.of("awaken","mourning","pressure","cancel","wave","revive","break",
                "ring","sanctuary","tracer","trail","chain","gavel","smoke","release","cleanse","warrant_done","contempt")) {
            CustomParticleHandlers.register(Noellesroles.id("dual_"+event),
                    (level, pos, duration, params) -> dual(level,event,pos,duration,params));
        }
        CustomParticleHandlers.register(Noellesroles.id("apocalypse_aura"), (level, origin, duration, params) -> {
            if (params.length >= 2) {
                int entityId = (int) params[0];
                int knight = knightIndex(params[1]);
                track(level, auras, entityId, duration, knight);
                if (knight == 2) {
                    ApocalypseWorldRenderer.famineAura(level, entityId, duration, positive(params, 2, 3.8F));
                }
            }
        });
        CustomParticleHandlers.register(Noellesroles.id("apocalypse_trial"), (level, origin, duration, params) -> {
            if (params.length >= 1) {
                int knight = params.length >= 2 ? knightIndex(params[1]) : 2;
                track(level, trials, (int) params[0], duration, knight);
            }
        });
        CustomParticleHandlers.register(Noellesroles.id("apocalypse_marked"), (level, origin, duration, params) -> {
            if (params.length >= 1) {
                useLevel(level);
                int id = (int) params[0];
                if (duration > 0) marked.put(id, level.getGameTime() + duration);
                else marked.remove(id);
            }
        });
        CustomParticleHandlers.register(Noellesroles.id("apocalypse_bounty"), (level, origin, duration, params) -> {
            if (params.length >= 1) {
                useLevel(level);
                int id = (int) params[0];
                if (duration > 0) bounties.put(id, level.getGameTime() + duration);
                else bounties.remove(id);
            }
        });
        CustomParticleHandlers.register(Noellesroles.id("apocalypse_awakening"), (level, origin, duration, params) -> {
            useLevel(level);
            int knight = params.length >= 1 ? knightIndex(params[0]) : 0;
            ApocalypseWorldRenderer.add(level, Kind.AWAKENING, origin, duration, knight, 0F, -1, null);
            animations.add(AnimatedFx.awakening(origin, knight, 40));
        });
        CustomParticleHandlers.register(Noellesroles.id("apocalypse_mist"), (level, origin, duration, params) -> {
            useLevel(level);
            float radius = positive(params, 0, 3.5F);
            ApocalypseWorldRenderer.mist(level, origin, duration, radius);
            if (duration > 0) {
                mists.put(origin, new Mist(level.getGameTime() + duration, radius));
            } else {
                mists.remove(origin);
            }
        });
        CustomParticleHandlers.register(Noellesroles.id("apocalypse_pulse"), (level, origin, duration, params) -> {
            useLevel(level);
            float radius = positive(params, 0, 4.0F);
            ApocalypseWorldRenderer.add(level, Kind.PULSE, origin, duration, 0, radius, -1, null);
            animations.add(AnimatedFx.pulse(origin, radius, duration));
            impactNear(origin, 18.0, 1.35F, 14);
        });
        CustomParticleHandlers.register(Noellesroles.id("apocalypse_slash"), (level, origin, duration, params) -> {
            useLevel(level);
            float yaw = params.length > 0 ? params[0] : 0F;
            int knight = params.length > 1 ? knightIndex(params[1]) : 1;
            boolean shieldBroken = params.length > 2 && params[2] > 0.5F;
            Vec3 hit = params.length >= 6 ? origin.add(params[3], params[4], params[5]) : origin;
            ApocalypseWorldRenderer.add(level, Kind.SLASH, origin, duration, knight, yaw, -1,
                    shieldBroken ? hit.subtract(origin) : null);
            animations.add(AnimatedFx.slash(hit, yaw, knight, shieldBroken));
            impactNear(hit, 14.0, shieldBroken ? 1.85F : 1.35F, 12);
        });
        CustomParticleHandlers.register(Noellesroles.id("apocalypse_rage"), (level, origin, duration, params) -> {
            useLevel(level);
            int entityId = params.length > 0 ? (int) params[0] : -1;
            ApocalypseWorldRenderer.add(level, Kind.RAGE, origin, duration, 1, 0F, entityId, null);
            animations.add(AnimatedFx.rage(origin, entityId));
            impactNear(origin, 14.0, 1.25F, 12);
        });
        CustomParticleHandlers.register(Noellesroles.id("apocalypse_devour"), (level, origin, duration, params) -> {
            useLevel(level);
            float radius = positive(params, 0, 2.6F);
            ApocalypseWorldRenderer.add(level, Kind.DEVOUR, origin, duration, 2, radius, -1, null);
            animations.add(AnimatedFx.devour(origin, radius));
            impactNear(origin, 12.0, 1.15F, 10);
        });
        CustomParticleHandlers.register(Noellesroles.id("apocalypse_digest"), (level, origin, duration, params) -> {
            useLevel(level);
            ApocalypseWorldRenderer.add(level, Kind.DIGEST, origin, duration, 2, 0F, -1, null);
            animations.add(AnimatedFx.digest(origin));
            impactNear(origin, 24.0, 1.65F, 18);
        });
        CustomParticleHandlers.register(Noellesroles.id("apocalypse_hook"), (level, origin, duration, params) -> {
            if (params.length != 8 || params[1] < 0 || params[1] >= HookPhase.values().length) return;
            useLevel(level);
            HookVisual hook = ApocalypseWorldRenderer.updateHook(origin, duration, params);
            hookBurst(level, hook.phase(), origin);
        });
        CustomParticleHandlers.register(Noellesroles.id("apocalypse_soulburn"), (level, origin, duration, params) -> {
            if (params.length < 1) return;
            useLevel(level);
            int id = (int) params[0];
            ApocalypseWorldRenderer.add(level, Kind.SOULBURN, origin, duration, 3, 0F, id, origin);
            animations.add(AnimatedFx.soulburn(origin, id, duration));
            impactNear(origin, 14.0, 1.25F, 12);
        });
        CustomParticleHandlers.register(Noellesroles.id("apocalypse_reap"), (level, origin, duration, params) -> {
            useLevel(level);
            Vec3 target = params.length >= 3 ? origin.add(params[0], params[1], params[2]) : origin.add(0, 1.2, 0);
            int entityId = params.length >= 4 ? (int) params[3] : -1;
            ApocalypseWorldRenderer.add(level, Kind.REAP, origin, duration, 3, 0F, entityId, target);
            animations.add(AnimatedFx.reap(origin, target));
            impactNear(target, 14.0, 1.25F, 12);
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!SeventhSealVoteHud.locked()) DualityHud.tick(client);
            if (!DualityHud.previewing() && !SeventhSealVoteHud.cinematic() && !SeventhSealVoteHud.battle() && (SREClient.gameComponent == null || !SREClient.gameComponent.isRunning())) {
                useLevel(null);
                return;
            }
            useLevel(client.level);
            if (client.level != null && !client.isPaused()) {
                if (!previewParticles.isEmpty()) previewParticles.removeIf(p -> !p.isAlive());
                ApocalypseWorldRenderer.tick(client.level);
                if (client.level.getGameTime() % 3 == 0) tickAshenBodies(client);
                if (!SeventhSealVoteHud.silentVote()) tick(client.level);
                seventhAtmosphere(client);
            }
        });
    }

    static void previewAwakening(ClientLevel level, Vec3 pos, int knight) {
        useLevel(level);
        ApocalypseWorldRenderer.add(level, Kind.AWAKENING, pos, 65, knight, 0, -1, null);
        animations.add(AnimatedFx.awakening(pos, knight, 40));
    }

    private static final List<net.minecraft.client.particle.Particle> previewParticles = new ArrayList<>();

    static void clearPreview() {
        ApocalypseWorldRenderer.clearPreview();
        animations.removeIf(f -> f.preview);
        motes.removeIf(Motes::preview);
        previewParticles.forEach(net.minecraft.client.particle.Particle::remove);
        previewParticles.clear();
    }

    private record Motes(String event, Vec3 origin, int id, long start, int duration, boolean preview) {}
    private static final List<Motes> motes = new ArrayList<>();

    static void dual(ClientLevel level, String event, Vec3 pos, int duration, float[] p) {
        useLevel(level);
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.distanceToSqr(pos)>88*88) return;
        if (event.equals("tracer")) {
            if (p.length >= 3) tracer(level, pos, p);
            return;
        }
        boolean wave = event.equals("wave");
        if (wave) {
            duration = Math.max(14, duration);
            Vec3 forward = Vec3.directionFromRotation(0, p[0]);
            pos = pos.add(forward.scale(.45)).add(forward.cross(new Vec3(0, 1, 0)).scale(.28));
        }
        int id = wave ? -1 : (int) p[0];
        if (!event.equals("warrant_done")) ApocalypseSounds.play(event, pos);
        if (event.equals("release")) {
            for (int i=0; i<24; i++) {
                float a = i*Mth.TWO_PI/24;
                spawn(level,i%3 == 0 ? KNIGHT_ACCENT[5] : ParticleTypes.ELECTRIC_SPARK,
                        pos.add(.48*Mth.cos(a),.94+.23*Mth.sin(2*a),.48*Mth.sin(a)),
                        .18*Mth.cos(a),level.random.nextGaussian()*.1,.18*Mth.sin(a));
            }
            return;
        }
        if (event.equals("cleanse")) {
            for (int i=0;i<8;i++) spawn(level,ParticleTypes.END_ROD,pos.add(level.random.nextGaussian()*.22,
                    .65+level.random.nextDouble(),level.random.nextGaussian()*.22),0,.07,0);
            return;
        }
        if (event.equals("cancel")) {
            ApocalypseWorldRenderer.cancel(id,true);
            motes.removeIf(m -> m.id == id && m.event.equals("mourning"));
            return;
        }
        if (event.equals("break")) ApocalypseWorldRenderer.cancel(id,false);
        if (event.equals("ring")) {
            ApocalypseWorldRenderer.cancel((int)p[1],false);
            for (int i=0;i<24;i++) spawn(level,dust(0xFFE3A3),pos.add(0,.3,0),
                    level.random.nextGaussian()*.14,.12,level.random.nextGaussian()*.14);
        }
        if (event.equals("chain")) ApocalypseWorldRenderer.add(level,Kind.CHAIN_BOLT,pos,10,5,0,id,null);
        if (event.equals("awaken") || event.equals("trail") || event.equals("smoke") || event.equals("mourning")
                || event.equals("sanctuary") || event.equals("ring")) {
            if (motes.size()>=24) motes.removeFirst();
            motes.add(new Motes(event.equals("awaken") ? p[1]==4 ? "soul" : "judge" : event,
                    pos,id,level.getGameTime(),Math.min(duration,event.equals("awaken") ? 40 : duration), DualityHud.previewing()));
        }
        Kind kind = switch (event) {
            case "awaken" -> Kind.AWAKENING;
            case "ring" -> Kind.SOUL_RING;
            case "chain" -> Kind.CHAIN_BIND;
            case "smoke","trail" -> null;
            default -> Kind.valueOf(event.toUpperCase(java.util.Locale.ROOT));
        };
        if (kind == null) return;
        int knight = event.equals("awaken") ? (int)p[1] : switch (kind) {
            case GAVEL, PRESSURE, CHAIN_BIND, WARRANT_DONE, CONTEMPT -> 5;
            default -> 4;
        };
        float angle = switch (kind) {
            case WAVE -> p[0];
            case BREAK, REVIVE -> p[1];
            case AWAKENING -> p[2];
            default -> 0;
        };
        if ((kind==Kind.AWAKENING || kind==Kind.WAVE) && animations.size()>=24) animations.removeFirst();
        switch (kind) {
            case AWAKENING -> {
                if (!DualityHud.previewing()) track(level,auras,id,90,knight);
                animations.add(new AnimatedFx(kind, pos, pos, knight, id, angle, false, 40));
                ApocalypseRifts.awaken(level, pos, knight, angle);
                impactNear(pos,26,2.8f,24);
            }
            case WAVE -> {
                animations.add(new AnimatedFx(kind,pos,pos,4,id,angle,false,duration));
                impactNear(pos,9,.48f,6);
            }
            case CHAIN_BIND -> impactNear(pos,20,2.4f,11);
            case GAVEL -> impactNear(pos,22,1.45f,13);
            case SOUL_RING -> impactNear(pos,13,1.3f,10);
        }
        ApocalypseWorldRenderer.add(level,kind,pos,duration,knight,angle,id,null);
    }

    private static void tracer(ClientLevel level, Vec3 start, float[] p) {
        var mc = Minecraft.getInstance();
        int hitType = p.length > 3 ? (int)p[3] : 0;
        int shooterId = p.length > 4 ? (int)p[4] : -1;
        boolean pierced = p.length > 5 && p[5] > .5f;
        Vec3 end = start.add(p[0],p[1],p[2]);
        Entity shooter = shooterId >= 0 ? level.getEntity(shooterId) : null;
        Vec3 muzzle = start;
        if (shooter instanceof Player player) {
            float partial = mc.getTimer().getGameTimeDeltaPartialTick(false);
            Vec3 eye = player.getEyePosition(partial);
            Vec3 view = end.subtract(start).normalize();
            Vec3 side = view.cross(new Vec3(0,1,0)).normalize();
            if (side.lengthSqr()<.001) side = Vec3.directionFromRotation(0,player.getYRot()+90);
            Vec3 camUp = side.cross(view).normalize();
            boolean rightHand = player.getMainArm() == HumanoidArm.RIGHT;
            if (!player.getMainHandItem().is(ApocalypseItems.JUDGEMENT_REVOLVER)
                    && player.getOffhandItem().is(ApocalypseItems.JUDGEMENT_REVOLVER)) rightHand = !rightHand;
            int handSign = rightHand ? 1 : -1;
            if (player == mc.player && mc.options.getCameraType().isFirstPerson()) {
                muzzle = eye.add(view.scale(.68)).add(side.scale(.31 * handSign)).add(camUp.scale(-.21));
            } else {
                Vec3 captured = MatrixParticleManager.muzzlePosForPlayer$peek(player);
                muzzle = captured != null && captured.distanceToSqr(player.position()) < 6.25
                        ? captured.add(view.scale(.28))
                        : player.getPosition(partial).add(0,player.getBbHeight()*.78,0)
                                .add(side.scale(.32 * handSign)).add(view.scale(.55));
            }
        }
        Vec3 ray = end.subtract(muzzle);
        ApocalypseSounds.play("tracer",muzzle);
        if (shooter != mc.player) impactNear(muzzle,18,.48f,6);
        ApocalypseWorldRenderer.add(level,Kind.TRACER,muzzle,17,5,0,shooterId,ray);
        if (hitType==1 || pierced) {
            ApocalypseSounds.play("pierce",end);
            ApocalypseWorldRenderer.add(level,Kind.SHATTER,end,17,5,0,-1,ray.normalize());
        }
        if (hitType==1 || hitType==3 || pierced) {
            if (shooter==mc.player) ApocalypseClient.triggerImpactShake(2.2f,11);
            else impactNear(end,18,2.2f,11);
        }
        if (hitType==0 || hitType==4) {
            Vec3 step = end.subtract(start).normalize().scale(.28);
            var hit = surface(level,end.subtract(step),end.add(step));
            if (hit.getType()!=net.minecraft.world.phys.HitResult.Type.BLOCK) return;
            Vec3 normal = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
            end = hit.getLocation().add(normal.scale(.012));
            var state = level.getBlockState(hit.getBlockPos());
            boolean glass = hitType == 4 || GunTracers.isGlassLike(state);
            ApocalypseWorldRenderer.scorch(level,end,normal,glass);
            if (glass) {
                hitType = 4;
                var shard = new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, state);
                for (int i=0; i<9; i++)
                    spawn(level, shard, end, level.random.nextGaussian()*.09, level.random.nextDouble()*.16,
                            level.random.nextGaussian()*.09);
            }
        } else if (hitType==3) {
            var floor = surface(level,end.add(0,.1,0),end.add(0,-2.4,0));
            Vec3 ground = floor.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK
                    ? floor.getLocation() : end.add(0,-1.2,0);
            ApocalypseWorldRenderer.add(level,Kind.JUDGE_EXECUTE,ground,28,5,0,-1,null);
            ApocalypseSounds.play("judge_execute",end);
            if (shooter==mc.player) DualityHud.executionPulse();
        }
        for (int i=0;i<(hitType==3 ? 44 : 16);i++) {
            ParticleOptions particle = switch (i%4) {
                case 0 -> hitType==0 ? ParticleTypes.FLAME : dust(0xCF152B);
                case 1 -> hitType==3 ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.ELECTRIC_SPARK;
                case 2 -> hitType==3 ? ParticleTypes.CRIMSON_SPORE : ParticleTypes.ELECTRIC_SPARK;
                default -> ParticleTypes.ELECTRIC_SPARK;
            };
            spawn(level,particle,end,level.random.nextGaussian()*.14,level.random.nextDouble()*.24,
                    level.random.nextGaussian()*.14);
        }
    }

    private static net.minecraft.world.phys.BlockHitResult surface(ClientLevel level, Vec3 from, Vec3 to) {
        return level.clip(new net.minecraft.world.level.ClipContext(from,to,
                net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,
                Minecraft.getInstance().player) {
            @Override public net.minecraft.world.phys.shapes.VoxelShape getBlockShape(
                    net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.BlockGetter reader,
                    net.minecraft.core.BlockPos pos) {
                return state.is(net.minecraft.world.level.block.Blocks.BARRIER)
                        ? net.minecraft.world.phys.shapes.Shapes.empty() : super.getBlockShape(state,reader,pos);
            }
        });
    }

    static ParticleOptions dust(int rgb) {
        return new DustParticleOptions(new Vector3f((rgb>>16&255)/255f,(rgb>>8&255)/255f,(rgb&255)/255f),.83f);
    }

    private static void dualAtmosphere(ClientLevel level,long time) {
        var self = Minecraft.getInstance().player;
        if (self == null) return;
        var rng = level.random;
        motes.removeIf(m -> time-m.start>=m.duration);
        for (var m : motes) {
            var e = level.getEntity(m.id);
            var pos = m.origin;
            if (e!=null && (m.event.equals("soul") || m.event.equals("trail") || m.event.equals("ring"))) pos = e.position();
            if (self.distanceToSqr(pos)>88*88) continue;
            long age = time-m.start;
            if (m.event.equals("mourning") && age%12!=0 || m.event.equals("sanctuary") && age%5!=0
                    || m.event.equals("ring") && age>=10) continue;
            int count = m.event.equals("ring") ? 6 : m.event.equals("soul") ? 2 : 1;
            for (int i=0;i<count;i++) {
                var type = switch (m.event) {
                    case "soul" -> ParticleTypes.END_ROD;
                    case "judge","trail" -> age%4==0 ? ParticleTypes.ELECTRIC_SPARK : dust(0xC81E32);
                    case "smoke" -> dust(0x8DB34A);
                    default -> dust(0xF4C860);
                };
                if (m.event.equals("sanctuary")) {
                    for (int j=0; j<8; j++) {
                        float a = j*Mth.PI/4+age*.036f;
                        double radius = DualityHud.radius()-.15;
                        spawn(level,j%2==0 ? type : ParticleTypes.END_ROD,
                                pos.add(radius*Mth.cos(a),.08,radius*Mth.sin(a)),0,.085,0);
                    }
                    continue;
                }
                double r = .42;
                Vec3 start = pos.add((rng.nextDouble()*2-1)*r,rng.nextDouble()*(m.event.equals("smoke") ? .14 : 1.6),
                        (rng.nextDouble()*2-1)*r);
                Vec3 velocity = m.event.equals("mourning") && e!=null ? e.position().add(0, e.getBbHeight() * .7, 0).subtract(start).scale(.09)
                        : new Vec3(0,.055,0);
                spawn(level,type,start,velocity.x,velocity.y,velocity.z);
            }
        }
    }

    private static int knightIndex(float value) {
        return Mth.clamp((int) value, 0, KNIGHT_DUST.length - 1);
    }

    private static float positive(float[] params, int index, float fallback) {
        return params.length > index && Float.isFinite(params[index]) && params[index] > 0F ? params[index] : fallback;
    }

    private static void track(ClientLevel level, Map<Integer, Following> effects, int id, int duration, int knight) {
        useLevel(level);
        if (duration > 0) {
            effects.put(id, new Following(level.getGameTime() + duration, knight));
        } else {
            effects.remove(id);
        }
    }

    private static final ParticleOptions CINDER = dust(0xF06128);
    static List<PlayerBodyEntity> ashenBodies = List.of();

    private static void tickAshenBodies(Minecraft client) {
        var viewer = client.player;
        var level = client.level;
        if (viewer == null || level == null) return;
        ashenBodies = level.getEntitiesOfClass(PlayerBodyEntity.class, viewer.getBoundingBox().inflate(36),
                body -> body.distanceToSqr(viewer) <= 36 * 36 && PlayerBodyEntityComponent.KEY.get(body).isAshen());
        var random = level.random;
        for (var body : ashenBodies) {
            Vec3 center = DualityCombat.corpseVisualCenter(body);
            Vec3 offset = new Vec3(random.nextGaussian() * .16, .09, (random.nextDouble() - .5) * 1.48)
                    .yRot(-body.yBodyRot * Mth.DEG_TO_RAD).scale(body.getScale());
            Vec3 at = center.add(offset);
            var ash = client.particleEngine.createParticle(ParticleTypes.ASH, at.x, at.y, at.z, 0, 0, 0);
            if (ash != null) {
                ash.setParticleSpeed(random.nextGaussian() * .008, .065, random.nextGaussian() * .008);
                ash.setLifetime(13);
                if (DualityHud.previewing()) previewParticles.add(ash);
            }
            if (random.nextInt(3) == 0) spawn(level, ParticleTypes.SMOKE, at, 0, .018, 0);
            if (random.nextInt(9) == 0) spawn(level, CINDER, at, 0, .032, 0);
        }
    }

    static void useLevel(ClientLevel level) {
        ApocalypseWorldRenderer.useLevel(level);
        if (effectLevel != level) {
            auras.clear();
            trials.clear();
            marked.clear();
            bounties.clear();
            mists.clear();
            animations.clear();
            motes.clear();
            ashenBodies = List.of();
            previewParticles.clear();
            clearSeventh();
            effectLevel = level;
        }
    }

    private static final List<net.minecraft.client.particle.Particle> seventh = new ArrayList<>();
    private static final ParticleOptions PEARL_DUST = dust(0xfff9ef);
    private static final ParticleOptions EMBER_DUST = dust(0x94182a);
    private static final ParticleOptions SUN_DUST = dust(0xffcc62);

    static void clearSeventh() {
        seventh.forEach(net.minecraft.client.particle.Particle::remove);
        seventh.clear();
    }

    private static void emit(ParticleOptions type,Vec3 pos,double x,double y,double z) {
        var particle=Minecraft.getInstance().particleEngine.createParticle(type,pos.x,pos.y,pos.z,x,y,z);
        if (particle != null) {
            // 原版粒子工厂会给静止星尘附加随机初速。
            if (type == PEARL_DUST || type == SUN_DUST || type == EMBER_DUST || type == ParticleTypes.END_ROD
                    || type == ParticleTypes.ASH && y < 0) {
                particle.setParticleSpeed(x,y,z);
                if (type != ParticleTypes.ASH) particle.setLifetime(36);
            }
            seventh.add(particle);
        }
    }

    static void smoke(Vec3 pos) {
        emit(ParticleTypes.LARGE_SMOKE,pos.add(0,.27,0),0,.18,0);
        emit(ParticleTypes.SMOKE,pos.add(0,.72,0),0,.24,0);
    }

    static void strike(Vec3 pos) {
        for (int i=0;i<32;i++) {
            float a=i*2.4f;
            emit(switch (i%4) {
                case 0 -> ParticleTypes.FLAME;
                case 1 -> ParticleTypes.ASH;
                case 2 -> ParticleTypes.LAVA;
                default -> ParticleTypes.LARGE_SMOKE;
            },pos.add(.43*Mth.cos(a),.14,.43*Mth.sin(a)),.09*Mth.cos(a),.13,.09*Mth.sin(a));
        }
    }

    private static void seventhAtmosphere(Minecraft mc) {
        if (!seventh.isEmpty()) seventh.removeIf(p -> !p.isAlive());
        boolean still = SeventhSealVoteHud.silentVote() || SeventhSealVoteHud.revealing();
        boolean dawn = SeventhSealVoteHud.dawn(), battle = SeventhSealVoteHud.battle();
        if (mc.player == null || !(still || dawn || battle || SeventhSealVoteHud.ashes())) return;
        var rng = mc.level.random;
        boolean snow = dawn && SeventhSealVoteHud.age() >= 3.5f;
        int count = still ? 7 : snow ? 18 : dawn ? 5 : battle ? 2 : 10;
        Vec3 eye = mc.player.getEyePosition();
        Vec3 look = mc.player.getLookAngle();
        for (int i=0; i<count; i++) {
            float a = rng.nextFloat()*Mth.TWO_PI;
            double radius = 3.5 + 12.5*rng.nextDouble();
            double height = still ? rng.nextDouble()*Math.sqrt(256-radius*radius)
                    : dawn ? rng.nextDouble()*(snow ? 32 : 19) : 5+10*rng.nextDouble();
            Vec3 pos = mc.player.position().add(radius*Mth.cos(a),height,radius*Mth.sin(a));
            if (still) {
                Vec3 toPos = pos.subtract(eye);
                if (toPos.lengthSqr() < 25 && toPos.normalize().dot(look) > .78) continue;
                emit(i%3==0 ? ParticleTypes.END_ROD : PEARL_DUST,pos,0,-.001,0);
                if (i==0 && height>.42) for (int j=1;j<=3;j++) emit(PEARL_DUST,pos.add(0,-j*.14,0),0,-.001,0);
            } else if (dawn) {
                emit(!snow ? SUN_DUST : i%3==0 ? ParticleTypes.END_ROD : i%2==0 ? SUN_DUST : PEARL_DUST,
                        pos,snow ? .04*Mth.cos(a) : 0,snow ? -.085 : .055,0);
            } else {
                emit(rng.nextInt(24)==0 ? ParticleTypes.FLAME : i%3==1 ? EMBER_DUST : ParticleTypes.ASH,
                        pos,.012,-.062,0);
            }
        }
    }

    private static void tick(ClientLevel level) {
        long time = level.getGameTime();
        auras.values().removeIf(aura -> aura.until() <= time);
        trials.values().removeIf(trial -> trial.until() <= time);
        marked.values().removeIf(until -> until <= time);
        bounties.values().removeIf(until -> until <= time);
        mists.values().removeIf(mist -> mist.until() <= time);

        // Multi-frame animations tick every frame for smooth visuals
        for (Iterator<AnimatedFx> it = animations.iterator(); it.hasNext(); ) {
            AnimatedFx fx = it.next();
            var viewer = Minecraft.getInstance().player;
            boolean far = fx.knight >= 4 && viewer != null && viewer.distanceToSqr(fx.origin) > 88*88;
            if (far || !fx.step(level)) {
                it.remove();
            }
        }

        // World-space Nether-biome-style vanilla atmospheric particles for all revealed Horsemen
        dualAtmosphere(level,time);
        if (!DualityHud.active()) tickAmbientAtmosphere(level, time);

        // Knight persistent auras (every 3 ticks)
        if (time % 3 == 0) {
            for (var entry : auras.entrySet()) {
                Entity knight = level.getEntity(entry.getKey());
                if (knight == null || !knight.isAlive() || knight.isSpectator()) continue;
                int k = entry.getValue().knight();
                Vec3 base = knight.position();
                if (k >= 4) {
                    if (Minecraft.getInstance().player == null || Minecraft.getInstance().player.distanceToSqr(base)>88*88) continue;
                    for (int i=0; i<6; i++) {
                        double h = ((time%120)*(k==4 ? .025 : .075)+i%3*.48)%1.5;
                        float a = (float)(time%1200)*(k==4 ? .05236f : .27227f)+(float)h*2+i/3*Mth.PI;
                        Vec3 at = base.add(.71*Mth.cos(a),h+.15,.71*Mth.sin(a));
                        spawn(level,i<3 ? KNIGHT_DUST[k] : KNIGHT_ACCENT[k],at,0,.029,0);
                        if (i==0 || i==4) spawn(level,k==4 ? ParticleTypes.END_ROD :
                                i==0 ? ParticleTypes.CRIMSON_SPORE : ParticleTypes.ELECTRIC_SPARK,at,0,.047,0);
                    }
                    continue;
                }
                for (int i = 0; i < 4; i++) {
                    float angle = time * 0.20F + i * Mth.HALF_PI;
                    double r = 0.85;
                    double h = 0.25 + ((time * 0.06 + i * 0.45) % 1.7);
                    spawn(level, i % 2 == 0 ? KNIGHT_DUST[k] : KNIGHT_ACCENT[k],
                            base.add(Mth.cos(angle) * r, h, Mth.sin(angle) * r), 0, 0.02, 0);
                }
                // Role-signature secondary particles
                if (time % 6 == 0) {
                    float a = time * 0.35F;
                    Vec3 p = base.add(Mth.cos(a) * 0.9, 0.9 + 0.4 * Mth.sin(a), Mth.sin(a) * 0.9);
                    switch (k) {
                        case 0 -> spawn(level, ParticleTypes.SPORE_BLOSSOM_AIR, p, 0, 0.02, 0);
                        case 1 -> spawn(level, ParticleTypes.FLAME, p, 0, 0.03, 0);
                        case 2 -> {
                            spawn(level, ParticleTypes.LARGE_SMOKE, base.add(0, 0.3, 0),
                                    (level.random.nextDouble() - 0.5) * 0.06, 0.03, (level.random.nextDouble() - 0.5) * 0.06);
                            spawn(level, ParticleTypes.PORTAL, p, 0, 0.02, 0);
                        }
                        case 3 -> spawn(level, ParticleTypes.SOUL_FIRE_FLAME, p, 0, 0.03, 0);
                    }
                }
            }

            // Ritual trial rings
            for (var entry : trials.entrySet()) {
                Entity host = level.getEntity(entry.getKey());
                if (host == null || !host.isAlive() || host.isSpectator()) continue;
                int k = entry.getValue().knight();
                Vec3 base = host.position();
                for (int i = 0; i < 8; i++) {
                    float angle = time * 0.18F + i * Mth.TWO_PI / 8;
                    spawn(level, i % 2 == 0 ? KNIGHT_DUST[k] : ParticleTypes.SMOKE,
                            base.add(Mth.cos(angle) * 1.15, 0.2 + (i % 2) * 0.35, Mth.sin(angle) * 1.15),
                            0, 0.05, 0);
                }
            }

            // White Knight plague-marked targets
            for (int id : marked.keySet()) {
                Entity target = level.getEntity(id);
                if (target == null || !target.isAlive() || target.isSpectator()) continue;
                Vec3 base = target.position();
                for (int i = 0; i < 3; i++) {
                    float angle = time * 0.25F + i * Mth.TWO_PI / 3;
                    spawn(level, i == 0 ? ParticleTypes.WITCH : PLAGUE_MARK_DUST,
                            base.add(Mth.cos(angle) * 0.65, 0.6 + 0.5 * Mth.sin(angle), Mth.sin(angle) * 0.65),
                            0, 0.03, 0);
                }
            }

            // Red Knight bounty halo above target head
            for (int id : bounties.keySet()) {
                Entity target = level.getEntity(id);
                if (target == null || !target.isAlive() || target.isSpectator()) continue;
                Vec3 head = target.position().add(0, target.getBbHeight() + 0.45, 0);
                for (int i = 0; i < 6; i++) {
                    float angle = time * 0.22F + i * Mth.TWO_PI / 6;
                    spawn(level, i % 2 == 0 ? BOUNTY_DUST : KNIGHT_ACCENT[1],
                            head.add(Mth.cos(angle) * 0.55, 0, Mth.sin(angle) * 0.55), 0, 0.01, 0);
                }
            }
        }

        // Plague mist zones (every 3 ticks, bold visible ring + rising spores)
        if (time % 3 == 0) {
            for (var entry : mists.entrySet()) {
                float radius = entry.getValue().radius();
                Vec3 center = entry.getKey();
                for (int i = 0; i < 6; i++) {
                    float angle = i * Mth.TWO_PI / 6 + time * 0.06F;
                    boolean edge = i % 2 == 0;
                    float dist = edge ? radius : radius * level.random.nextFloat();
                    ParticleOptions p = edge ? KNIGHT_DUST[0]
                            : (i % 3 == 0 ? ParticleTypes.WITCH : ParticleTypes.SPORE_BLOSSOM_AIR);
                    spawn(level, p, center.add(Mth.cos(angle) * dist,
                            0.18 + level.random.nextFloat() * 1.15, Mth.sin(angle) * dist), 0, 0.025, 0);
                }
            }
        }
    }

    private static void tickAmbientAtmosphere(ClientLevel level, long time) {
        int mask = ApocalypseClient.revealedMask() & 15;
        if (mask == 0 || MomentMusicClient.current() == MomentType.DESPERADO) return;
        var player = Minecraft.getInstance().player;
        if (player == null) return;

        int seals = Integer.bitCount(mask);
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        var rng = level.random;

        for (int k = 0; k < 4; k++) {
            if ((mask & (1 << k)) == 0) continue;
            // Balanced per-knight spawn rate: ~2/tick at 1 seal, ~1/tick each at 3-4 seals (max ~4-5 particles/tick)
            int count = seals == 1 ? 2 : (seals == 2 ? (time % 2 == (k & 1) ? 2 : 1) : 1);
            for (int i = 0; i < count; i++) {
                double angle = rng.nextDouble() * Mth.TWO_PI;
                double dist = 2.8 + rng.nextDouble() * 10.8;
                // Distinct 3D altitude band per Horseman so all four layers read clearly in space
                double dy = switch (k) {
                    case 0 -> -0.6 + rng.nextDouble() * 2.8;  // White: low-to-mid hovering miasma spores
                    case 1 -> -1.4 + rng.nextDouble() * 2.3;  // Red: ground-rising ash & fiery embers
                    case 2 -> 0.2 + rng.nextDouble() * 3.2;   // Black: mid-air gently swirling void dust
                    default -> 1.1 + rng.nextDouble() * 3.8;  // Pale: high-falling frost & distant souls
                };
                Vec3 offset = new Vec3(Math.cos(angle) * dist, dy, Math.sin(angle) * dist);
                // Keep close-up crosshair sightline strictly clear
                if (dist < 4.8 && offset.normalize().dot(look) > 0.72) continue;
                Vec3 pos = eye.add(offset);
                float roll = rng.nextFloat();
                switch (k) {
                    case 0 -> { // White: low-mid hovering plague spores
                        if (roll < 0.62F) {
                            level.addParticle(ParticleTypes.SPORE_BLOSSOM_AIR, pos.x, pos.y, pos.z, 0.0, 0.006, 0.0);
                        } else if (roll < 0.86F) {
                            level.addParticle(ParticleTypes.WARPED_SPORE, pos.x, pos.y, pos.z, 0.0, 0.008, 0.0);
                        } else {
                            level.addParticle(PLAGUE_MARK_DUST, pos.x, pos.y, pos.z, 0.0, 0.006, 0.0);
                        }
                    }
                    case 1 -> { // Red: floor-rising war embers & ash
                        if (roll < 0.38F) {
                            level.addParticle(ParticleTypes.ASH, pos.x, pos.y, pos.z, 0.0, 0.015, 0.0);
                        } else if (roll < 0.70F) {
                            level.addParticle(ParticleTypes.CRIMSON_SPORE, pos.x, pos.y, pos.z, 0.0, 0.014, 0.0);
                        } else if (roll < 0.90F || dist < 5.5) {
                            level.addParticle(ParticleTypes.SMALL_FLAME, pos.x, pos.y, pos.z,
                                    (rng.nextDouble() - 0.5) * 0.014, 0.032 + rng.nextDouble() * 0.02, (rng.nextDouble() - 0.5) * 0.014);
                        } else {
                            level.addParticle(ParticleTypes.LAVA, pos.x, pos.y, pos.z, 0.0, 0.04, 0.0);
                        }
                    }
                    case 2 -> { // Black: mid-air swirling void dust
                        double swirlX = -Math.sin(angle) * 0.035;
                        double swirlZ = Math.cos(angle) * 0.035;
                        if (roll < 0.48F) {
                            level.addParticle(ParticleTypes.PORTAL, pos.x, pos.y, pos.z, swirlX, 0.012, swirlZ);
                        } else if (roll < 0.86F) {
                            level.addParticle(ParticleTypes.REVERSE_PORTAL, pos.x, pos.y, pos.z, swirlX, 0.010, swirlZ);
                        } else {
                            level.addParticle(ParticleTypes.SMOKE, pos.x, pos.y, pos.z, swirlX * 0.5, 0.012, swirlZ * 0.5);
                        }
                    }
                    default -> { // Pale: upper drifting frost, ash & distant phantom souls
                        if (roll < 0.44F) {
                            level.addParticle(ParticleTypes.SNOWFLAKE, pos.x, pos.y, pos.z,
                                    (rng.nextDouble() - 0.5) * 0.014, -0.016, (rng.nextDouble() - 0.5) * 0.014);
                        } else if (roll < 0.78F) {
                            level.addParticle(ParticleTypes.WHITE_ASH, pos.x, pos.y, pos.z, 0.0, -0.010, 0.0);
                        } else if (roll < 0.93F || dist < 5.2) {
                            level.addParticle(ParticleTypes.SOUL_FIRE_FLAME, pos.x, pos.y, pos.z,
                                    (rng.nextDouble() - 0.5) * 0.01, 0.018 + rng.nextDouble() * 0.014, (rng.nextDouble() - 0.5) * 0.01);
                        } else {
                            level.addParticle(ParticleTypes.SOUL, pos.x, pos.y, pos.z, 0.0, 0.024, 0.0);
                        }
                    }
                }
            }
        }

        // 4-Seal Climax: occasional distant high-air luminous mote echoing the border's golden glints
        if (seals == 4 && time % 4 == 0) {
            double angle = rng.nextDouble() * Mth.TWO_PI;
            double dist = 5.0 + rng.nextDouble() * 8.0;
            Vec3 pos = eye.add(Math.cos(angle) * dist, 1.5 + rng.nextDouble() * 3.0, Math.sin(angle) * dist);
            level.addParticle(ParticleTypes.END_ROD, pos.x, pos.y, pos.z, 0.0, 0.012, 0.0);
        }
    }

    static void spawn(ClientLevel level, ParticleOptions particle, Vec3 pos, double dx, double dy, double dz) {
        if (DualityHud.previewing()) {
            var fx = Minecraft.getInstance().particleEngine.createParticle(particle, pos.x, pos.y, pos.z, dx, dy, dz);
            if (fx != null) previewParticles.add(fx);
        } else level.addAlwaysVisibleParticle(particle, true, pos.x, pos.y, pos.z, dx, dy, dz);
    }

    private static void hookBurst(ClientLevel level, HookPhase phase, Vec3 end) {
        int count = switch (phase) {
            case LATCH_PULL -> 18;
            case RELEASE_HIT -> 16;
            case RETRACT_WALL -> 14;
            default -> 0;
        };
        if (phase == HookPhase.LATCH_PULL) impactNear(end, 14.0, 1.15F, 8);
        for (int i = 0; i < count; i++) {
            float angle = Mth.TWO_PI * i / count;
            double x = Mth.cos(angle), z = Mth.sin(angle);
            double y = level.random.nextDouble() - 0.5;
            if (phase == HookPhase.RETRACT_WALL) {
                ParticleOptions spark = i % 4 == 0 ? ParticleTypes.SMOKE
                        : i % 2 == 0 ? ParticleTypes.END_ROD : ParticleTypes.SOUL_FIRE_FLAME;
                spawn(level, spark, end, x * 0.18, y * 0.4, z * 0.18);
            } else {
                boolean latch = phase == HookPhase.LATCH_PULL;
                ParticleOptions dust = latch ? KNIGHT_ACCENT[3] : KNIGHT_DUST[3];
                spawn(level, i % 2 == 0 ? ParticleTypes.SOUL : dust,
                        end.add(x * 0.42, latch ? 0 : y * 1.5, z * 0.42), x * 0.14, 0.08, z * 0.14);
            }
        }
    }

    static void tickHook(ClientLevel level, HookVisual hook, float age) {
        if (hook.phase() == HookPhase.EXTEND) {
            double distance = Math.max(0, age - 1) * HookPhase.STEP;
            if (age <= 0 || distance >= hook.range()) return;
            for (int i = 0; i < 3; i++) {
                double offset = (i + level.random.nextDouble()) / 3 * Math.min(HookPhase.STEP, hook.range() - distance);
                Vec3 point = hook.launch().add(hook.direction().scale(distance + offset));
                spawn(level, i == 1 ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.WHITE_ASH, point, 0, -0.025, 0);
            }
        } else if (hook.phase() == HookPhase.LATCH_PULL && age >= hook.latch() && age < hook.latch() + hook.pull()) {
            Vec3 hand = hook.origin(1F);
            Vec3 chest = hook.tip(age, 1F, hand);
            Vec3 velocity = hand.subtract(chest).normalize().scale(0.19);
            for (int i = 0; i < 5; i++) {
                Vec3 point = chest.lerp(hand, level.random.nextDouble() * 0.72)
                        .add(0, level.random.nextDouble() * 0.36 - 0.18, 0);
                spawn(level, i % 3 == 0 ? ParticleTypes.SOUL_FIRE_FLAME : KNIGHT_DUST[3],
                        point, velocity.x, velocity.y + 0.04, velocity.z);
            }
        }
    }

    private static void impactNear(Vec3 origin, double maxDist, float strength, int durationTicks) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player == null) return;
        double dist = mc.player.position().distanceTo(origin);
        if (dist > maxDist) return;
        float falloff = (float) (1.0 - dist / maxDist);
        ApocalypseClient.triggerImpactShake(strength * (0.35F + 0.65F * falloff), durationTicks);
    }

    private record Following(long until, int knight) { }

    private record Mist(long until, float radius) { }

    private static final class AnimatedFx {
        final boolean preview = DualityHud.previewing();
        final Kind kind;
        final Vec3 origin;
        final Vec3 target;
        final int knight;
        final int entityId;
        final float paramA;
        final boolean flag;
        final int maxTicks;
        int tick = 0;

        private AnimatedFx(Kind kind, Vec3 origin, Vec3 target, int knight, int entityId, float paramA, boolean flag, int maxTicks) {
            this.kind = kind;
            this.origin = origin;
            this.target = target;
            this.knight = knight;
            this.entityId = entityId;
            this.paramA = paramA;
            this.flag = flag;
            this.maxTicks = maxTicks;
        }

        static AnimatedFx awakening(Vec3 origin, int knight, int duration) {
            return new AnimatedFx(Kind.AWAKENING, origin, origin, knight, -1, 0F, false, duration);
        }

        static AnimatedFx pulse(Vec3 origin, float radius, int duration) {
            return new AnimatedFx(Kind.PULSE, origin, origin, 0, -1, radius, false, duration);
        }

        static AnimatedFx slash(Vec3 origin, float yawDeg, int knight, boolean shieldBroken) {
            return new AnimatedFx(Kind.SLASH, origin, origin, knight, -1, yawDeg, shieldBroken, 8);
        }

        static AnimatedFx rage(Vec3 origin, int entityId) {
            return new AnimatedFx(Kind.RAGE, origin, origin, 1, entityId, 0F, false, 18);
        }

        static AnimatedFx devour(Vec3 origin, float radius) {
            return new AnimatedFx(Kind.DEVOUR, origin, origin, 2, -1, radius, false, 10);
        }

        static AnimatedFx digest(Vec3 origin) {
            return new AnimatedFx(Kind.DIGEST, origin, origin, 2, -1, 0F, false, 14);
        }

        static AnimatedFx soulburn(Vec3 origin, int id, int duration) {
            return new AnimatedFx(Kind.SOULBURN, origin, origin, 3, id, 0F, false, duration);
        }

        static AnimatedFx reap(Vec3 from, Vec3 to) {
            return new AnimatedFx(Kind.REAP, from, to, 3, -1, 0F, false, 18);
        }

        boolean step(ClientLevel level) {
            float progress = (float) tick / Math.max(1, maxTicks);
            switch (kind) {
                case WAVE -> {
                    for (int i=0; i<10; i++) {
                        float a = (90+paramA-37.5f+75*(i+level.random.nextFloat())/10)*Mth.DEG_TO_RAD;
                        double radius = 6.05 * progress;
                        spawn(level,ParticleTypes.END_ROD,origin.add(radius*Mth.cos(a),.28+level.random.nextDouble(),radius*Mth.sin(a)),
                                .16*Mth.cos(a),.035,.16*Mth.sin(a));
                    }
                }
                case AWAKENING -> stepAwakening(level, progress);
                case PULSE -> stepPulse(level, progress);
                case SLASH -> stepSlash(level, progress);
                case RAGE -> stepRage(level, progress);
                case DEVOUR -> stepDevour(level, progress);
                case DIGEST -> stepDigest(level, progress);
                case REAP -> stepReap(level, progress);
                case SOULBURN -> stepSoulburn(level, progress);
            }
            return ++tick < maxTicks;
        }

        private void stepAwakening(ClientLevel level, float progress) {
            Entity caster = knight == 4 ? level.getEntity(entityId) : null;
            Vec3 center = caster == null ? origin : caster.position();
            double height = progress * (knight >= 4 ? 18 : 10.5);
            for (int arm = 0; arm < 2; arm++) {
                float angle = tick * 0.42F + arm * Mth.PI;
                double radius = 1.2 - progress * 0.4;
                Vec3 pos = center.add(Mth.cos(angle) * radius, 0.2 + height, Mth.sin(angle) * radius);
                spawn(level, arm == 0 ? KNIGHT_ACCENT[knight] : secondaryFor(knight),
                        pos, Mth.cos(angle) * 0.06, 0.10, Mth.sin(angle) * 0.06);
            }
            if (tick == 0 || tick == 10) {
                for (int i = 0; i < 12; i++) {
                    float angle = i * Mth.TWO_PI / 12;
                    spawn(level, ParticleTypes.END_ROD, center.add(0, 1.1 + tick * 0.08, 0),
                            Mth.cos(angle) * 0.34, 0.18 + level.random.nextDouble() * 0.20, Mth.sin(angle) * 0.34);
                }
            }
        }

        private void stepPulse(ClientLevel level, float progress) {
            float r = Mth.lerp(1F - (1F - progress) * (1F - progress), Math.min(0.25F, paramA), paramA);
            int count = 8;
            for (int i = 0; i < count; i++) {
                float a = i * Mth.TWO_PI / count + tick * 0.12F;
                ParticleOptions p = i % 3 == 0 ? ParticleTypes.WITCH : KNIGHT_DUST[0];
                spawn(level, p, origin.add(Mth.cos(a) * r, 0.35 + (i % 3) * 0.28, Mth.sin(a) * r),
                        Mth.cos(a) * 0.05, 0.04, Mth.sin(a) * 0.05);
            }
        }

        private void stepSlash(ClientLevel level, float progress) {
            if (tick == 0) {
                spawn(level, ParticleTypes.SWEEP_ATTACK, origin.add(0, 1.0, 0), 0, 0, 0);
                if (flag) {
                    for (int i = 0; i < 16; i++) {
                        float a = i * Mth.TWO_PI / 16;
                        spawn(level, ParticleTypes.CRIT, origin.add(0, 1.1, 0),
                                Mth.cos(a) * 0.24, 0.15, Mth.sin(a) * 0.24);
                    }
                }
                if (knight == 3) {
                    for (int i = 0; i < 12; i++) {
                        double ox = (level.random.nextDouble() - 0.5) * 0.9;
                        double oz = (level.random.nextDouble() - 0.5) * 0.9;
                        spawn(level, ParticleTypes.SOUL, origin.add(ox, 0.6 + level.random.nextDouble(), oz), 0, 0.11, 0);
                    }
                }
            }
            // Sweeping crescent arc across 150 degrees
            float baseRad = (float) Math.toRadians(paramA + 90.0);
            float startArc = -1.30F;
            float endArc = 1.30F;
            float curStart = Mth.lerp(progress, startArc, endArc - 0.35F);
            for (int i = 0; i < 5; i++) {
                float t = i / 4F;
                float a = baseRad + Mth.lerp(t, curStart, curStart + 0.55F);
                double r = knight == 3 ? 2.15 + 0.55 * Mth.sin(t * Mth.PI) : 1.45 + 0.35 * Mth.sin(t * Mth.PI);
                double yOff = 1.05 + (t - 0.5) * (knight == 1 ? 0.65 : -0.45);
                Vec3 p = origin.add(Mth.cos(a) * r, yOff, Mth.sin(a) * r);
                spawn(level, i % 2 == 0 ? KNIGHT_DUST[knight] : KNIGHT_ACCENT[knight], p, 0, 0.02, 0);
                if (i % 3 == 0) {
                    spawn(level, knight == 1 ? ParticleTypes.FLAME : ParticleTypes.SOUL_FIRE_FLAME,
                            p, Mth.cos(a) * 0.05, 0.04, Mth.sin(a) * 0.05);
                }
            }
        }

        private void stepRage(ClientLevel level, float progress) {
            Entity holder = entityId >= 0 ? level.getEntity(entityId) : null;
            Vec3 base = holder != null ? holder.position() : origin;
            float r = 0.7F + progress * 1.6F;
            for (int i = 0; i < 6; i++) {
                float a = i * Mth.TWO_PI / 6 + tick * 0.32F;
                spawn(level, i % 2 == 0 ? ParticleTypes.FLAME : KNIGHT_DUST[1],
                        base.add(Mth.cos(a) * r, 0.3 + progress * 1.4, Mth.sin(a) * r), 0, 0.06, 0);
                if (i % 4 == 0) {
                    spawn(level, KNIGHT_ACCENT[1],
                            base.add(Mth.cos(-a) * 0.95, 1.0, Mth.sin(-a) * 0.95), 0, 0.03, 0);
                }
            }
        }

        private void stepDevour(ClientLevel level, float progress) {
            // Imploding void vortex pulling inward toward origin
            float r = paramA * (1.0F - progress * 0.88F);
            for (int i = 0; i < 7; i++) {
                float a = i * Mth.TWO_PI / 7 + tick * 0.45F;
                Vec3 pos = origin.add(Mth.cos(a) * r, 0.7 + 0.5 * Mth.sin(a * 2 + tick), Mth.sin(a) * r);
                Vec3 pull = origin.add(0, 1.0, 0).subtract(pos).scale(0.18);
                spawn(level, i % 3 == 0 ? ParticleTypes.LARGE_SMOKE : (i % 3 == 1 ? KNIGHT_DUST[2] : ParticleTypes.PORTAL),
                        pos, pull.x, pull.y, pull.z);
            }
        }

        private void stepDigest(ClientLevel level, float progress) {
            float r = 0.5F + progress * 3.2F;
            for (int i = 0; i < 8; i++) {
                float a = i * Mth.TWO_PI / 8 - tick * 0.25F;
                spawn(level, i % 3 == 0 ? KNIGHT_ACCENT[2] : (i % 2 == 0 ? KNIGHT_DUST[2] : ParticleTypes.WITCH),
                        origin.add(Mth.cos(a) * r, 0.35 + progress * 1.4, Mth.sin(a) * r), 0, 0.05, 0);
            }
        }

        private void stepSoulburn(ClientLevel level, float progress) {
            Entity player = level.getEntity(entityId);
            Vec3 base = player == null ? origin : player.position();
            for (int i = 0; i < 4; i++) {
                float angle = tick * 0.52F + i * Mth.HALF_PI;
                Vec3 point = base.add(Mth.cos(angle) * 0.63, progress * 1.9 + 0.12, Mth.sin(angle) * 0.63);
                spawn(level, i % 2 == 0 ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.SOUL, point, 0, 0.09, 0);
            }
            if (tick == 0) {
                for (int i = 0; i < 24; i++) {
                    float a = Mth.TWO_PI * i / 24;
                    spawn(level, ParticleTypes.END_ROD, base.add(0, 0.24, 0), Mth.cos(a) * 0.26, 0.04, Mth.sin(a) * 0.26);
                }
            }
        }

        private void stepReap(ClientLevel level, float progress) {
            // Curved soul-fire beam streaming from corpse (origin) to pale knight (target)
            Vec3 mid = origin.add(target).scale(0.5).add(0, 1.4, 0);
            for (int s = 0; s < 4; s++) {
                float t = Mth.clamp(progress - s * 0.045F, 0F, 1F);
                Vec3 p = quadBezier(origin.add(0, 0.4, 0), mid, target.add(0, 1.0, 0), t);
                double jitter = 0.14;
                spawn(level, s == 0 ? ParticleTypes.SOUL_FIRE_FLAME : KNIGHT_DUST[3],
                        p.add((level.random.nextDouble() - 0.5) * jitter,
                                (level.random.nextDouble() - 0.5) * jitter,
                                (level.random.nextDouble() - 0.5) * jitter),
                        0, 0.02, 0);
            }
            if (tick == 0) {
                for (int i = 0; i < 14; i++) {
                    float a = i * Mth.TWO_PI / 14;
                    spawn(level, ParticleTypes.SOUL, origin.add(Mth.cos(a) * 0.5, 0.4, Mth.sin(a) * 0.5),
                            0, 0.09, 0);
                }
            }
            if (tick == maxTicks - 1) {
                for (int i = 0; i < 18; i++) {
                    float a = i * Mth.TWO_PI / 18;
                    spawn(level, i % 2 == 0 ? ParticleTypes.SOUL_FIRE_FLAME : KNIGHT_ACCENT[3],
                            target.add(Mth.cos(a) * 1.05, 1.0, Mth.sin(a) * 1.05),
                            Mth.cos(a) * 0.08, 0.04, Mth.sin(a) * 0.08);
                }
            }
        }

        private static Vec3 quadBezier(Vec3 a, Vec3 b, Vec3 c, float t) {
            float u = 1F - t;
            return a.scale(u * u).add(b.scale(2F * u * t)).add(c.scale(t * t));
        }

        private static ParticleOptions secondaryFor(int knight) {
            return switch (knight) {
                case 0 -> ParticleTypes.WITCH;
                case 1 -> ParticleTypes.FLAME;
                case 2 -> ParticleTypes.PORTAL;
                case 4 -> ParticleTypes.END_ROD;
                case 5 -> ParticleTypes.ELECTRIC_SPARK;
                default -> ParticleTypes.SOUL_FIRE_FLAME;
            };
        }
    }
}
