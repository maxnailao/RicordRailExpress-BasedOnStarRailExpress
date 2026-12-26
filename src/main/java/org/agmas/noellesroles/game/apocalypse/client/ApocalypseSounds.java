package org.agmas.noellesroles.game.apocalypse.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

final class ApocalypseSounds {
    static void play(String key, Vec3 position) {
        switch (key) {
            case "soul_awaken" -> {
                sound(null, SoundEvents.BELL_RESONATE, .7f, .65f);
                sound(null, SoundEvents.TOTEM_USE, .8f, .55f);
                sound(null, SoundEvents.BEACON_ACTIVATE, 1.25f, .4f);
            }
            case "judge_awaken" -> {
                sound(null, SoundEvents.ANVIL_LAND, .6f, .65f);
                sound(null, SoundEvents.LIGHTNING_BOLT_THUNDER, .9f, .5f);
                play("siren", null);
            }
            case "chime" -> sound(null, SoundEvents.AMETHYST_BLOCK_CHIME, 1.5f, .6f);
            case "stamp" -> sound(null, SoundEvents.ANVIL_PLACE, .5f, .6f);
            case "wave" -> {
                sound(position, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.4f, .65f);
                sound(position, SoundEvents.PLAYER_ATTACK_SWEEP, .7f, .45f);
            }
            case "bell" -> {
                if (position != null && Minecraft.getInstance().player != null) {
                    var ear = Minecraft.getInstance().player.getEyePosition();
                    if (ear.distanceToSqr(position) < 48 * 48)
                        sound(ear.lerp(position, 1.0 / 3), SoundEvents.BELL_BLOCK, .7f, .7f);
                }
            }
            case "risen" -> {
                play("bell", position);
                sound(position, SoundEvents.TOTEM_USE, 1, .65f);
            }
            case "broken" -> sound(position, SoundEvents.GLASS_BREAK, .88f, .6f);
            case "sanctuary" -> sound(position, SoundEvents.BEACON_ACTIVATE, 1.25f, .6f);
            case "hum" -> sound(null, SoundEvents.BEACON_AMBIENT, 1, .09f);
            case "siren" -> {
                sound(position, SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(1).value(), 1.55f, .45f);
                sound(null, SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(1).value(), 1.3f, .15f);
            }
            case "tracer" -> sound(position, SoundEvents.CROSSBOW_SHOOT, .8f, .7f);
            case "pierce" -> {
                sound(position, SoundEvents.SHIELD_BREAK, 1.2f, .65f);
                sound(position, SoundEvents.ANVIL_PLACE, .65f, .4f);
            }
            case "chain" -> {
                sound(position, SoundEvents.CHAIN_PLACE, .8f, .75f);
                sound(position, SoundEvents.LIGHTNING_BOLT_IMPACT, 1, .5f);
            }
            case "release" -> sound(position, SoundEvents.CHAIN_BREAK, 1.2f, .4f);
            case "tide" -> sound(null, SoundEvents.CONDUIT_AMBIENT, .55f, .6f);
            case "ember" -> sound(null, SoundEvents.FIRE_AMBIENT, 1.15f, .16f);
            case "trumpet1", "trumpet2", "trumpet3", "trumpet4" ->
                    sound(null, SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(key.charAt(7)-'1').value(), .88f, .65f);
        }
    }

    private static void sound(Vec3 pos, SoundEvent event, float pitch, float volume) {
        var mc = Minecraft.getInstance();
        if (pos == null) mc.getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
        else if (mc.level != null) mc.level.playLocalSound(pos.x, pos.y, pos.z, event, SoundSource.MASTER, volume, pitch, false);
    }
}
