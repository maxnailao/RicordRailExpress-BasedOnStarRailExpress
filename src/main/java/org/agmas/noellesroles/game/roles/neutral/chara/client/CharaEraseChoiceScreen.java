package org.agmas.noellesroles.game.roles.neutral.chara.client;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.sounds.SoundManager;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets;
import org.lwjgl.glfw.GLFW;
import static org.agmas.noellesroles.game.roles.neutral.chara.client.CharaEndingInk.*;
import static org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds.*;
import static org.agmas.noellesroles.game.roles.neutral.chara.client.CharaClientArchive.*;

public final class CharaEraseChoiceScreen extends Screen {
    private static final int CUT_DURATION = 880;
    private static final int ACCEPT_DURATION = 1650;
    private static final int REFUSE_DURATION = 2900;

    private final boolean preview, deciding;
    private long opened, chosen, revealed;
    private boolean upgraded, handingOff;
    void handoff() { handingOff = true; }
    boolean handingOff() { return handingOff; }
    private final boolean victim = CharaAfterlife.won();

    private record History(boolean hijack, String firstSavedName, int loads) {
        String line() {
            if (hijack) return "hijack";
            if (!firstSavedName.isEmpty()) return "saved";
            return loads >= 2 ? "loads" : loads == 0 ? "never" : "";
        }
    }

    private static History pendingHistory;
    private final History history;

    static void remember(net.minecraft.nbt.CompoundTag data) {
        pendingHistory = new History(data.getBoolean("hijack"), data.getString("firstSavedName"),
                data.getInt("finaleLoads"));
    }

    boolean hijacked() { return history != null && history.hijack(); }

    public boolean preview() { return preview; }
    public boolean victim() { return victim; }
    public boolean refused() { return refused; }
    public boolean deciding() { return deciding; }
    private boolean refused, sent, stingPlayed, cutPlayed;

