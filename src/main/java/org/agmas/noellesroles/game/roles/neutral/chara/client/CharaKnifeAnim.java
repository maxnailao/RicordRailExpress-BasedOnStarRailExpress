package org.agmas.noellesroles.game.roles.neutral.chara.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaItems;
import org.joml.Vector3f;

public final class CharaKnifeAnim {
    private static final class Action {
        String name;
        final long start;
        long end, readyUntil;
        float release;
        final Frame from;
        boolean hit, kill;
        long confirmedAt;
        long finalAt;
        Action(String name, long start, long end, float release, Frame from) {
            this.name = name;
            this.start = start;
            this.end = end;
            this.release = release;
            this.from = from;
        }
        boolean heavy() { return name.equals("perfect") || name.equals("riposte"); }
        boolean swing() { return heavy() || name.equals("stab"); }
        boolean rising() { return (release > CharaItems.KNIFE_SWEEP_TICKS) != name.equals("riposte"); }
    }
    private static final Map<UUID, Action> actions = new HashMap<>();
    private static Frame frame = Frame.ZERO;
    private static long ascendAt, blockAt;
    private static long equipStart = -500, inspectAt, gazeAt;
    private static int lastSlot = -1, flourish, quietTicks, stare, inspection;
    private static float sprint, previousSprint;
    private static boolean heldReal, inspectSpoke;
    private static UUID watched;
    private static final DustParticleOptions EMBER = new DustParticleOptions(new Vector3f(.9F, .02F, .07F), .45F);

    private CharaKnifeAnim() {}

    private static boolean renderingBody;

    public static void setRenderingBody(boolean rendering) { renderingBody = rendering; }

    static boolean bodyView(Player p) {
        return renderingBody && p == Minecraft.getInstance().player;
    }

    static void clear() {
        actions.clear();
        CharaBladeTrace.clear();
        ascendAt = blockAt = 0;
        lastSlot = -1;
        heldReal = false;
        equipStart = -500;
        inspectAt = gazeAt = quietTicks = stare = 0;
        sprint = previousSprint = 0;
        watched = null;
        frame = Frame.ZERO;
    }

    static void predictLocal(Player player, String name, int ticks, float release) {
        long now = Util.getMillis();
        equipStart = -500;
        Action last = actions.get(player.getUUID());
        if (name.equals("riposte") && last != null) release = last.release;
        actions.put(player.getUUID(), new Action(name, now, now + ticks * 50L, release, frame));
    }

    static void receive(Minecraft client, CompoundTag tag) {
        UUID id = tag.getUUID("knifeActor");
        String name = tag.getString("knifeAction");
        boolean local = client.player != null && id.equals(client.player.getUUID());
        long now = Util.getMillis();
        Action prev = actions.get(id);
        if (local && name.equals("ascend")) ascendAt = now;
        if (local && (name.equals("parry") || name.equals("deflect"))) blockAt = now;
        CharaWorldEffectsRenderer.scar(id, name, tag, now);
        if (name.equals("impact") || name.equals("finish")) {
            if (prev != null && prev.swing()) {
                if (!prev.hit) prev.confirmedAt = now;
                prev.hit = true;
                prev.kill |= name.equals("finish");
            }
            return;
        }
        if (name.equals("final") && prev != null && prev.swing()) {
            prev.finalAt = Math.max(now, prev.start + 145);
            prev.end = prev.finalAt + 540;
            prev.readyUntil = 0;
            return;
        }
        if (local) equipStart = -500;
        if (name.equals("clear")) {
            if (local && prev != null && prev.swing() && now - prev.start < 200) return;
            actions.remove(id);
            return;
        }
        long end = now + tag.getInt("knifeActionTicks") * 50L;
        if (prev != null && now < prev.end) {
            if (name.equals("charge") && prev.name.equals("awaken")) return;
            if (name.equals("riposte_ready") && prev.name.equals("perfect")) {
                prev.readyUntil = end;
                return;
            }
            // 防止迟到的出刀确认覆盖已经按下的反手追斩。
            if (prev.name.equals("riposte") && (name.equals("riposte_ready") || name.equals("perfect"))) return;
            if (prev.swing() && now - prev.start < 250 && (prev.name.equals(name)
                    || !prev.name.equals("riposte") && (name.equals("perfect") || name.equals("stab")))) {
                prev.name = name;
                if (tag.contains("knifeRelease")) prev.release = tag.getFloat("knifeRelease");
                prev.end = Math.max(prev.end, end);
                return;
            }
        }
        float release = tag.getFloat("knifeRelease");
        if (name.equals("worn_charge")) release = tag.getInt("knifeBase");
        actions.put(id, new Action(name, now, end, release, local ? frame : Frame.ZERO));
    }

