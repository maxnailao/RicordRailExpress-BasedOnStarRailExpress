package org.agmas.noellesroles.game.apocalypse.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

final class ApocalypseSounds {
    private record Echo(long at, Vec3 pos, SoundEvent sound, float pitch, float volume, boolean preview) {}
    private static final java.util.List<Echo> echoes = new java.util.ArrayList<>();

    private static final java.util.List<SimpleSoundInstance> previews = new java.util.ArrayList<>();

    static void clearPreview() {
        var manager = Minecraft.getInstance().getSoundManager();
        previews.forEach(manager::stop);
        previews.clear();
        echoes.removeIf(Echo::preview);
    }

    static void clear() {
        clearPreview();
        echoes.clear();
    }

    static void ui(SoundEvent event, float pitch, float volume) {
        var instance = SimpleSoundInstance.forUI(event, pitch, volume);
        if (DualityHud.previewing()) previews.add(instance);
        Minecraft.getInstance().getSoundManager().play(instance);
    }

    static void tick(long now) {
        echoes.removeIf(e -> {
            if (now < e.at) return false;
            sound(e.pos,e.sound,e.pitch,e.volume);
            return true;
        });
    }

    static void after(int ms, Vec3 pos, SoundEvent sound, float pitch, float volume) {
        echoes.add(new Echo(net.minecraft.Util.getMillis()+ms,pos,sound,pitch,volume,DualityHud.previewing()));
    }

    static void play(String key, Vec3 position) {
        switch (key) {
            case "soul_awaken" -> {
                sound(null, SoundEvents.BELL_RESONATE, .7f, .65f);
                sound(null, SoundEvents.TOTEM_USE, .8f, .55f);
                after(140,null,SoundEvents.BEACON_ACTIVATE,1.25f,.4f);
                after(330,null,SoundEvents.AMETHYST_BLOCK_CHIME,1.64f,.53f);
                after(670,null,SoundEvents.BELL_RESONATE,1.35f,.28f);
            }
            case "judge_awaken" -> {
                sound(null, SoundEvents.ANVIL_LAND, .6f, .65f);
                sound(null, SoundEvents.LIGHTNING_BOLT_THUNDER, .9f, .5f);
                play("siren", null);
                after(140,null,SoundEvents.CHAIN_PLACE,.66f,.6f);
                after(360,null,SoundEvents.WITHER_AMBIENT,.57f,.37f);
            }
            case "chime" -> sound(null, SoundEvents.AMETHYST_BLOCK_CHIME, 1.5f, .6f);
            case "stamp" -> {
                sound(null,SoundEvents.ANVIL_PLACE,.5f,.6f);
                after(80,null,SoundEvents.CHAIN_PLACE,.65f,.46f);
            }
            case "gavel" -> {
                sound(position,SoundEvents.ANVIL_LAND,.56f,.75f);
                after(210,position,SoundEvents.LIGHTNING_BOLT_THUNDER,.66f,.43f);
            }
            case "wave" -> {
                after(135,position,SoundEvents.BELL_RESONATE,1.7f,.32f);
                sound(position, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.4f, .65f);
                sound(position, SoundEvents.PLAYER_ATTACK_SWEEP, .7f, .45f);
            }
            case "bell" -> {
                after(95,position,SoundEvents.AMETHYST_BLOCK_CHIME,1.25f,.34f);
                if (position != null && Minecraft.getInstance().player != null) {
                    var ear = Minecraft.getInstance().player.getEyePosition();
                    if (ear.distanceToSqr(position) < 48 * 48)
                        sound(ear.lerp(position, 1.0 / 3), SoundEvents.BELL_BLOCK, .7f, .7f);
                }
            }
            case "risen" -> {
                sound(position,SoundEvents.BELL_RESONATE,1.3f,.67f);
                after(270,position,SoundEvents.BEACON_ACTIVATE,1.6f,.42f);
                sound(position, SoundEvents.TOTEM_USE, 1, .65f);
            }
            case "broken" -> {
                sound(position,SoundEvents.GLASS_BREAK,.88f,.6f);
                after(110,position,SoundEvents.BEACON_DEACTIVATE,.62f,.57f);
            }
            case "sanctuary" -> {
                sound(position,SoundEvents.BEACON_ACTIVATE,1.25f,.6f);
                after(160,position,SoundEvents.BELL_RESONATE,.92f,.48f);
                after(420,position,SoundEvents.AMETHYST_BLOCK_RESONATE,1.52f,.36f);
            }
            case "hum" -> sound(null, SoundEvents.BEACON_AMBIENT, 1, .09f);
            case "siren" -> {
                sound(position, SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(1).value(), 1.55f, .45f);
                after(135,position,SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(1).value(),1.18f,.34f);
                after(285,position,SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(1).value(),1.62f,.21f);
            }
            case "tracer" -> {
                sound(position,io.wifi.starrailexpress.index.TMMSounds.ITEM_REVOLVER_XUEYU_SHOOT,.86f,.95f);
                sound(position,org.agmas.noellesroles.init.NRSounds.DESERT_EAGLE_SHOOT,.78f,.55f);
                after(45,position,SoundEvents.LIGHTNING_BOLT_IMPACT,1.65f,.32f);
            }
            case "judge_execute" -> {
                sound(position,io.wifi.starrailexpress.index.TMMSounds.ITEM_REVOLVER_XUEYU_KILL,.92f,.85f);
                sound(position,SoundEvents.ANVIL_LAND,.58f,.45f);
                sound(position,SoundEvents.LIGHTNING_BOLT_THUNDER,1.15f,.45f);
            }
            case "pierce" -> {
                after(120,position,SoundEvents.GLASS_BREAK,1.46f,.5f);
                sound(position, SoundEvents.SHIELD_BREAK, 1.2f, .65f);
                sound(position, SoundEvents.ANVIL_PLACE, .65f, .4f);
            }
            case "chain" -> {
                after(165,position,SoundEvents.CHAIN_BREAK,.62f,.59f);
                sound(position, SoundEvents.CHAIN_PLACE, .8f, .75f);
                sound(position, SoundEvents.LIGHTNING_BOLT_IMPACT, 1, .5f);
            }
            case "release" -> sound(position, SoundEvents.CHAIN_BREAK, 1.2f, .4f);
            case "tide" -> sound(null, SoundEvents.CONDUIT_AMBIENT, .55f, .6f);
            case "ember" -> sound(null, SoundEvents.FIRE_AMBIENT, 1.15f, .16f);
            case "trumpet1", "trumpet2", "trumpet3", "trumpet4" -> {
                int i = key.charAt(7)-'1';
                sound(null,SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(i).value(),.88f,.65f);
                SoundEvent voice = switch (i) {
                    case 0 -> SoundEvents.FIRECHARGE_USE;
                    case 1 -> SoundEvents.CONDUIT_AMBIENT;
                    case 2 -> SoundEvents.AMETHYST_BLOCK_RESONATE;
                    default -> SoundEvents.WITHER_AMBIENT;
                };
                after(125,null,voice,i==2 ? 1.63f : .6f,.54f);
                after(460,null,voice,i==2 ? .87f : .82f,.26f);
            }
        }
    }

    private static void sound(Vec3 pos, SoundEvent event, float pitch, float volume) {
        var mc = Minecraft.getInstance();
        if (pos == null || DualityHud.previewing()) ui(event, pitch, Math.min(.8f,volume));
        else if (mc.level != null) mc.level.playLocalSound(pos.x, pos.y, pos.z, event, SoundSource.MASTER, volume, pitch, false);
    }
}
