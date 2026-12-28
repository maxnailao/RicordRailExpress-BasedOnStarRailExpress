package org.agmas.noellesroles.game.roles.neutral.chara;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import org.agmas.noellesroles.Noellesroles;

public final class CharaSounds {
    private CharaSounds() {}

    public static final SoundEvent REVIVE_CHARGE = register("chara.revive_charge");
    public static final SoundEvent REVIVE_BURST = register("chara.revive_burst");
    public static final SoundEvent BLOCK = register("chara.block");
    public static final SoundEvent SLASH_WARN = register("chara.slash_warn");
    public static final SoundEvent SLASH = register("chara.slash");
    public static final SoundEvent DAMAGE = register("chara.damage");
    public static final SoundEvent HEAVY_DAMAGE = register("chara.heavy_damage");
    public static final SoundEvent SAVE = register("chara.save");
    public static final SoundEvent LOAD = register("chara.load");
    public static final SoundEvent SAVE_CORRUPTED = register("chara.save_corrupted");
    public static final SoundEvent LEVEL_UP = register("chara.level_up");
    public static final SoundEvent HEART_CRACK = register("chara.heart_crack");
    public static final SoundEvent HEART_SHATTER = register("chara.heart_shatter");
    public static final SoundEvent ACT_SPARE = register("chara.act_spare");
    public static final SoundEvent SOUL_ABSORB = register("chara.soul_absorb");
    public static final SoundEvent CUT_BUTTON = register("chara.cut_button");
    public static final SoundEvent JUDGE_EYEFLASH = register("chara.judge_eyeflash");
    public static final SoundEvent TIME_TEAR = register("chara.time_tear");
    public static final SoundEvent ENCOUNTER = register("chara.encounter");
    public static final SoundEvent GLITCH_NOISE = register("chara.glitch_noise");
    public static final SoundEvent JUDGE_ALARM = register("chara.judge_alarm");
    public static final SoundEvent TXT_NARRATOR = register("chara.txt_narrator");
    public static final SoundEvent TXT_CHARA = register("chara.txt_chara");
    public static final SoundEvent TXT_JUDGE = register("chara.txt_judge");
    public static final SoundEvent UI_HOVER = register("chara.ui_hover");
    public static final SoundEvent UI_SELECT = register("chara.ui_select");
    public static final SoundEvent ERASE_SLASH = register("chara.erase_slash");
    public static final SoundEvent ERASE_BURST = register("chara.erase_burst");
    public static final SoundEvent FEAR_STING = register("chara.fear_sting");
    public static final SoundEvent CHARA_JUDGEMENT = register("music.chara_judgement");
    public static final SoundEvent CHARA_VOID_DIALOGUE = register("music.chara_void_dialogue");
    public static final SoundEvent CHARA_NOBODY_CAME = register("music.chara_nobody_came");
    public static final SoundEvent CHARA_PACIFIST_WIN = register("music.chara_pacifist_win");

    private static SoundEvent register(String path) {
        var id = Noellesroles.id(path);
        return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
    }

    /** 由类初始化保证只注册一次。 */
    public static void init() {}
}
