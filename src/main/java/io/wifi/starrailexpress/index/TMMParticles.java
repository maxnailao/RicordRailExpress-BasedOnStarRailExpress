package io.wifi.starrailexpress.index;

import dev.doctor4t.ratatouille.util.registrar.ParticleTypeRegistrar;
import io.wifi.StarRailExpressID;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.particle.*;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.particles.SimpleParticleType;

public interface TMMParticles {
    ParticleTypeRegistrar registrar = new ParticleTypeRegistrar(SRE.WATHE_MOD_ID);
    ParticleTypeRegistrar tmmRegistrar = new ParticleTypeRegistrar(StarRailExpressID.TMM_MOD_ID);

    SimpleParticleType SNOWFLAKE = (SimpleParticleType) registrar.create("snowflake", FabricParticleTypes.simple(true));
    SimpleParticleType SAND = (SimpleParticleType) tmmRegistrar.create("sand", FabricParticleTypes.simple(true));
    SimpleParticleType GUNSHOT = (SimpleParticleType) registrar.create("gunshot", FabricParticleTypes.simple(true));
    SimpleParticleType EXPLOSION = (SimpleParticleType) registrar.create("explosion", FabricParticleTypes.simple(true));
    SimpleParticleType BIG_EXPLOSION = (SimpleParticleType) registrar.create("big_explosion", FabricParticleTypes.simple(true));
    SimpleParticleType POISON = (SimpleParticleType) registrar.create("poison", FabricParticleTypes.simple(true));
    SimpleParticleType BLACK_SMOKE = (SimpleParticleType) registrar.create("black_smoke", FabricParticleTypes.simple(true));
    // 星光击杀特效粒子：不走 ratatouille 队列（实测新类型未被刷入注册表，/particle 报未知类型），
    // 直接注册到原版粒子注册表，命名空间 trainmurdermystery 与 assets/.../particles/*.json 一致。
    // 本接口在 SRE.onInitialize 的 initRegistries() 中经 initialize() 触发类初始化，早于注册表冻结，安全。
    SimpleParticleType XINGGUANG_KILL_HAND = Registry.register(BuiltInRegistries.PARTICLE_TYPE,
            StarRailExpressID.TMMId("xingguang_kill_hand"), FabricParticleTypes.simple(true));
    SimpleParticleType XINGGUANG_KILL_ORB = Registry.register(BuiltInRegistries.PARTICLE_TYPE,
            StarRailExpressID.TMMId("xingguang_kill_orb"), FabricParticleTypes.simple(true));

    SimpleParticleType SUN = Registry.register(BuiltInRegistries.PARTICLE_TYPE,
            SRE.id("sun"), FabricParticleTypes.simple(true));

    static void initialize() {
        registrar.registerEntries();
        tmmRegistrar.registerEntries();
    }

    static void registerFactories() {
        ParticleFactoryRegistry.getInstance().register(SUN, SunParticle.Factory::new);
        ParticleFactoryRegistry.getInstance().register(SNOWFLAKE, SnowflakeParticle.Factory::new);
        ParticleFactoryRegistry.getInstance().register(SAND, SandParticle.Factory::new);
        ParticleFactoryRegistry.getInstance().register(GUNSHOT, FlashParticle.GunshotFactory::new);
        ParticleFactoryRegistry.getInstance().register(EXPLOSION, FlashParticle.ExplosionFactory::new);
        ParticleFactoryRegistry.getInstance().register(BIG_EXPLOSION, FlashParticle.BigExplosionFactory::new);
        ParticleFactoryRegistry.getInstance().register(POISON, PoisonParticle.Factory::new);
        ParticleFactoryRegistry.getInstance().register(BLACK_SMOKE, BlackSmokeParticle.Factory::new);
        ParticleFactoryRegistry.getInstance().register(XINGGUANG_KILL_HAND, XingguangKillFxParticle.HandFactory::new);
        ParticleFactoryRegistry.getInstance().register(XINGGUANG_KILL_ORB, XingguangKillFxParticle.OrbFactory::new);
    }
}
