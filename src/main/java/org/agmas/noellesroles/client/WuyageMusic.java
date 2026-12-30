package org.agmas.noellesroles.client;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.musicbox.MusicBoxSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import org.agmas.noellesroles.packet.WuyageMusicS2CPacket;
import org.agmas.noellesroles.role.ModRoles;

/** 战无不胜单独播放，不打断同曲目的音乐盒或结算音乐。 */
final class WuyageMusic extends AbstractTickableSoundInstance {
    private static WuyageMusic current;
    private int remaining = WuyageMusicS2CPacket.DURATION_SECONDS * 20;

    private WuyageMusic() {
        super(MusicBoxSounds.MUSICBOX_ZHANWUBUSHENG, SoundSource.RECORDS, SoundInstance.createUnseededRandom());
        relative = true;
        attenuation = Attenuation.NONE;
    }

    static void play(Minecraft client) {
        if (client.player == null || client.level == null) return;
        if (current != null) client.getSoundManager().stop(current);
        current = new WuyageMusic();
        client.getSoundManager().play(current);
    }

    @Override
    public void tick() {
        var player = Minecraft.getInstance().player;
        if (player == null || player.isSpectator() || !player.isAlive() || --remaining <= 0
                || !SREGameWorldComponent.KEY.get(player.level()).isRunning()
                || !SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.WUYAGE_NANBANJIUUBIEBAN)) {
            stop();
            if (current == this) current = null;
            return;
        }
        if (remaining < 10) volume = remaining / 10f;
    }
}