    static void tick(Minecraft mc) {
        var p = mc.player;
        if (p == null || mc.level == null) return;
        long now = Util.getMillis();
        var it = actions.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            Action a = entry.getValue();
            if (now >= a.end) {
                if (now < a.readyUntil) entry.setValue(new Action("riposte_ready", a.end, a.readyUntil, a.release, Frame.ZERO));
                else it.remove();
            }
        }
        CharaBladeTrace.expire(now);
        ItemStack stack = p.getMainHandItem();
        int slot = p.getInventory().selected;
        boolean real = stack.is(CharaItems.KNIFE) && CharaItems.awakened(stack);
        boolean switched = !heldReal || lastSlot != slot;
        Action a = actions.get(p.getUUID());
        boolean running = p.isSprinting() && !p.isSwimming() && !p.isFallFlying() && !p.isPassenger() && !p.isCrouching();
        if (real && switched && a == null) {
            equipStart = now;
            flourish = running ? 1 : CharaHud.state().getInt("lv") >= 7 && p.getRandom().nextInt(4) == 0 ? 2 : 0;
        }
        if (!real) equipStart = -500;
        lastSlot = slot;
        heldReal = real;
        previousSprint = sprint;
        sprint = running ? Math.min(1F, sprint + .25F) : Math.max(0F, sprint - .2F);
        if (real && running && p.onGround() && CharaEffects.isGenocideOwner(p.getUUID())
                && CharaClientConfig.full() && p.tickCount % 5 == 0) {
            Vec3 side = Vec3.directionFromRotation(0, p.yBodyRot + 90).scale(.38 * sign(p));
            mc.level.addParticle(EMBER, p.getX() + side.x, p.getY() + .07, p.getZ() + side.z, 0, .035, 0);
        }
        if (!real || switched || !CharaClientConfig.full() || CharaMetaMemory.inCalm() || mc.screen != null
                || p.isUsingItem() || a != null || p.swinging || p.hurtTime > 0 || mc.options.keyAttack.isDown()
                || mc.options.keyUse.isDown() || p.getDeltaMovement().horizontalDistanceSqr() > .0008 || !p.onGround()) {
            quietTicks = stare = 0;
            inspectAt = gazeAt = 0;
            watched = null;
            return;
        }
        if (mc.crosshairPickEntity instanceof Player other
                && CharaHud.state().getCompound("forgiven").getBoolean(other.getScoreboardName())) {
            if (!other.getUUID().equals(watched)) {
                watched = other.getUUID();
                stare = 0;
            }
            if (++stare == 65) {
                gazeAt = now;
                if (CharaDialogueOverlay.hasLine("memory.hesitate")) CharaDialogueOverlay.sayGesture("memory.hesitate");
            }
        } else {
            watched = null;
            stare = 0;
        }
        if (++quietTicks >= 160 && quietTicks % 80 == 0 && stare == 0 && p.getRandom().nextInt(3) == 0
                && mc.level.players().stream().noneMatch(o -> o != p && !o.isSpectator() && o.distanceToSqr(p) < 100)) {
            inspection = p.getRandom().nextInt(6);
            if (inspection == 5) inspection = 6;
            if (CharaClientArchive.isSoulless() && p.getRandom().nextInt(5) == 0) inspection = 5;
            inspectAt = now;
            inspectSpoke = false;
            quietTicks = 0;
        }
        if (!inspectSpoke && inspectAge(now) >= 720) {
            inspectSpoke = true;
            CharaDialogueOverlay.sayInspect(switch (inspection) {
                case 0 -> "inspect.glint";
                case 1 -> {
                    var state = CharaHud.state();
                    float hpRatio = (float) state.getInt("hp") / Math.max(1, state.getInt("maxHp"));
                    yield hpRatio < .4F ? "inspect.heart_low" : "inspect.heart";
                }
                case 2 -> "inspect.nines";
                case 3 -> "inspect.remnant";
                case 4 -> "inspect.rewind";
                case 5 -> "inspect.soulless";
                default -> "inspect.lag";
            });
        }
    }

    private static int sign(Player player) {
        return player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
    }

    private static float ease(float value, float from, float to) {
        float t = Math.clamp((value - from) / (to - from), 0F, 1F);
        return t * t * (3 - 2 * t);
    }

    private record Frame(float x, float y, float z, float roll, float rx, float ry, float rz) {
        static final Frame ZERO = new Frame(0, 0, 0, 0, 0, 0, 0);
        static final Frame GUARD = new Frame(-.34F, .16F, -.22F, 0, 8, -22, 56);

        Frame to(Frame b, float t) {
            if (t <= 0) return this;
            if (t >= 1) return b;
            return new Frame(Mth.lerp(t, x, b.x), Mth.lerp(t, y, b.y), Mth.lerp(t, z, b.z),
                    Mth.lerp(t, roll, b.roll), Mth.lerp(t, rx, b.rx), Mth.lerp(t, ry, b.ry), Mth.lerp(t, rz, b.rz));
        }

    }

    private static float wave(long now, double speed) {
        return (float) Math.sin(now * speed);
    }

    // 两个混入共享同一帧采样，顿帧边界处手臂和刀刃不会错位。
    public static void applyArm(PoseStack poses, Player player, ItemStack stack, float partial) {
        long now = Util.getMillis();
        frame = sample(player, stack, partial, now);
        int s = sign(player);
        // 原版持物没有真实肩宽，收势时让刀尖越过准星，给目标上的刀痕留出空间。
        Action action = actions.get(player.getUUID());
        float follow = 0;
        if (action != null && action.heavy()) {
            long age = now - action.start;
            follow = ease(age, 54, 138) * (1 - ease(age, 250, 410));
        }
        poses.translate(s * (frame.x - .31F * follow), frame.y, frame.z);
        if (frame.roll != 0) {
            poses.translate(.56 * s, -.52, -.72);
            poses.mulPose(Axis.ZP.rotationDegrees(s * frame.roll));
            poses.translate(-.56 * s, .52, .72);
        }
    }

    public static void applyItem(PoseStack poses, Player player, ItemStack stack, boolean leftHanded) {
        if ((player.getMainArm() == HumanoidArm.LEFT) != leftHanded) return;
        int s = leftHanded ? -1 : 1;
        poses.mulPose(Axis.XP.rotationDegrees(frame.rx));
        poses.mulPose(Axis.YP.rotationDegrees(s * frame.ry));
        poses.mulPose(Axis.ZP.rotationDegrees(s * frame.rz));
    }

    public static boolean suppressVanillaSwing() {
        var player = Minecraft.getInstance().player;
        if (player == null) return false;
        if (suppressEquip() || player.getUseItem().is(CharaItems.KNIFE) || CharaHud.state().getInt("riposte") > 0) return true;
        Action action = actions.get(player.getUUID());
        return action != null && Util.getMillis() < action.end;
    }

    public static boolean suppressEquip() {
        long now = Util.getMillis();
        var player = Minecraft.getInstance().player;
        Action action = player == null ? null : actions.get(player.getUUID());
        return now - equipStart < 350 || action != null && action.name.equals("awaken") && now - action.start < 620;
    }

    private static final Frame LOW = new Frame(-.08F, -.015F, -.11F, -6, -7, 4, -15);
    private static final Frame RUN = new Frame(-.115F, -.025F, -.17F, -5, -11, 7, -14);
    private static final Frame HIGH = new Frame(-.115F, .32F, -.20F, -10, -22, 16, -25);
    private static final Frame REVERSE = new Frame(-.015F, .51F, -.36F, 14, -9, 32, 126);
    private static final Frame DESCEND = new Frame(-.69F, .36F, -.34F, 13, -8, 58, 111);
    private static final Frame ASCEND = new Frame(-.77F, .30F, -.31F, -7, -14, 57, 34);
    private static final Frame RAISE = new Frame(-.21F, .15F, -.13F, 8, -8, 18, 43);

    private static Frame sample(Player p, ItemStack stack, float partial, long now) {
        Action a = actions.get(p.getUUID());
        float age = a == null ? 0 : now - a.start;
        boolean using = p.getUseItem().is(CharaItems.KNIFE);
        float ticks = p.getTicksUsingItem() + partial;
        var state = CharaHud.state();
        int lv = state.getInt("lv");
        if (!CharaItems.awakened(stack) && (a == null || !a.name.equals("awaken")))
            return using ? worn(state.getInt("awakenBase") + ticks, now) : Frame.ZERO;
        float run = ease(Mth.lerp(partial, previousSprint, sprint), 0, 1);
        float breath = lv >= 19 ? 0 : .011F * wave(now, .004) * (lv >= 13 ? .45F : 1);
        if (lv < 19 && CharaClientConfig.full() && state.getInt("hp") * 5 < state.getInt("maxHp") * 2)
            breath += .013F * wave(now, .012);
        Frame idle = LOW.to(new Frame(-.025F, -.035F, -.18F, 0, -20, 4, 10), ease(lv, 6, 19))
                .to(RUN, run);
        idle = new Frame(idle.x, idle.y + breath * (1 - run), idle.z, idle.roll, idle.rx, idle.ry, idle.rz);
        if (a != null && a.name.equals("awaken") && age < 550) {
            Frame flick = new Frame(-.23F, .15F, -.29F, 14, -10, 48, 119);
            Frame catchBlade = new Frame(.05F, .09F, -.09F, -10, -12, 0, -42);
            Frame finish = using ? charge(ticks, lv, idle) : idle;
            return a.from.to(flick, ease(age, 0, 95)).to(catchBlade, ease(age, 115, 305))
                    .to(finish, ease(age, 305, 550));
        }
        if (using) return charge(ticks, lv, idle);
        if (a != null) {
            switch (a.name) {
                case "stab", "perfect", "riposte" -> {
                    if (a.finalAt > 0 && now >= a.finalAt)
                        return (a.rising() ? ASCEND : DESCEND).to(LOW, ease(now - a.finalAt, 160, 510));
                    Frame finish = a.readyUntil > now ? ready(a.rising()) : idle;
                    if (a.readyUntil > now) finish = finish.to(idle, ease(145 - (a.readyUntil - now), 0, 145));
                    return swing(a, age, lv, finish);
                }
                case "riposte_ready" -> { return ready(a.rising()).to(idle, ease(145 - (a.end - now), 0, 145)); }
                case "guard" -> { return idle.to(Frame.GUARD, guardWeight(a, age)); }
                case "parry", "deflect" -> {
                    Frame recoil = a.name.equals("deflect") ? new Frame(-.17F, .26F, -.12F, -10, 3, -16, -17)
                            : new Frame(.14F, .18F, -.22F, -8, 14, -16, 15);
                    return Frame.GUARD.to(recoil, ease(age, 80, 174)).to(idle, ease(age, 210, 450));
                }
                case "ascend" -> { return a.from.to(LOW, ease(age, 0, 265)).to(REVERSE, ease(age, 385, 595)).to(idle, ease(age, 620, 870)); }
                case "final" -> { return a.from.to(LOW, ease(age, 185, 580)); }
            }
        }
        float equip = now - equipStart;
        if (equip < 350) {
            if (flourish == 1)
                return new Frame(.01F, -.32F, -.12F, -5, -8, 6, -17).to(idle, ease(equip, 0, 210));
            Frame from = flourish == 2 ? new Frame(.12F, -.19F, -.12F, 6, -13, 5, 222)
                    : new Frame(.07F, -.26F, -.08F, 0, 12, -15, 120);
            Frame catchBlade = new Frame(-.11F, .045F, -.17F, -6, -12, 5, -32);
            return from.to(catchBlade, ease(equip, 0, 195)).to(idle, ease(equip, 195, 350));
        }
        if (gazeAt > 0 && now - gazeAt < 3200)
            return idle.to(HIGH, .52F * ease(now - gazeAt, 0, 1800) * (1 - ease(now - gazeAt, 2100, 3200)));
        if (inspectAt > 0 && now - inspectAt < 2400) {
            float t = now - inspectAt;
            if (inspection == 4) t -= 350 * (ease(t, 890, 1100) - ease(t, 1240, 1500));
            Frame inspect = new Frame(-.29F, .19F, -.22F, 5, -10, 43 + 14 * wave((long) t, .004), 22);
            if (inspection == 6) inspect = inspect.to(RAISE, ease(t, 920, 1280));
            return idle.to(inspect, ease(t, 0, 620)).to(idle, ease(t, 1680, 2400));
        }
        return idle;
    }

    private static Frame worn(float t, long now) {
        Frame inspect = new Frame(-.24F, .16F, -.21F, 0, -4, 33 + 12 * wave(now, .005), 38);
        return Frame.ZERO.to(inspect, ease(t, 0, 13)).to(LOW, ease(t, 13, 21))
                .to(RAISE, ease(t, 23, 27)).to(HIGH, ease(t, 27, 36));
    }

    private static Frame charge(float t, int lv, Frame idle) {
        Frame wind = new Frame(-.015F, .36F, -.22F, -15, -26, 10, -44);
        Frame flip = new Frame(-.04F, .245F, -.21F, 4, -16, 24, 65);
        Frame high = lv >= 19 ? HIGH.to(LOW, .27F) : HIGH;
        Frame draw = idle.to(high, ease(t, 0, 8));
        if (lv >= 19 && t < 8) draw = new Frame(draw.x, draw.y, draw.z, draw.roll,
                draw.rx, draw.ry, Mth.lerp(ease(t, 0, 4), idle.rz, high.rz));
        return draw.to(wind, ease(t, 17, 21)).to(flip, ease(t, 21, 24))
                .to(REVERSE, ease(t, 24, 28)).to(LOW, ease(t, 42, 49));
    }

    private static Frame ready(boolean rising) {
        return rising ? ASCEND.to(HIGH, .72F) : DESCEND.to(REVERSE, .82F);
    }

    private static float guardWeight(Action a, float age) {
        float guardDur = Math.max(200F, a.end - a.start);
        return ease(age, 0, 95) * (1 - ease(age, guardDur - 90F, guardDur));
    }

    private static Frame swing(Action a, float age, int lv, Frame idle) {
        boolean up = a.rising(), heavy = !a.name.equals("stab");
        float hitTime = heavy ? (lv >= 19 ? 86 : 106) : 88;
        float hold = a.hit ? (heavy ? 55 : 23) : 0;
        float pauseAt = Math.max(hitTime, a.confirmedAt - a.start);
        float time = age - Math.clamp(age - pauseAt, 0, hold);
        Frame impact = heavy ? (up ? ASCEND : DESCEND) : up
                ? new Frame(-.33F, .29F, -.52F, 2, -37, 24, 124)
                : new Frame(-.38F, .015F, -.37F, 12, -25, 3, 50);
        Frame follow = new Frame(impact.x - (a.hit ? .035F : .14F), impact.y + (up ? .06F : -.055F),
                impact.z + .04F, impact.roll, impact.rx, impact.ry, impact.rz + (up ? -12 : 10));
        Frame start = a.from;
        Frame pull = new Frame(start.x + .045F, start.y + (up ? -.034F : .038F), start.z + .02F,
                start.roll, start.rx, start.ry, start.rz + (up ? 8 : -8));
        float lead = heavy ? hitTime * .36F : 14;
        float t = Math.clamp((time - lead) / (hitTime - lead), 0F, 1F);
        Frame cut = start.to(pull, ease(time, 0, lead)).to(impact, t * t * (2.65F - 1.65F * t));
        float arc = (float) Math.sin(Math.PI * t);
        cut = new Frame(cut.x, cut.y + .08F * arc, cut.z - .14F * arc, cut.roll, cut.rx, cut.ry, cut.rz);
        float end = heavy ? 375 : 300;
        if (!heavy && a.hit && !up) {
            follow = new Frame(follow.x, follow.y - .19F, follow.z, follow.roll, follow.rx, follow.ry, follow.rz + 22);
        }
        Frame settle = cut.to(follow, ease(time, hitTime, hitTime + 70));
        if (a.kill && a.readyUntil == 0 && lv < 19)
            settle = settle.to(RAISE, ease(time, hitTime + 70, end - 85));
        return settle.to(idle, ease(time, a.kill && lv < 19 ? end - 85 : hitTime + 70, end));
    }

    public static void applyThirdPerson(PlayerModel<?> model, Player p, float limbAmount) {
        int s = sign(p);
        var main = s > 0 ? model.rightArm : model.leftArm;
        var off = s > 0 ? model.leftArm : model.rightArm;
        long now = Util.getMillis();
        Action a = actions.get(p.getUUID());
        boolean real = CharaItems.awakened(p.getMainHandItem());
        boolean boss = CharaEffects.isGenocideOwner(p.getUUID());
        boolean using = p.getUseItem().is(CharaItems.KNIFE);
        if (p.isFallFlying() || p.isSwimming() || p.isPassenger()) return;
        if (bodyView(p)) {
            float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
            frame = sample(p, p.getMainHandItem(), partial, now);
            float pitch = Mth.clamp(model.head.xRot, -1.1F, 1.45F);
            float run = ease(Mth.lerp(partial, previousSprint, sprint), 0, 1);
            float phase = p.walkAnimation.position(partial) * .6662F;
            float stride = ease(limbAmount, .02F, .9F);
            float sweep = ease(-frame.x, .25F, .70F);
            float lift = ease(frame.y, .015F, .33F);
            float free = (1 - lift) * (1 - sweep);
            float step = stride * free * Mth.cos(phase);
            float sway = stride * free * Mth.sin(phase);
            float reach = 1 - ease(pitch, .25F, 1.18F);
            float carry = run * free;
            // 平视时把手腕留在画面下缘。斩击由持刀肩带动，空手向反方向收回。
            main.z -= (4.15F + sweep * 1.85F - carry * .55F + step * .38F) * reach;
            main.x += s * (sweep * 1.9F - carry * .30F);
            main.xRot = pitch * .62F - 1.396F - frame.y * .88F - .12F * sweep
                    + carry * .10F + step * (.07F + run * .055F);
            main.yRot = s * (frame.x * 1.12F + .055F * free - .08F * (1 - free) - sweep * .32F + sway * .045F);
            main.zRot = s * (.16F + frame.roll * Mth.DEG_TO_RAD * .40F + carry * .09F);
            if (p.getOffhandItem().isEmpty()) {
                float counter = stride * free * Mth.cos(phase - .37F);
                float brace = lift * (1 - sweep);
                off.z -= reach * (4.45F + counter * .70F - sweep * 2.2F);
                off.xRot = pitch * .71F - 1.32F - .12F * brace + .29F * sweep
                        - (.095F + run * .18F) * counter + .018F * wave(now, .003);
                off.yRot = s * (.29F + .12F * brace - .20F * sweep + .07F * sway);
                off.zRot = -s * (.13F + .08F * carry + .12F * sweep);
            }
            model.rightSleeve.copyFrom(model.rightArm);
            model.leftSleeve.copyFrom(model.leftArm);
            return;
        }
        if (real && !p.isCrouching()) {
            // 保留原版步态的相位，出刀收势时直接混回当下的摆臂位置。
            float stride = ease(limbAmount, .08F, 1F);
            float rest = boss ? -.13F : main.xRot;
            main.xRot = Mth.lerp(stride, rest, .27F + main.xRot * .40F);
            main.zRot = Mth.lerp(boss ? 1 : stride, main.zRot, .13F * s);
            (s > 0 ? model.rightSleeve : model.leftSleeve).copyFrom(main);
        }
        if (a == null && !using) return;
        String name = a != null ? a.name : real ? "charge" : "worn_charge";
        float age = a == null ? 0 : now - a.start;
        float aim = model.head.xRot * .52F;
        float pitch = -.27F, yaw = .06F, roll = .08F, turn = 0, lean = 0, weight = 1;
        float counter = -.25F, head = 0;
        switch (name) {
            case "worn_charge" -> {
                float t = a == null ? p.getTicksUsingItem() : a.release + age / 50F;
                float inspect = ease(t, 0, 13) * (1 - ease(t, 13, 22));
                head = .22F * inspect;
                pitch -= .72F * inspect;
                yaw -= .49F * inspect;
                counter -= .31F * inspect;
                weight = inspect;
            }
            case "worn_critical" -> {
                float pull = ease(age, 140, 800);
                pitch = -.23F - .38F * pull;
                roll = .09F + .43F * pull;
                turn = -.27F * pull;
                lean = .11F * pull;
                head = .17F * pull;
                counter = -.27F - .46F * pull;
            }
            case "awaken" -> {
                float cut = ease(age, 0, 115), rest = ease(age, 130, 540);
                pitch = -.61F - 1.15F * cut;
                roll = .52F + .64F * cut;
                turn = -.27F + .66F * cut;
                head = .17F - .35F * cut;
                weight = 1 - rest;
            }
            case "charge" -> {
                float t = a == null ? p.getTicksUsingItem() : age / 50F;
                float flip = ease(t, 21, 28);
                weight = ease(t, 0, 7);
                pitch = Mth.lerp(flip, boss ? -1.85F : -2.37F, -.55F) + aim;
                roll = .35F + .22F * flip;
                yaw = -.18F + .36F * flip;
                turn = -.40F + .16F * flip;
                lean = .07F + .13F * flip;
                counter = -.64F + .34F * flip;
            }
            case "guard", "parry", "deflect" -> {
                boolean guard = name.equals("guard");
                float bounce = guard ? 0 : ease(age, 80, 174);
                pitch = -1.38F + aim - (name.equals("deflect") ? .83F : .20F) * bounce;
                yaw = -.71F + .95F * bounce;
                roll = -.31F + .73F * bounce;
                turn = .23F - .6F * bounce;
                counter = -.57F;
                lean = .09F - .18F * bounce;
                weight = guard ? guardWeight(a, age) : 1 - ease(age, 210, 450);
            }
            case "riposte_ready" -> {
                boolean up = a.rising();
                pitch = (up ? -2.04F : -.55F) + aim;
                yaw = -.69F;
                turn = .34F;
                lean = .13F;
                weight = ease(a.end - now, 0, 145);
            }
            case "perfect", "riposte", "stab" -> {
                boolean up = a.rising(), heavy = !name.equals("stab");
                float hit = heavy ? boss ? 86 : 106 : 88;
                float time = age - (a.hit ? Math.clamp(age - Math.max(hit, a.confirmedAt - a.start), 0, heavy ? 55 : 23) : 0);
                float t = ease(time, heavy ? hit * .36F : 10, hit);
                float twist = ease(time, 0, hit - 12);
                boolean second = name.equals("riposte");
                float from = second ? up ? -.55F : -2.04F : up ? -.55F : boss ? -1.85F : -2.37F;
                float to = heavy ? up ? -2.19F : -.42F : -1.55F;
                pitch = Mth.lerp(t, from, to) + aim;
                yaw = Mth.lerp(t, second ? -.69F : up ? .18F : -.18F, second ? .48F : heavy ? -.92F : -.10F);
                roll = Mth.lerp(t, up ? .57F : .35F, up ? .25F : -.08F);
                turn = Mth.lerp(twist, second ? .34F : -.40F, second ? -.47F : .51F);
                counter = -.48F + .76F * twist;
                lean = .07F + .19F * (float)Math.sin(twist * 2.6);
                float recover = ease(time, hit + 35, heavy ? 385 : 305);
                if (a.readyUntil > now) {
                    pitch = Mth.lerp(recover, pitch, (up ? -2.04F : -.55F) + aim);
                    yaw = Mth.lerp(recover, yaw, -.69F);
                    turn = Mth.lerp(recover, turn, .34F);
                    lean = Mth.lerp(recover, lean, .13F);
                } else weight = a.finalAt == 0 ? 1 - recover : 1 - ease(now - a.finalAt, 160, 515);
            }
            case "ascend", "final" -> {
                head = .29F * (1 - ease(age, 300, 690));
                pitch = -.12F - .48F * ease(age, 385, 520);
                roll = .18F;
                weight = 1 - ease(age, 530, 885);
            }
            default -> { return; }
        }
        if (p.isCrouching()) lean *= .42F;
        model.head.xRot += head * weight;
        model.body.yRot += turn * s * weight;
        model.body.xRot += lean * weight;
        main.xRot = Mth.lerp(weight, main.xRot, pitch);
        main.yRot = Mth.lerp(weight, main.yRot, yaw * s);
        main.zRot = Mth.lerp(weight, main.zRot, roll * s);
        off.xRot = Mth.lerp(weight, off.xRot, counter);
        off.zRot -= .32F * s * turn * weight;
        float drop = Math.max(0, lean * weight) * 3.3F;
        // 模型的手臂与上身是同级节点，躯干转动时须同步肩关节。
        float angle = model.body.yRot;
        main.x = -s * 5 * Mth.cos(angle);
        main.z = s * 5 * Mth.sin(angle);
        off.x = -main.x;
        off.z = -main.z;
        main.y += drop;
        off.y += drop;
        model.body.y += drop;
        model.head.y += drop;
        if (p.onGround()) {
            float brace = lean * weight * (p.isSprinting() ? .28F : .85F);
            model.rightLeg.xRot -= brace * s;
            model.leftLeg.xRot += brace * s;
        }
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.jacket.copyFrom(model.body);
        model.hat.copyFrom(model.head);
    }

    public static void thirdGrip(PoseStack poses, Player p) {
        if (bodyView(p) && !p.isSwimming() && !p.isFallFlying() && !p.isPassenger()) {
            poses.scale(.70F, .70F, .70F);
            float carry = 1 - ease(Math.max(frame.y, -frame.x - .13F), .02F, .30F);
            poses.mulPose(Axis.XP.rotationDegrees(-8 + frame.rx * .46F + 14 * carry));
            poses.mulPose(Axis.YP.rotationDegrees(sign(p) * 18 * carry));
            poses.mulPose(Axis.ZP.rotationDegrees(sign(p) * (frame.rz + 23 * carry)));
            return;
        }
        var a = actions.get(p.getUUID());
        float roll = 0;
        if (a != null) {
            float age = Util.getMillis() - a.start;
            roll = switch (a.name) {
                case "worn_critical" -> 140 * ease(age, 235, 850);
                case "awaken" -> 140 - 170 * ease(age, 0, 245) + 30 * ease(age, 245, 540);
                case "charge" -> 140 * ease(age, 1050, 1400);
                case "perfect", "riposte", "stab" -> Mth.lerp(ease(age, 25, 120), a.rising() ? 140 : 0,
                        a.rising() ? 0 : 140) * (a.readyUntil > 0 ? 1 : 1 - ease(age, 215, 420));
                case "riposte_ready" -> a.rising() ? 0 : 140 * ease(a.end - Util.getMillis(), 0, 145);
                case "guard" -> 52 * guardWeight(a, age);
                case "deflect", "parry" -> 52 * (1 - ease(age, 80, 174));
                case "ascend" -> 175 * (ease(age, 340, 550) - ease(age, 540, 830));
                default -> 0;
            };
        }
        poses.mulPose(Axis.ZP.rotationDegrees(roll * sign(p)));
    }

    record Sweep(long age, boolean rising, boolean riposte, boolean hit) {}

    static Sweep sweep(Player p, long now) {
        var a = actions.get(p.getUUID());
        if (a == null || !a.heavy() || now - a.start >= 220) return null;
        long age = now - a.start;
        if (p == Minecraft.getInstance().player && CharaHud.state().getInt("lv") >= 19) age += 20;
        return new Sweep(age, a.rising(), a.name.equals("riposte"), a.hit);
    }

    static int trailDuration(Player p, long now) {
        var a = actions.get(p.getUUID());
        if (a == null || now - a.start > (a.swing() ? 150 : 200)) return 0;
        return switch (a.name) {
            case "stab" -> 90;
            case "deflect", "parry" -> 145;
            case "awaken" -> 210;
            default -> 0;
        };
    }

    static long trailStart(Player p) {
        var a = actions.get(p.getUUID());
        return a == null ? 0 : a.start;
    }

    static boolean confirmed(Player p) {
        var action = actions.get(p.getUUID());
        return action != null && action.swing() && action.hit;
    }

    static boolean busy(Player p, long now) {
        var a = actions.get(p.getUUID());
        return heldReal && sprint > 0 || p.getUseItem().is(CharaItems.KNIFE)
                || a != null && now < a.end || inspectAge(now) >= 0;
    }

    static long ascendAge(long now) { return ascendAt == 0 ? Long.MAX_VALUE : now - ascendAt; }
    static long blockAge(long now) { return blockAt == 0 ? Long.MAX_VALUE : now - blockAt; }
    static int inspection() { return inspection; }

    static int bladeTint(Player p, long now) {
        var a = actions.get(p.getUUID());
        if (a == null) return 0;
        long age = now - a.start;
        return switch (a.name) {
            case "parry", "deflect" -> age < 90 ? 0xFFFFFFFF : 0;
            case "ascend" -> age < 220 ? 0xFFFFFFFF : 0;
            case "awaken" -> age < 100 ? 0xFFFFF6EF : 0;
            default -> 0;
        };
    }

    static boolean awakening(Player p) {
        var a = actions.get(p.getUUID());
        return a != null && a.name.equals("awaken");
    }

    static float fillBlade(Player p, long now) {
        var a = actions.get(p.getUUID());
        return a != null && a.name.equals("ascend") ? 1 - ease(now - a.start, 220, 640) : 0;
    }

    static float inspectAge(long now) { return inspectAt == 0 || now - inspectAt >= 2400 ? -1 : now - inspectAt; }
}
