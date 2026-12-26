package org.agmas.noellesroles.game.apocalypse;

import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.utils.RoleUtils;

public final class BlackKnightRole extends ApocalypseKnightRole implements CustomWinnerRoleInterface {
    public BlackKnightRole() {
        super("black_knight_famine", 0xA89AC8, false, false, MoodType.FAKE, Integer.MAX_VALUE);
        setNeutrals(true);
    }

    @Override
    public WinStatus checkWin(ServerPlayer player, WinStatus status) {
        if (ApocalypseManager.blackVictory(player)) {
            if (SeventhSealManager.intercept(player.serverLevel(), WinStatus.CUSTOM)) return WinStatus.NONE;
            RoleUtils.customWinnerWin(player.serverLevel(), identifier().getPath(), color());
            return WinStatus.CUSTOM;
        }
        return switch (status) {
            case KILLERS, PASSENGERS -> WinStatus.NONE;
            default -> WinStatus.NOT_MODIFY;
        };
    }

    static boolean devour(ServerPlayer player) {
        return ApocalypseManager.devour(player);
    }

    static boolean release(ServerPlayer player) {
        if (ApocalypseManager.paused(player.serverLevel())) return false;
        boolean ok = PelicanManager.releaseLast(player);
        if (ok) {
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                    net.minecraft.sounds.SoundEvents.SLIME_SQUISH, net.minecraft.sounds.SoundSource.PLAYERS, 1.1F, 0.75F);
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                    net.minecraft.sounds.SoundEvents.PLAYER_BURP, net.minecraft.sounds.SoundSource.PLAYERS, 0.9F, 0.7F);
            io.wifi.starrailexpress.util.ParticleFx.sendCustom(player.serverLevel(),
                    org.agmas.noellesroles.Noellesroles.id("apocalypse_devour"), player.position(), 8, 2.0F);
        }
        return ok;
    }
}
