package org.agmas.noellesroles.client.transition;

import io.wifi.starrailexpress.index.TMMSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import org.agmas.noellesroles.game.transition.RoleTransitionPayload;
import org.agmas.noellesroles.game.transition.RoleTransitionTheme;
import org.agmas.noellesroles.game.transition.RoleTransitionTier;

final class RoleTransitionSoundPlayer {
    private final RoleTransitionPayload payload;
    private int playedMask;

    RoleTransitionSoundPlayer(RoleTransitionPayload payload) {
        this.payload = payload;
    }

    void update(Minecraft client, long elapsed) {
        if (payload.muteSound()) {
            return;
        }
        if (payload.quick()) {
            if (reached(1, elapsed, 0)) {
                play(client, SoundEvents.BOOK_PAGE_TURN, 1.08F, 0.45F);
                play(client, SoundEvents.AMETHYST_BLOCK_STEP, 1.25F, 0.24F);
            }
            return;
        }
        if (!RoleTransitionTheme.CORRUPTION.id().equals(payload.themeId())
                || !RoleTransitionTier.GRAND.id().equals(payload.tierId())) {
            return;
        }
        if (reached(1, elapsed, 0)) {
            play(client, SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.78F, 0.30F);
        }
        if (reached(2, elapsed, RoleTransitionAnimation.STRIKE_MS)) {
            play(client, SoundEvents.PLAYER_ATTACK_SWEEP, 0.62F, 0.38F);
            play(client, TMMSounds.UI_PIANO_STINGER, 0.78F, 0.42F);
        }
        if (reached(4, elapsed, 640)) {
            play(client, SoundEvents.SOUL_ESCAPE.value(), 0.85F, 0.48F);
        }
    }

    private boolean reached(int bit, long elapsed, int cueTime) {
        if (elapsed < cueTime || (playedMask & bit) != 0) {
            return false;
        }
        playedMask |= bit;
        return true;
    }

    private static void play(Minecraft client, SoundEvent event, float pitch, float volume) {
        client.getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
    }
}
