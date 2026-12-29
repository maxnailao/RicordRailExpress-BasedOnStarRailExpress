package org.agmas.noellesroles.client;

import dev.doctor4t.ratatouille.client.util.ambience.AmbienceUtil;
import dev.doctor4t.ratatouille.client.util.ambience.BackgroundAmbience;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.util.MyBackgroundAmbience;
import io.wifi.starrailexpress.index.TMMSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.NRSounds;
import org.agmas.noellesroles.role.BounsRoles;
import org.agmas.noellesroles.role.ModRoles;

public class NoellesrolesClientAmbientSounds {

  public static void register() {
    AmbienceUtil.registerBackgroundAmbience(
        new BackgroundAmbience(NRSounds.JESTER_AMBIENT,
            player -> {
              if (SREClient.gameComponent == null)
                return false;
              if (SREClient.gameComponent.isPsychoActive()) {
                var level = Minecraft.getInstance().level;
                if (level == null)
                  return false;
                return (level.players().stream().anyMatch((p) -> {
                  if (SREClient.gameComponent.isRole(p, ModRoles.JESTER)) {
                    if (SREPlayerPsychoComponent.KEY.get(p).getPsychoTicks() > 0) {
                      return true;
                    }
                  }
                  return false;
                }));
              }
              return false;
            },
            1));
    AmbienceUtil.registerBackgroundAmbience(
        new BackgroundAmbience(NRSounds.NYAN_CAT,
            player -> {
              if (SREClient.gameComponent == null)
                return false;
              if (SREClient.gameComponent.isPsychoActive()) {
                var level = Minecraft.getInstance().level;
                if (level == null)
                  return false;
                return (level.players().stream().anyMatch((p) -> {
                  if (SREClient.gameComponent.isRole(p, BounsRoles.CAT_KILLER)) {
                    if (SREPlayerPsychoComponent.KEY.get(p).getPsychoTicks() > 0) {
                      return true;
                    }
                  }
                  return false;
                }));
              }
              return false;
            },
            1));
    AmbienceUtil.registerBackgroundAmbience(
        new MyBackgroundAmbience(NRSounds.MUSIC_CLOCK, SoundSource.MASTER,
            player -> {
              var client = Minecraft.getInstance();
              if (client == null || client.player == null)
                return false;
              if (client.player.hasEffect(ModEffects.OTHERWORLD_AURA))
                return true;
              return false;
            },
            0.8f, 10, 10));
    // 听觉干扰：受影响的玩家耳边循环播放干扰音频，使用 MASTER 声道确保无法被音量设置屏蔽
    AmbienceUtil.registerBackgroundAmbience(
        new MyBackgroundAmbience(NRSounds.OPPOAFIVE, SoundSource.MASTER,
            player -> {
              var client = Minecraft.getInstance();
              if (client == null || client.player == null)
                return false;
              return client.player.hasEffect(ModEffects.TINGJUEGANRAO);
            },
            1.0f, 2, 2));
    // Dream（Dream）狂暴：ROLE_DREAM_PSYCHO 专属追杀音乐，狂暴期间全程循环。
    // 使用音频前置已打包的 starrailexpress:role/dream.ogg，走 MASTER 声道全局播放
    // （避免原 MANHUNT_CHASE 缺少音源文件，以及服务端定点 playSound 只有 24 格且易被隔墙衰减的问题）。
    AmbienceUtil.registerBackgroundAmbience(
        new MyBackgroundAmbience(TMMSounds.ROLE_DREAM_PSYCHO, SoundSource.MASTER,
            player -> {
              if (SREClient.gameComponent == null || !SREClient.gameComponent.isRunning())
                return false;
              return org.agmas.noellesroles.game.roles.killer.dream.client.DreamClientHandler
                  .isAnyDreamBerserk();
            },
            0.9f, 10, 20));
  }
}
