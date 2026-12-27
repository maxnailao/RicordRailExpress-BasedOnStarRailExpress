package io.wifi.starrailexpress.index;

import dev.doctor4t.ratatouille.util.registrar.SoundEventRegistrar;
import io.wifi.starrailexpress.SRE;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.block.SoundType;

public interface TMMSounds {
    SoundEventRegistrar registrar = new SoundEventRegistrar(SRE.MOD_ID);

    SoundType VENT_SHAFT = registrar.createBlockSoundGroup("block.vent_shaft", 1f, 1f);

    // Block special sounds
    SoundEvent BLOCK_CARGO_BOX_OPEN = registrar.create("block.cargo_box.open");
    SoundEvent BLOCK_CARGO_BOX_CLOSE = registrar.create("block.cargo_box.close");
    SoundEvent BLOCK_LIGHT_TOGGLE = registrar.create("block.light.toggle");
    SoundEvent BLOCK_PRIVACY_PANEL_TOGGLE = registrar.create("block.privacy_panel.toggle");
    SoundEvent BLOCK_SPACE_BUTTON_TOGGLE = registrar.create("block.space_button.toggle");
    SoundEvent BLOCK_BUTTON_TOGGLE_NO_POWER = registrar.create("block.button.toggle_no_power");
    SoundEvent BLOCK_DOOR_TOGGLE = registrar.create("block.door.toggle");
    SoundEvent BLOCK_SPRINKLER_RUN = registrar.create("block.sprinkler.run");
    SoundEvent BLOCK_DOOR_LOCKED = registrar.create("block.door.locked");

    // 摸头爱好者：PatPat 风格摸头音效
    SoundEvent PAT = registrar.create("pat");

    // Items
    SoundEvent ITEM_KEY_DOOR = registrar.create("item.key.door");
    SoundEvent ITEM_LOCKPICK_DOOR = registrar.create("item.lockpick.door");
    SoundEvent ITEM_KNIFE_PREPARE = registrar.create("item.knife.prepare");
    SoundEvent ITEM_KNIFE_STAB = registrar.create("item.knife.stab");
    SoundEvent ITEM_KNIFE_SUSHUIKUNAI_SWITCH = registrar.create("item.knife.sushuikunai.switch");
    SoundEvent ITEM_KNIFE_SUSHUIKUNAI_KILL = registrar.create("item.knife.sushuikunai.kill");
    SoundEvent ITEM_KNIFE_ANXING_SWITCH = registrar.create("item.knife.anxing.switch");
    SoundEvent ITEM_KNIFE_EMOZHIDAO_DRAW = registrar.create("item.knife.emozhidao.draw"); // 恶魔之刃·举刀
    SoundEvent ITEM_KNIFE_EMOZHIDAO_KILL = registrar.create("item.knife.emozhidao.kill"); // 恶魔之刃·击杀
    SoundEvent ITEM_KNIFE_XINGGUANG_DRAW = registrar.create("item.knife.xingguang.draw"); // 星光·切刀
    SoundEvent ITEM_KNIFE_XINGGUANG_RAISE = registrar.create("item.knife.xingguang.raise"); // 星光·举刀
    SoundEvent ITEM_KNIFE_XINGGUANG_KILL = registrar.create("item.knife.xingguang.kill"); // 星光·命中(刀人后)
    SoundEvent ITEM_REVOLVER_CLICK = registrar.create("item.revolver.click");
    SoundEvent ITEM_REVOLVER_SHOOT = registrar.create("item.revolver.shoot");
    SoundEvent ITEM_REVOLVER_SHENGXUAN = registrar.create("item.revolver.shengxuan");
    SoundEvent ITEM_REVOLVER_XUEYU_SHOOT = registrar.create("item.revolver.xueyu_shoot"); // 血狱棘骸·枪声
    SoundEvent ITEM_REVOLVER_XUEYU_KILL = registrar.create("item.revolver.xueyu_kill"); // 血狱棘骸·三荆棘刺入
    SoundEvent ITEM_DERRINGER_RELOAD = registrar.create("item.derringer.reload");
    SoundEvent ITEM_SNIPER_RIFLE_SHOOT = registrar.create("item.sniper_rifle.shoot");
    SoundEvent ITEM_SNIPER_RIFLE_RELOAD = registrar.create("item.sniper_rifle.reload");
    SoundEvent ITEM_SCOPE_ATTACH = registrar.create("item.scope.attach");
    SoundEvent ITEM_SCOPE_DETACH = registrar.create("item.scope.detach");
    SoundEvent ITEM_BAT_HIT = registrar.create("item.bat.hit");
    SoundEvent ITEM_BAT_SUSHUIREN = registrar.create("item.bat.sushuiren");
    SoundEvent ITEM_CROWBAR_PRY = registrar.create("item.crowbar.pry");
    SoundEvent ITEM_GRENADE_THROW = registrar.create("item.grenade.throw");
    SoundEvent ITEM_GRENADE_EXPLODE = registrar.create("item.grenade.explode");
    SoundEvent ITEM_PSYCHO_ARMOUR = registrar.create("item.psycho.armour");