    static float cutPhase() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.screen instanceof CharaEraseChoiceScreen screen && screen.cinematic() && screen.opened > 0) {
            float t = (Util.getMillis() - screen.opened) / (float) CUT_DURATION;
            if (t > 0 && t < 1) return t;
        }
        return 0;
    }

    private boolean cinematic() {
        return deciding && !preview && revealed == 0 && chosen == 0 && CharaEraseTheater.full();
    }

    private void lastCut(GuiGraphics g, float t) {
        int x = width / 2, y = height / 2;
        int shade = Math.round(148 * Math.min(1F, t * 4));
        g.fill(0, 0, width, height, shade << 24);
        if (t >= .42F && !cutPlayed) {
            sound(CUT_BUTTON);
            cutPlayed = true;
        }
        if (t > .11F && t < .6F)
            (t < .43F ? CharaSprite.HEART : CharaSprite.HEART_BREAK).draw(g, 0, x, y, 1.35F);
        float extend = Math.clamp((t - .19F) * 4.9F, 0F, 1F);
        float flash = Math.clamp(1 - (t - .42F) * 4.6F, 0F, 1F);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(-23));
        int end = Math.round((extend * 2 - 1) * width);
        if (t >= .19F) g.fill(-width, -1, end, 1, 0xFFFF1138);
        if (t >= .42F) {
            float sweep = Math.clamp((t - .42F) / .52F, 0F, 1F);
            int gap = 1 + Math.round(sweep * sweep * (width + height) * .57F);
            g.fill(-width, -gap, width, gap, 0xFF000000);
            int core = Math.round(flash * height * .036F);
            if (core > 0) g.fill(-width, -core, width, core, -1);
            for (int side = -1; side <= 1; side += 2)
                g.fill(-width, side * gap, width, side * gap + 1, 0xFFEA0828);
        }
        g.pose().popPose();
        if (t >= .49F && t < .935F) {
            float u = (t - .49F) / .445F;
            for (int i = -8; i <= 8; i++) {
                int dir = i % 2 == 0 ? 1 : -1;
                float px = x + i * width * (.014F + .056F * u);
                float py = y - (px - x) * .425F + dir * (8 + u * u * (height * .43F + 13 * (i & 3)));
                g.setColor(1, .045F, .13F, Math.min(1, 3 * (1 - u)));
                CharaSprite.DMG_NUM.draw(g, 9, px, py, .32F + (i & 3) * .07F);
            }
            g.setColor(1, 1, 1, 1);
        }
        if (t > .84F) g.fill(0, 0, width, height, Math.clamp((int) ((t - .84F) * 1700), 0, 255) << 24);
    }

    private String line;
    private int selectedIndex;

    CharaEraseChoiceScreen(boolean preview, boolean deciding) {
        super(text("contract"));
        this.preview = preview;
        this.deciding = deciding;
        history = deciding && !preview ? pendingHistory : null;
        pendingHistory = null;
    }

    @Override protected void init() {
        ink.clear();
        if (opened == 0) {
            opened = Util.getMillis();
            String memory = history == null ? "" : history.line();
            line = msg("greet") + (!memory.isEmpty() ? "\n" + msg(memory) : "")
                    + "\n" + msg("end");
            if (!deciding) silence();
        }
        if (!deciding || chosen != 0) return;
        addRenderableWidget(new Choice(0, "erase_button", button -> choose(false)));
        addRenderableWidget(new Choice(1, "do_not", button -> choose(true)));
    }

    private boolean skip() {
        if (!deciding || chosen != 0 || revealed != 0) return false;
        if (Util.getMillis() - opened < intro()) return true;
        revealed = Util.getMillis();
        return true;
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        return chosen != 0 || skip() || super.mouseClicked(x, y, button);
    }

    private void choose(boolean refuse) {
        if (chosen != 0 || skip()) return;
        chosen = Util.getMillis();
        refused = refuse;
        stingPlayed = false;
        if (!preview) send(refuse ? CharaPackets.SoulAction.REFUSE_ERASE : CharaPackets.SoulAction.ACCEPT_ERASE);
        clearWidgets();
    }

    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (chosen != 0) return true;
        if (deciding && chosen == 0) {
            if (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_A
                    || keyCode == GLFW.GLFW_KEY_RIGHT || keyCode == GLFW.GLFW_KEY_D) {
                int next = (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_A) ? 0 : 1;
                if (next != selectedIndex) {
                    selectedIndex = next;
                    sound(UI_HOVER);
                }
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER
                    || keyCode == GLFW.GLFW_KEY_SPACE || keyCode == GLFW.GLFW_KEY_Z) {
                if (skip()) return true;
                if (selectedIndex == 0) sound(UI_SELECT);
                choose(selectedIndex == 1);
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private int intro() { return (preview || !CharaEraseTheater.full() ? 0 : CUT_DURATION) + 1000; }

    private String msg(String key) { return text("finale." + key).getString(); }

    private void silence() {
        var sounds = minecraft.getSoundManager();
        for (var source : net.minecraft.sounds.SoundSource.values())
            if (source != net.minecraft.sounds.SoundSource.MASTER && source != net.minecraft.sounds.SoundSource.VOICE)
                sounds.stop(null, source);
    }

    @Override public void tick() {
        long now = Util.getMillis();
        if (chosen != 0 && refused && !stingPlayed && now - chosen >= 2780) {
            stingPlayed = true;
            if (CharaClientConfig.enabled()) sound(FEAR_STING);
        }
        if (sent || !(chosen != 0 && now - chosen >= (refused ? REFUSE_DURATION : ACCEPT_DURATION)
                || preview && chosen == 0 && now - opened >= 14000)) return;
        sent = true;
        if (preview) {
            minecraft.setScreen(null);
            CharaCombatOverlay.previewErase();
        } else send(CharaPackets.SoulAction.ADVANCE);
    }

    private final class Choice extends Button {
        private final int index;
        private boolean over;

        Choice(int index, String key, OnPress action) {
            super(CharaEraseChoiceScreen.this.width / 2 + (index == 0 ? -146 : 6),
                    CharaEraseChoiceScreen.this.height - 40, 140, 28, text(key), action, DEFAULT_NARRATION);
            this.index = index;
        }

        @Override public void playDownSound(SoundManager manager) { if (index == 0) sound(UI_SELECT); }

        @Override protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            boolean hovered = isHovered();
            if (hovered && !over) {
                selectedIndex = index;
                sound(UI_HOVER);
            }
            over = hovered;
            boolean active = selectedIndex == index;
            float a = ease((Util.getMillis() - revealed) / 260F);
            if (a < .03F) return;
            int left = optionLeft(index);
            int y = getY() + 10 + Math.round((1 - a) * 6);
            if (active) {
                CharaSprite.HEART.draw(graphics, 0, left - 14, y + 4, .75F * a);
            }
            graphics.drawString(font, getMessage(), left, y, tint(active ? YELLOW : WHITE, a), false);
        }
    }

    @Override public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {}
    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean shouldCloseOnEsc() { return preview; }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        long now = Util.getMillis();
        long age = now - opened;
        if (!deciding) {
            waiting(graphics, age);
            return;
        }
        boolean cut = cinematic();
        if (cut && age < CUT_DURATION) {
            lastCut(graphics, age / (float) CUT_DURATION);
            return;
        }
        if (!upgraded) {
            upgraded = true;
            silence();
            if (CharaClientConfig.enabled()) sound(LEVEL_UP);
        }
        graphics.fill(0, 0, width, height, BLACK);
        int x = width / 2, y = height / 2;
        float elapsed = age - intro();
        float ms = chosen == 0 ? 0 : now - chosen;

        // 拒绝终段：2780ms 起直接进入纯红/纯黑硬闪并拉直中线衔接结算第 0 帧，不回跳旧画面。
        if (chosen != 0 && refused && ms >= 2780) {
            if (ms < 2835 && CharaEraseTheater.full()) {
                graphics.fill(0, 0, width, height, PURE_RED);
                graphics.fill(x - 1, 0, x + 1, height, BLACK);
            } else {
                cutLine(graphics, Math.max(48, height / 2), true);
            }
            return;
        }

        float fade = chosen == 0 ? 1F : refused
                ? 1F - ease((ms - 2660) / 120F)
                : 1F - ease((ms - 1300) / 260F);
        float introAlpha = 1 - ease((elapsed + 180) / 180);
        if (introAlpha > .025F) {
            graphics.drawCenteredString(font, CharaFont.text("LV 19  →  LV 20"), x, y + 25, tint(PURE_RED, introAlpha));
            ink.type(graphics, msg("quiet"), elapsed + 900, 395, introAlpha, x, y + 42, 0, true);
        }

        float open = ease((elapsed + 60) / 210);
        int w = Math.min(410, width - 24);
        int wrap = Math.max(80, w - 26);
        int promptH = ink.blockHeight(line, wrap);
        int refuseH = ink.blockHeight(msg("pause"), wrap) + ink.blockHeight(msg("strange"), wrap)
                + ink.blockHeight(msg("control"), wrap) + 6;
        int boxH = Math.clamp(Math.max(promptH, refuseH) + 22, 68, Math.max(68, height - 120));
        int top = height - 46 - boxH;

        // 接受路线：对话与 150ms 静默结束后，红心垂直拉成白芯红边竖切线无缝接入 Act 4。
        float pull = chosen == 0 ? 0F : refused
                ? ease((ms - 350) / 175F)
                : ease((ms - 1300) / 250F);
        int restHeartY = Math.min(y - 24, top - 28);
        int heartY = Math.round(y + (restHeartY - y) * open * (1 - pull));
        if (pull < 1F) CharaSprite.HEART.draw(graphics, 0, x, heartY, 2F * (1 - pull));
        if (chosen != 0 && !refused && pull > 0F) {
            cutLine(graphics, Math.round(Math.max(68, height * 0.36F) * pull), true);
        }

        int boxY = top + Math.round(12 * (1 - fade));
        if (open * fade > .02F) {
            int span = Math.max(3, (int) (w * .5F * open * fade));
            CharaSprite.box(graphics, x - span, boxY, 2 * span, boxH);
            if (fade < 1F) {
                if (revealed != 0) answer(graphics, ms, fade);
                return;
            }
            int left = x - w / 2 + 13;
            int ty = boxY + 11;
            float start = ease((open - .86F) / .14F);
            int duration = CharaFont.plain(line).length() * 32;
            if (elapsed >= duration + 250 && revealed == 0) revealed = now;
            ink.type(graphics, line, revealed == 0 ? elapsed - 250 : duration, duration,
                    start * (1 - ease((ms - (refused ? 350 : 0)) / 130)), left, ty, wrap, false);
            if (chosen != 0) {
                if (refused) {
                    int y2 = ty + ink.blockHeight(msg("pause"), wrap) + 3;
                    int y3 = y2 + ink.blockHeight(msg("strange"), wrap) + 3;
                    ink.type(graphics, msg("pause"), ms - 455, 160, fade, left, ty, wrap, false);
                    ink.type(graphics, msg("strange"), ms - 785, 520, fade, left, y2, wrap, false);
                    int shake = CharaEraseTheater.full() && ms > 1580 && ms < 2370
                            ? Math.round((float) Math.sin(ms * .072)) : 0;
                    ink.type(graphics, msg("control"), ms - 1530, 780, fade, left + shake, y3, wrap, false);
                } else {
                    int y2 = ty + ink.blockHeight(msg("knew"), wrap) + 4;
                    ink.type(graphics, msg("knew"), ms - 110, 550, fade, left, ty, wrap, false);
                    ink.type(graphics, msg("thanks"), ms - 860, 270, fade, left, y2, wrap, false);
                }
            }
        }
        if (revealed == 0) return;
        if (chosen == 0) super.render(graphics, mouseX, mouseY, delta);
        else answer(graphics, ms, fade);
    }

    private final CharaEndingInk ink = new CharaEndingInk();
    private boolean landed, pressed, warned, split;

    private void waiting(GuiGraphics g, long age) {
        int x = width / 2, y = height / 2;
        g.fill(0, 0, width, height, tint(0, ease(age / 470F)));
        if (!victim) {
            ink.type(g, msg("carriage"), age - 425, 510, 1, x, y, 0, true);
            return;
        }
        float a = 1 - ease((age - 1120) / 550F);
        if (a > .025F) {
            g.drawCenteredString(font, CharaFont.text(msg("zero")), x, 16, tint(WHITE, a));
            CharaAfterlife.whiteHeart(g, x, y, a);
            fragments(g, x, y, 1 - a, WHITE);
            ink.type(g, msg("stopped"), age - 270, 430, a, x, y + 22, 0, true);
        }
        float show = ease((age - 1490) / 510F);
        if (show < .025F) return;
        var name = CharaFont.text(minecraft.player.getScoreboardName());
        g.drawCenteredString(font, name, x, y - 4, tint(WHITE, show));
        float blink = .54F + .44F * (float) Math.sin(age * .005);
        g.drawString(font, CharaFont.text("_"), x + font.width(name) / 2 + 1, y - 4, tint(WHITE, show * blink), false);
        ink.type(g, msg("name"), age - 1780, 590, show * (1 - ease((age - 7080) / 490F)), x, y + 20, 0, true);
        ink.type(g, msg("still"), age - 7550, 520, 1, x, y + 20, 0, true);
    }

    private int optionLeft(int index) {
        return width / 2 + (index == 0 ? -76 : 76) - font.width(text(index == 0 ? "erase_button" : "do_not")) / 2;
    }

    private void answer(GuiGraphics g, float ms, float fade) {
        int y = height - 30, left = optionLeft(0), right = optionLeft(1);
        var no = text("do_not");
        if (!refused) {
            float a = 1 - ease(ms / 220F);
            if (a > .025F) {
                g.drawString(font, no, right, y, tint(WHITE, a), false);
                g.drawString(font, text("erase_button"), left, y, tint(YELLOW, a), false);
                CharaSprite.HEART.draw(g, 0, left - 14, y + 4, .75F * a);
            }
            return;
        }
        int w = font.width(no);
        if (ms < 900) {
            g.drawString(font, no, right, y, YELLOW, false);
            if (ms >= 620) {
                if (!warned) {
                    warned = true;
                    sound(SLASH_WARN);
                }
                g.fill(right - 9, y + 4, right + w + 9, y + 5, PURE_RED);
            }
        } else if (ms < 1850) {
            if (!split) {
                split = true;
                CharaGenocideHud.sound(CUT_BUTTON, .55F, 1.05F);
            }
            float t = (ms - 900) / 950F;
            float pieceAlpha = 1F - ease((t - .62F) / .38F);
            if (pieceAlpha > .025F) {
                for (int side = -1; side <= 1; side += 2) {
                    int dx = side * Math.round(t * 20);
                    int dy = Math.round(18 * t * t + side * 5 * t);
                    int cut = y + 5 + dy;
                    g.enableScissor(right + dx - 4, side < 0 ? cut - 14 : cut, right + dx + w + 4, side < 0 ? cut : cut + 14);
                    g.drawString(font, no, right + dx, y + dy, tint(WHITE, pieceAlpha), false);
                    g.disableScissor();
                }
                if (ms < 1120) {
                    g.fill(right - 14, y + 5, right + w + 14, y + 6, tint(PURE_RED, 1F - (ms - 900) / 220F));
                }
            }
            if (ms < 945) {
                g.fill(right - 22, y + 4, right + w + 22, y + 6, WHITE);
            }
        }
        float move = ease((ms - 570) / 385F);
        if (ms >= 955 && !landed) {
            landed = true;
            sound(UI_HOVER);
        }
        if (ms >= 2630 && !pressed) {
            pressed = true;
            sound(UI_SELECT);
        }
        if (fade > .025F) {
            g.drawString(font, text("erase_button"), left, y, tint(landed ? CRIMSON : WHITE, fade), false);
            CharaSprite.HEART.draw(g, 0, right - 14 + move * (left - right), y + 4, pressed ? .55F : .75F);
        }
    }
}
