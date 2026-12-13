package io.wifi.starrailexpress.client;

import io.wifi.starrailexpress.client.particle.CustomParticleHandlers;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.util.XueyujihaiSkinHandler;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 血狱棘骸（传承枪皮）击杀特效（仅击杀者可见）：
 * 三条荆棘从高空垂直刺入受害者尸体，入口爆开血雾，随后荆棘驻留并消散。
 *
 * <p>服务端只向击杀者发送一条 {@code CustomParticleS2CPayload}（id =
 * {@link XueyujihaiSkinHandler#KILL_FX_ID}），形状完全由客户端生成。
 */
@Environment(EnvType.CLIENT)
public final class XueyujihaiKillFx {

    public static final net.minecraft.resources.ResourceLocation FX_ID = XueyujihaiSkinHandler.KILL_FX_ID;

    private static final ParticleOptions DARK_BLOOD = new DustParticleOptions(new Vector3f(0.30F, 0.015F, 0.035F), 1.35F);
    private static final ParticleOptions CRIMSON = new DustParticleOptions(new Vector3f(0.78F, 0.05F, 0.08F), 1.05F);
    private static final ParticleOptions BONE = new DustParticleOptions(new Vector3f(0.88F, 0.82F, 0.70F), 0.75F);
    private static final ParticleOptions EMBER = new DustParticleOptions(new Vector3f(1.0F, 0.28F, 0.08F), 0.60F);

    /** 三条荆棘从高空刺下。 */
    private static final int THORN_COUNT = 3;
    private static final float THORN_RADIUS = 0.34F;
    /** 刺入动画：0.35s。 */
    private static final int STAB_TICKS = 7;
    /** 驻留 0.6s。 */
    private static final int HOLD_TICKS = 12;
    /** 消散 0.9s。 */
    private static final int DISSOLVE_TICKS = 18;
    private static final int TOTAL_TICKS = STAB_TICKS + HOLD_TICKS + DISSOLVE_TICKS;

    private static final class Strike {
        final double x, y, z;
        int age = 0;

        Strike(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    private static final List<Strike> STRIKES = new ArrayList<>();

    private XueyujihaiKillFx() {
    }

    public static void register() {
        CustomParticleHandlers.register(FX_ID,
                (level, origin, durationTicks, params) -> {
                    STRIKES.add(new Strike(origin.x, origin.y, origin.z));
                    // 击杀者屏幕边缘红光（服务端只把特效发给击杀者）。
                    XueyujihaiKillGlow.trigger();
                    // 三荆棘刺入音效：本地播放，只有击杀者能听见。
                    Minecraft.getInstance().level.playLocalSound(origin.x, origin.y, origin.z,
                            TMMSounds.ITEM_REVOLVER_XUEYU_KILL, SoundSource.PLAYERS,
                            1.0F, 1.0F, false);
                });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ClientLevel level = client.level;
            if (level == null) {
                STRIKES.clear();
                return;
            }
            Iterator<Strike> it = STRIKES.iterator();
            while (it.hasNext()) {
                Strike s = it.next();
                if (s.age >= TOTAL_TICKS) {
                    it.remove();
                    continue;
                }
                play(level, s);
                s.age++;
            }
        });
    }

    private static void play(ClientLevel level, Strike s) {
        int t = s.age;
        // 荆棘刺入点：胸腹附近（服务端传的是身体中心）
        double entryY = s.y + 0.25D;

        if (t <= STAB_TICKS) {
            float p = t / (float) STAB_TICKS;
            drawStabThorns(level, s, entryY, p, false);
            if (t == STAB_TICKS) {
                spawnImpact(level, s, entryY);
            }
            return;
        }

        if (t <= STAB_TICKS + HOLD_TICKS) {
            drawStabThorns(level, s, entryY, 1.0F, false);
            // 入口余烬与血雾
            for (int i = 0; i < 3; i++) {
                double a = Math.PI * 2.0D * i / 3.0D;
                level.addParticle(EMBER,
                        s.x + Math.cos(a) * THORN_RADIUS,
                        entryY + 0.15D + level.random.nextDouble() * 0.3D,
                        s.z + Math.sin(a) * THORN_RADIUS,
                        0.0D, 0.03D, 0.0D);
            }
            return;
        }

        float fade = (t - STAB_TICKS - HOLD_TICKS) / (float) DISSOLVE_TICKS;
        drawStabThorns(level, s, entryY, 1.0F, true);
        if ((t & 1) == 0) {
            level.addParticle(ParticleTypes.SMOKE,
                    s.x + (level.random.nextDouble() - 0.5D) * 0.7D,
                    entryY + level.random.nextDouble() * 0.8D,
                    s.z + (level.random.nextDouble() - 0.5D) * 0.7D,
                    0.0D, -0.005D, 0.0D);
        }
    }

    /**
     * 画三条从高空刺入的荆棘。p=0 在受害者上方，p=1 尖端没入尸体。
     * dissolve=true 时逐渐减少上半段粒子，表现消散。
     */
    private static void drawStabThorns(ClientLevel level, Strike s, double entryY, float p, boolean dissolve) {
        double topY = entryY + 3.4D;
        double tipY = topY + 0.5D + (entryY - topY - 0.5D) * p;
        if (p >= 1.0F) {
            tipY = entryY;
        }

        for (int i = 0; i < THORN_COUNT; i++) {
            double angle = Math.PI * 2.0D * i / THORN_COUNT + 0.45D;
            double dirX = Math.cos(angle);
            double dirZ = Math.sin(angle);
            double entryX = s.x + dirX * THORN_RADIUS;
            double entryZ = s.z + dirZ * THORN_RADIUS;

            int steps = dissolve ? 4 : 9;
            for (int j = 0; j <= steps; j++) {
                float k = j / (float) steps;
                // 消散时只保留下半段
                if (dissolve && k > 0.55F) {
                    continue;
                }
                // 荆棘顶端向外倾斜，尖端收进尸体
                double lean = 0.34D * k;
                double x = entryX + dirX * lean;
                double z = entryZ + dirZ * lean;
                double y = tipY + (topY - tipY) * k;
                // 每节加一点不规则抖动
                double wobble = Math.sin(i * 2.1D + j * 1.7D) * 0.045D * k;
                ParticleOptions option = k < 0.12F ? BONE : (k < 0.42F ? CRIMSON : DARK_BLOOD);
                level.addParticle(option,
                        x + wobble, y, z - wobble * 0.7D,
                        0.0D, 0.0D, 0.0D);
                // 加粗一点：垂直方向再补一个点
                if (!dissolve && (j & 1) == 0) {
                    level.addParticle(DARK_BLOOD, x, y + 0.06D, z, 0.0D, 0.0D, 0.0D);
                }
            }

            // 刺入瞬间的入口血雾
            if (p > 0.82F && !dissolve) {
                level.addParticle(CRIMSON, entryX, entryY + 0.1D, entryZ,
                        dirX * 0.03D, 0.08D, dirZ * 0.03D);
                level.addParticle(ParticleTypes.CRIMSON_SPORE,
                        entryX, entryY + 0.2D, entryZ,
                        0.0D, 0.03D, 0.0D);
            }
        }
    }

    private static void spawnImpact(ClientLevel level, Strike s, double entryY) {
        for (int i = 0; i < THORN_COUNT; i++) {
            double angle = Math.PI * 2.0D * i / THORN_COUNT + 0.45D;
            double x = s.x + Math.cos(angle) * THORN_RADIUS;
            double z = s.z + Math.sin(angle) * THORN_RADIUS;
            for (int k = 0; k < 10; k++) {
                double a = Math.PI * 2.0D * k / 10.0D;
                ParticleOptions option = k % 3 == 0 ? BONE : (k % 2 == 0 ? CRIMSON : DARK_BLOOD);
                level.addParticle(option,
                        x + Math.cos(a) * 0.12D,
                        entryY + level.random.nextDouble() * 0.35D,
                        z + Math.sin(a) * 0.12D,
                        Math.cos(a) * 0.09D,
                        0.05D + level.random.nextDouble() * 0.10D,
                        Math.sin(a) * 0.09D);
            }
            level.addParticle(ParticleTypes.SOUL, x, entryY + 0.3D, z, 0.0D, 0.05D, 0.0D);
        }
        // 尸体脚下渗出的血环
        for (int i = 0; i < 18; i++) {
            double a = Math.PI * 2.0D * i / 18.0D;
            level.addParticle(DARK_BLOOD,
                    s.x + Math.cos(a) * 0.55D, entryY - 0.85D, s.z + Math.sin(a) * 0.55D,
                    0.0D, 0.0D, 0.0D);
        }
    }

    public static void clear() {
        STRIKES.clear();
    }
}
