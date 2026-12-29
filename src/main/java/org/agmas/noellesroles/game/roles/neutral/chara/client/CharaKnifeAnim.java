package org.agmas.noellesroles.game.roles.neutral.chara.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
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
    // 追斩窗口可能在斜劈的下一刻就开启，保留本次劈砍的时间轴。
    private record Action(String name, long start, long end, long readyUntil) {}
    private static final Map<UUID, Action> actions = new HashMap<>();
    private static final DustParticleOptions RUST = new DustParticleOptions(new Vector3f(.48F, .015F, .045F), .48F);
    private static long equipStart = -350;
    private static int lastSlot = -1;
    private static boolean heldReal;
    private static Frame frame = Frame.ZERO;

    private CharaKnifeAnim() {}

    static void clear() {
        actions.clear();
        lastSlot = -1;
        heldReal = false;
        equipStart = -350;
        frame = Frame.ZERO;
    }

    static void predictLocal(Player player, String name, int ticks) {
        if (player == null) return;
        long now = Util.getMillis();
        equipStart = -350;
        actions.put(player.getUUID(), new Action(name, now, now + ticks * 50L, 0));
    }

    static void receive(Minecraft client, CompoundTag tag) {
        UUID id = tag.getUUID("knifeActor");
        String name = tag.getString("knifeAction");
        boolean local = client.player != null && id.equals(client.player.getUUID());
        if (local) equipStart = -350;
        if (name.equals("clear")) {
            Action prev = actions.get(id);
            // 本地刚预测出的挥砍不要被服务端释放前顺手发的 clear 抹掉。
            if (local && prev != null && (prev.name.equals("perfect") || prev.name.equals("stab") || prev.name.equals("riposte"))
                    && Util.getMillis() - prev.start < 180) return;
            actions.remove(id);
            return;
        }
        long now = Util.getMillis();
        long end = now + tag.getInt("knifeActionTicks") * 50L;
        Action previous = actions.get(id);
        // 持续按住右键时原版会自动起下一次蓄力，先播完甩锈，后续举刀由使用状态接管。
        if (name.equals("charge") && previous != null && previous.name.equals("awaken") && now < previous.end) return;
        if (name.equals("riposte_ready") && previous != null && previous.name.equals("perfect") && now < previous.end) {
            actions.put(id, new Action(previous.name, previous.start, previous.end, end));
            return;
        }
        if (local && previous != null && previous.name.equals(name) && now - previous.start < 220) {
            actions.put(id, new Action(name, previous.start, Math.max(previous.end, end), previous.readyUntil));
        } else {
            actions.put(id, new Action(name, now, end, 0));
        }
        if (client.level == null || !(name.equals("perfect") || name.equals("riposte"))) return;
        Player actor = client.level.getPlayerByUUID(id);
        if (actor == null || actor == client.player && client.options.getCameraType().isFirstPerson()) return;
        CharaWorldEffectsRenderer.addSwingArc(actor, name.equals("riposte"));
    }

    static void tick(Minecraft client) {
        var player = client.player;
        if (player == null || client.level == null) return;
        long now = Util.getMillis();
        var iterator = actions.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            Action action = entry.getValue();
            if (now >= action.end) {
                if (now < action.readyUntil)
                    entry.setValue(new Action("riposte_ready", action.end, action.readyUntil, 0));
                else iterator.remove();
                continue;
            }
            if (!action.name.equals("worn_critical") || client.level.getGameTime() % 4 != 0) continue;
            Player actor = client.level.getPlayerByUUID(entry.getKey());
            if (actor == null || !actor.getMainHandItem().is(CharaItems.KNIFE)) continue;
            Vec3 hand = actor.position().add(0, actor.getBbHeight() * .44, 0)
                    .add(Vec3.directionFromRotation(0, actor.yBodyRot + 90).scale(.46 * sign(actor)))
                    .add(actor.getLookAngle().scale(.25));
            client.level.addParticle(RUST, hand.x, hand.y, hand.z, 0, .012, 0);
        }
        ItemStack stack = player.getMainHandItem();
        int slot = player.getInventory().selected;
        boolean real = stack.is(CharaItems.KNIFE) && CharaItems.awakened(stack);
        if (real && (!heldReal || lastSlot != slot) && !actions.containsKey(player.getUUID())) equipStart = now;
        if (!real) equipStart = -350;
        lastSlot = slot;
        heldReal = real;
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
        static final Frame DRAWN = new Frame(.18F, -.10F, .16F, 0, -26, 0, -22);

        Frame to(Frame b, float t) {
            if (t <= 0) return this;
            if (t >= 1) return b;
            return new Frame(Mth.lerp(t, x, b.x), Mth.lerp(t, y, b.y), Mth.lerp(t, z, b.z),
                    Mth.lerp(t, roll, b.roll), Mth.lerp(t, rx, b.rx), Mth.lerp(t, ry, b.ry), Mth.lerp(t, rz, b.rz));
        }

        Frame shake(long now, float scale) {
            return new Frame(x + wave(now, .171) * scale, y + wave(now, .119) * scale, z, roll, rx, ry, rz);
        }
    }

    private static float wave(long now, double speed) {
        return (float) Math.sin(now * speed);
    }

    // 两个混入共享同一帧采样，顿帧边界处手臂和刀刃不会错位。
    public static void applyArm(PoseStack poses, Player player, ItemStack stack, float partial) {
        frame = sample(player, stack, partial, Util.getMillis());
        int s = sign(player);
        poses.translate(s * frame.x, frame.y, frame.z);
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

    private static Frame sample(Player player, ItemStack stack, float partial, long now) {
        Action action = actions.get(player.getUUID());
        String name = action == null ? "" : action.name;
        float age = action == null ? 0 : now - action.start;
        var state = CharaHud.state();
        float breath = .012F * wave(now, .005);
        Frame idle = CharaEffects.isGenocideOwner(player.getUUID()) || state.getInt("frenzy") > 0
                ? new Frame(0, breath, -.06F, 0, -10, 0, 0) : Frame.ZERO;
        if (name.equals("awaken") && age < 620) {
            float lift = ease(age, 0, 140);
            float settle = ease(age, 180, 620);
            if (player.getUseItem().is(CharaItems.KNIFE) && CharaItems.awakened(player.getUseItem()))
                idle = charge(player.getTicksUsingItem() + partial, now);
            float spin = 385 * lift - 25 * ease(age, 180, 295);
            Frame arm = Frame.DRAWN.to(new Frame(-.24F, .26F, -.22F, 0, 0, 0, 0), lift).to(idle, settle);
            return new Frame(arm.x, arm.y, arm.z, arm.roll, arm.rx, arm.ry, spin + arm.rz * settle);
        }
        boolean using = player.getUseItem().is(CharaItems.KNIFE);
        float ticks = player.getTicksUsingItem() + partial;
        if (!CharaItems.awakened(stack))
            return using ? worn(state.getInt("awakenBase") + ticks, now) : Frame.ZERO;
        if (using) return charge(ticks, now);
        float remaining = state.getInt("riposte") - partial;
        Frame ready = new Frame(-.42F, -.14F + breath, -.18F, 0, -14, 12, 148);
        if (name.equals("perfect") && age < 340)
            return swing(false, age, now, remaining > 0 || action.readyUntil > now ? ready : idle);
        if (name.equals("riposte") && age < 340) return swing(true, age, now, idle);
        if (name.equals("stab") && age < 240) {
            Frame tip = new Frame(-.18F, .06F, -.46F, 0, -58, 0, 14);
            return idle.to(tip, ease(age, 0, 65) - ease(age, 85, 240));
        }
        if (name.equals("parry") && age < 220) {
            Frame bounce = new Frame(.22F, .14F, .06F, 0, 8, -22, 20).shake(now, .012F);
            return Frame.GUARD.to(bounce, ease(age, 0, 60)).to(idle, ease(age, 60, 220));
        }
        if (name.equals("guard")) return idle.to(Frame.GUARD, ease(age, 0, 95) * (1 - ease(age, 665, 750)));
        if (remaining > 0) return idle.to(ready, ease(remaining, 0, 3));
        float equip = now - equipStart;
        if (equip < 350) {
            Frame low = new Frame(.16F, -.36F, .10F, 0, 0, 0, -180);
            Frame high = new Frame(0, .04F, 0, 0, 0, 0, 22);
            return low.to(high, ease(equip, 0, 215)).to(idle, ease(equip, 215, 350));
        }
        return idle;
    }

    private static Frame worn(float ticks, long now) {
        float inspect = ease(ticks, 0, CharaItems.WORN_HALF_TICKS);
        float pull = ease(ticks, CharaItems.WORN_HALF_TICKS, 29);
        float tension = ease(ticks, CharaItems.WORN_HALF_TICKS, CharaItems.WORN_AWAKEN_TICKS);
        Frame blade = new Frame(-.22F, .08F, -.18F, 0, 0, 16 * wave(now, .006), 42);
        return Frame.ZERO.to(blade, inspect).to(Frame.DRAWN, pull).shake(now, tension * .012F);
    }

    private static Frame charge(float ticks, long now) {
        float lock = CharaHud.inGreen(ticks) ? 1 : 0;
        float turn = ease(ticks, CharaItems.KNIFE_SWEEP_TICKS, CharaItems.KNIFE_SWEEP_TICKS + 2);
        Frame high = new Frame(.20F, .32F - .05F * lock, .06F - .14F * lock, -14,
                -28 - turn * 8, 12, -26 + turn * 18);
        return Frame.ZERO.to(high.shake(now, lock * .012F), ease(ticks, 0, 8));
    }

    private static Frame swing(boolean reverse, float age, long now, Frame finish) {
        Frame from = reverse ? new Frame(-.48F, -.24F, -.24F, 0, -14, 12, 148)
                : new Frame(.22F, .32F, .04F, 0, -28, 12, -28);
        Frame hit = reverse ? new Frame(.34F, .34F, -.24F, 0, -22, 0, -42)
                : new Frame(-.54F, -.26F, -.28F, 0, -42, 0, 92);
        if (age < 75) return from.to(hit, ease(age, 0, 75));
        if (age < 110) return hit.shake(now, .006F);
        Frame follow = new Frame(hit.x, hit.y, hit.z, 0, hit.rx, 0, hit.rz + (reverse ? -16 : 16));
        return hit.to(follow, ease(age, 110, 158)).to(finish, ease(age, 158, 340));
    }

    static void glint(GuiGraphics g, Player player, long now) {
        Action a = actions.get(player.getUUID());
        if (a == null || !CharaClientConfig.enabled() || !Minecraft.getInstance().options.getCameraType().isFirstPerson()) return;
        boolean reverse = a.name.equals("riposte");
        float age = now - a.start;
        if ((!reverse && !a.name.equals("perfect")) || age < 55 || age >= 165) return;
        float light = ease(age, 55, 75) - ease(age, 110, 165);
        int direction = (reverse ? 1 : -1) * sign(player);
        int span = Math.round(Math.min(125, g.guiWidth() * .32F) * ease(age, 55, 90));
        var poses = g.pose();
        poses.pushPose();
        poses.translate(g.guiWidth() * .5F, g.guiHeight() * .5F, 0);
        poses.mulPose(Axis.ZP.rotationDegrees(direction * 34));
        for (int x = -span; x < span; x += 3) {
            float fade = light * (1 - Math.abs(x) / (float) span);
            int y = direction * x / 13;
            g.fill(x, y - 2, x + 3, y + 3, Math.round(144 * fade) << 24 | 0xFF1434);
            g.fill(x, y, x + 3, y + 1, Math.round(248 * fade) << 24 | 0xF4FCFF);
            g.fill(x, -y, x + 3, 2 - y, Math.round(190 * fade) << 24 | (reverse ? 0xFFD474 : 0xFF4959));
        }
        poses.popPose();
    }

    public static void applyThirdPerson(PlayerModel<?> model, Player player) {
        Action action = actions.get(player.getUUID());
        String name;
        if (action != null) name = action.name;
        else if (player.isUsingItem() && player.getUseItem().is(CharaItems.KNIFE))
            name = CharaItems.awakened(player.getUseItem()) ? "charge" : "worn_charge";
        else return;
        int s = sign(player);
        var main = s > 0 ? model.rightArm : model.leftArm;
        var off = s > 0 ? model.leftArm : model.rightArm;
        long now = Util.getMillis();
        float age = action == null ? 0 : now - action.start;
        float pitch = main.xRot, yaw = main.yRot, roll = main.zRot, body = model.body.yRot;
        float recover = 0;
        switch (name) {
            case "worn_charge" -> {
                model.head.xRot += .22F;
                main.xRot = -.95F;
                main.yRot = -.35F * s;
                off.xRot = -.55F;
                off.yRot = .25F * s;
            }
            case "worn_critical" -> {
                main.xRot = -.45F + .022F * wave(now, .13);
                main.zRot = .44F * s;
                model.body.xRot += .12F;
            }
            case "awaken" -> {
                float lift = ease(age, 0, 140);
                float fall = ease(age, 180, 560);
                main.xRot = -1.1F - .95F * lift + 1.2F * fall;
                main.zRot = (-.2F + 1.08F * lift) * s;
                model.head.xRot -= .16F * (lift - fall);
                model.body.xRot -= .10F * (lift - fall);
                recover = ease(age, 430, 700);
            }
            case "charge" -> {
                main.xRot = -2.35F + model.head.xRot * .45F;
                main.yRot = -.22F * s;
                main.zRot = .34F * s;
                model.body.yRot = -.22F * s;
                off.xRot = -.55F;
                off.zRot = -.18F * s;
            }
            case "guard" -> {
                main.xRot = -1.32F;
                main.yRot = -.68F * s;
                main.zRot = -.28F * s;
                off.xRot = -.95F;
                off.yRot = .42F * s;
            }
            case "parry" -> {
                float recoil = ease(age, 0, 60);
                main.xRot = -1.32F - .53F * recoil;
                main.zRot = (-.28F + recoil) * s;
                recover = ease(age, 100, 500);
            }
            case "riposte_ready" -> {
                main.xRot = .42F;
                main.yRot = .25F * s;
                main.zRot = .36F * s;
                model.body.xRot += .12F;
            }
            case "perfect", "riposte" -> {
                boolean reverse = name.equals("riposte");
                float t = ease(age, 0, 95);
                main.xRot = reverse ? Mth.lerp(t, -.15F, -2.35F) : Mth.lerp(t, -2.45F, -.22F);
                main.yRot = s * (reverse ? Mth.lerp(t, -.80F, .32F) : Mth.lerp(t, -.12F, -.88F));
                main.zRot = s * (reverse ? .46F * t : .34F * (1 - t));
                model.body.yRot = s * (reverse ? .24F - .48F * t : -.24F + .50F * t);
                recover = ease(age, 130, 500);
                if (action.readyUntil > now) {
                    pitch = .42F;
                    yaw = .25F * s;
                    roll = .36F * s;
                    model.body.xRot += .12F * recover;
                }
            }
            case "stab" -> {
                main.xRot = -1.58F + model.head.xRot * .65F;
                recover = Math.clamp(1 - ease(age, 0, 65) + ease(age, 85, 350), 0F, 1F);
            }
            default -> { return; }
        }
        main.xRot = Mth.lerp(recover, main.xRot, pitch);
        main.yRot = Mth.lerp(recover, main.yRot, yaw);
        main.zRot = Mth.lerp(recover, main.zRot, roll);
        model.body.yRot = Mth.lerp(recover, model.body.yRot, body);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.jacket.copyFrom(model.body);
        model.hat.copyFrom(model.head);
    }
}
