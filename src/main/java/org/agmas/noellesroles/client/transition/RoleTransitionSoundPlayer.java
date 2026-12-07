package org.agmas.noellesroles.client.transition;

import io.wifi.starrailexpress.index.TMMSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import org.agmas.noellesroles.game.transition.RoleTransitionPayload;
import org.agmas.noellesroles.game.transition.RoleTransitionTheme;
import org.agmas.noellesroles.game.transition.RoleTransitionTier;
import org.agmas.noellesroles.role.ModRoles;

final class RoleTransitionSoundPlayer {
    private final Cue[] cues;
    private final float volumeScale;
    private int nextCue;

    RoleTransitionSoundPlayer(RoleTransitionPayload payload, RoleTransitionTheme theme) {
        volumeScale = theme == RoleTransitionTheme.AWAKENING && ModRoles.PRIEST_ID.equals(payload.newRoleId())
                ? 0.35F : 1F;
        boolean grand = RoleTransitionTier.GRAND.id().equals(payload.tierId());
        cues = payload.muteSound() ? Cue.NONE : payload.quick() ? Cue.QUICK
                : payload.openingTicket() ? Cue.OPENING : switch (theme) {
            case AWAKENING -> grand ? Cue.AWAKENING_GRAND : Cue.AWAKENING;
            case CORRUPTION -> grand ? Cue.CORRUPTION_GRAND : Cue.CORRUPTION;
            case DISGUISE -> grand ? Cue.DISGUISE_GRAND : Cue.DISGUISE;
            case FATE -> grand ? Cue.FATE_GRAND : Cue.FATE;
            case FACTION -> Cue.FACTION;
        };
    }

    void update(Minecraft client, long elapsed) {
        while (nextCue < cues.length && elapsed >= cues[nextCue].at()) {
            Cue cue = cues[nextCue++];
            play(client, cue.sound(), cue.pitch(), cue.volume() * volumeScale);
        }
    }

    static void play(Minecraft client, SoundEvent event, float pitch, float volume) {
        client.getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
    }

    private record Cue(int at, SoundEvent sound, float pitch, float volume) {
        private static final Cue[] NONE = {};
        private static final Cue[] QUICK = {
                new Cue(0, SoundEvents.BOOK_PAGE_TURN, 1.08F, 0.45F),
                new Cue(0, SoundEvents.AMETHYST_BLOCK_STEP, 1.25F, 0.24F)
        };
        private static final Cue[] AWAKENING = {
                new Cue(0, SoundEvents.AMETHYST_BLOCK_CHIME, 1.18F, 0.40F),
                new Cue(330, SoundEvents.BEACON_ACTIVATE, 1.06F, 0.20F),
                new Cue(590, SoundEvents.EXPERIENCE_ORB_PICKUP, 1.25F, 0.38F)
        };
        private static final Cue[] AWAKENING_GRAND = {
                AWAKENING[0], AWAKENING[1], new Cue(460, TMMSounds.UI_PIANO_STINGER, 1.08F, 0.43F), AWAKENING[2]
        };
        private static final Cue[] CORRUPTION = {
                new Cue(0, SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.82F, 0.27F),
                new Cue(460, SoundEvents.PLAYER_ATTACK_SWEEP, 0.70F, 0.44F)
        };
        private static final Cue[] CORRUPTION_GRAND = {
                CORRUPTION[0], CORRUPTION[1], new Cue(460, TMMSounds.UI_PIANO_STINGER, 0.78F, 0.42F),
                new Cue(640, SoundEvents.SOUL_ESCAPE.value(), 0.85F, 0.48F)
        };
        private static final Cue[] DISGUISE = {
                new Cue(120, SoundEvents.BOOK_PAGE_TURN, 1.0F, 0.34F),
                new Cue(460, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.12F, 0.34F)
        };
        private static final Cue[] DISGUISE_GRAND = {
                new Cue(0, SoundEvents.ILLUSIONER_PREPARE_MIRROR, 0.94F, 0.35F),
                new Cue(460, SoundEvents.BOOK_PAGE_TURN, 0.95F, 0.43F),
                new Cue(600, SoundEvents.AMETHYST_BLOCK_HIT, 1.35F, 0.40F)
        };
        private static final Cue[] FATE = {
                new Cue(150, SoundEvents.LEVER_CLICK, 0.80F, 0.36F),
                new Cue(460, SoundEvents.DISPENSER_DISPENSE, 1.15F, 0.32F),
                new Cue(580, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.12F, 0.35F)
        };
        private static final Cue[] FATE_GRAND = {
                new Cue(0, SoundEvents.BELL_BLOCK, 0.35F, 0.43F),
                new Cue(460, TMMSounds.UI_PIANO_STINGER, 0.95F, 0.44F),
                new Cue(600, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.25F, 0.42F)
        };
        private static final Cue[] FACTION = {
                new Cue(0, SoundEvents.UI_BUTTON_CLICK.value(), 1.32F, 0.20F),
                new Cue(350, SoundEvents.AMETHYST_BLOCK_CHIME, 1.15F, 0.30F)
        };
        private static final Cue[] OPENING = {
                FACTION[0],
                new Cue(RoleTransitionAnimation.OPENING_STAMP_MS, SoundEvents.DISPENSER_DISPENSE, 1.55F, 0.24F),
                FACTION[1]
        };
    }
}
