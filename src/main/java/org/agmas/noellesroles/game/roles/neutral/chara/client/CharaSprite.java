package org.agmas.noellesroles.game.roles.neutral.chara.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

public enum CharaSprite {
    BLOCK("block", 132, 36, 1),
    BTN_ACT("btn_act", 110, 42, 2),
    BTN_FIGHT("btn_fight", 110, 42, 2),
    BTN_ITEM("btn_item", 110, 42, 2),
    BTN_MERCY("btn_mercy", 110, 42, 2),
    BTN_MERCY_BROKEN("btn_mercy_broken", 110, 42, 1),
    BTN_MERCY_SHATTER("btn_mercy_shatter", 110, 42, 11),
    CHARA_HEAD("chara_head", 19, 14, 1),
    CHARA_IDLE("chara_idle", 19, 29, 1),
    CHARA_LAUGH("chara_laugh", 19, 34, 3),
    CHARA_WEIRD("chara_weird", 19, 29, 1),
    DMG_MISS("dmg_miss", 124, 38, 1),
    REALITY_TEARS("reality_tears", 256, 128, 1),
    MERCY_ETCH("mercy_etch", 110, 42, 1),
    DMG_NUM("dmg_num", 36, 38, 10),
    HEART("heart", 16, 16, 1),
    HEART_BLUE("heart_blue", 16, 16, 1),
    HEART_BREAK("heart_break", 20, 16, 1),
    HEART_SHARDS("heart_shards", 10, 10, 4),
    HP_NAME("hp_name", 32, 20, 1),
    SAVEPOINT("savepoint", 20, 20, 2),
    SLICE("slice", 26, 110, 6),
    TARGET_BAR("target_bar", 562, 128, 1),
    TARGET_CURSOR("target_cursor", 14, 128, 2);

    final ResourceLocation texture;
    final int width, height, frames;

    CharaSprite(String name, int width, int height, int frames) {
        texture = Noellesroles.id("textures/gui/chara/" + name + ".png");
        this.width = width;
        this.height = height;
        this.frames = frames;
    }

    public void draw(GuiGraphics graphics, int frame, float centerX, float centerY, float scale) {
        int wide = Math.max(1, Math.round(width * scale));
        int high = Math.max(1, Math.round(height * scale));
        graphics.blit(texture, Math.round(centerX - wide * .5F), Math.round(centerY - high * .5F), wide, high,
                Math.clamp(frame, 0, frames - 1) * width, 0, width, height, width * frames, height);
    }

    public static void box(GuiGraphics graphics, int left, int top, int width, int height) {
        graphics.fill(left, top, left + width, top + height, -1);
        graphics.fill(left + 2, top + 2, left + width - 2, top + height - 2, 0xFF000000);
    }
}