    // Ambience
    SoundEvent AMBIENT_TRAIN_INSIDE = registrar.create("ambient.train.inside");
    SoundEvent AMBIENT_TRAIN_OUTSIDE = registrar.create("ambient.train.outside");
    SoundEvent AMBIENT_PSYCHO_DRONE = registrar.create("ambient.psycho_drone");
    SoundEvent AMBIENT_BLACKOUT = registrar.create("ambient.blackout");
    SoundEvent AMBIENT_TRAIN_HORN = registrar.create("ambient.train.horn");

    // UI
    SoundEvent UI_SHOP_BUY = registrar.create("ui.shop.buy");
    SoundEvent UI_SHOP_BUY_FAIL = registrar.create("ui.shop.buy_fail");
    SoundEvent UI_PIANO = registrar.create("ui.piano");
    SoundEvent UI_PIANO_WIN = registrar.create("ui.piano_win");
    SoundEvent UI_PIANO_LOSE = registrar.create("ui.piano_lose");
    SoundEvent UI_PIANO_STINGER = registrar.create("ui.piano_stinger");
    SoundEvent UI_RISER = registrar.create("ui.riser");

    // 飞机坠落事件音效
    SoundEvent EVENT_PLANE_CRASH_ENGINE = registrar.create("event.plane_crash.engine");
    SoundEvent EVENT_PLANE_CRASH_CRASH = registrar.create("event.plane_crash.crash");
    SoundEvent EVENT_PLANE_CRASH_GLASS = registrar.create("event.plane_crash.glass");
    SoundEvent EVENT_PLANE_CRASH_COLLAPSE = registrar.create("event.plane_crash.collapse");

    // 老吴
    SoundEvent LAOWU1 = registrar.create("cat.laowu1");
    SoundEvent LAOWU2 = registrar.create("cat.laowu2");
    SoundEvent LAOWU3 = registrar.create("cat.laowu3");
    SoundEvent LAOWU4 = registrar.create("cat.laowu4");
    SoundEvent LAOWU5 = registrar.create("cat.laowu5");
    SoundEvent LAOWU6 = registrar.create("cat.laowu6");

    // 老吴围巾专属音效（受击随机哈气 + 死亡/击杀私播老吴）
    SoundEvent HAT_LAOWU_SCARF_HISS1 = registrar.create("hat.laowu_scarf.hiss1");
    SoundEvent HAT_LAOWU_SCARF_HISS2 = registrar.create("hat.laowu_scarf.hiss2");
    SoundEvent HAT_LAOWU_SCARF_HURT = registrar.create("hat.laowu_scarf.hurt");

    // 职业专属音效
    /** Dream 开启疯狂模式（巨幕面具狂暴）的专属音效，音源 {@code sounds/role/dream.ogg}。 */
    SoundEvent ROLE_DREAM_PSYCHO = registrar.create("role.dream.psycho");
    /** 神父咏诵成功、进入「天堂制造」时间加速阶段的音效，音源 {@code sounds/role/shenfu.ogg}。 */
    SoundEvent ROLE_PRIEST_SHENFU = registrar.create("role.priest.shenfu");
    /** 阿蒙时刻（终幕）期间的音效，音源 {@code sounds/role/a_meng.ogg}。 */
    SoundEvent ROLE_AMON_FINALE = registrar.create("role.amon.finale");

    static void initialize() {
        registrar.registerEntries();
    }
}
