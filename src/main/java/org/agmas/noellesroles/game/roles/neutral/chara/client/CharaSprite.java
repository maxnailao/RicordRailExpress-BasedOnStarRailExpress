package org.agmas.noellesroles.game.roles.neutral.chara.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.SimpleTexture;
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
    KNIFE_EDGE("knife_edge", 44, 128, 6),
    TARGET_BAR("target_bar", 562, 128, 1),
    TARGET_CURSOR("target_cursor", 14, 128, 2);

    final ResourceLocation texture;
    final int width, height, frames;
    private long retryAt;

    CharaSprite(String name, int width, int height, int frames) {
        texture = Noellesroles.id("textures/gui/chara/" + name + ".png");
        this.width = width;
        this.height = height;
        this.frames = frames;
    }

    static void preload() {
        if (!RenderSystem.isOnRenderThread()) {
            RenderSystem.recordRenderCall(CharaSprite::preload);
            return;
        }
        var client = Minecraft.getInstance();
        if (client == null || client.getTextureManager() == null || client.getResourceManager() == null) return;
        for (var sprite : values()) {
            sprite.retryAt = 0;
            if (client.getResourceManager().getResource(sprite.texture).isPresent())
                client.getTextureManager().register(sprite.texture, new SimpleTexture(sprite.texture));
        }
    }

    boolean ensureReady() {
        var client = Minecraft.getInstance();
        var textures = client.getTextureManager();
        // 单参数重载首次加载失败时仍返回临时对象，只有缓存能反映实际绑定的贴图。
        var missing = MissingTextureAtlasSprite.getTexture();
        if (textures.getTexture(texture, missing) != missing) return true;
        long now = Util.getMillis();
        if (now < retryAt) return false;
        retryAt = now + 2000L;
        if (client.getResourceManager().getResource(texture).isEmpty()) return false;
        textures.register(texture, new SimpleTexture(texture));
        return textures.getTexture(texture, missing) != missing;
    }

    public void draw(GuiGraphics graphics, int frame, float centerX, float centerY, float scale) {
        if (!ensureReady()) return;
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
