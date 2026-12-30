package org.agmas.noellesroles.game.roles.neutral.chara.client;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.content.item.KnifeItem;
import io.wifi.starrailexpress.game.GameUtils;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import net.minecraft.Util;
import org.agmas.noellesroles.game.apocalypse.client.ChronicleScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.NoteScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaItems;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;

/** 只读观察屏幕和持物，不注册输入处理或更改焦点。 */
public final class CharaScreenSensor {
    private static int quitVariantSeed;
    private static Screen currentScreen;
    private static EditBox chatInput;
    private static final Set<String> chatGroups = new HashSet<>();
    private static long nextChatAt, quitHoverAt;
    private static AbstractWidget quitHovered;
    private static boolean parasiteSpokenThisRound;
    private static int nonCharaActiveTicks;
    private static long chronicleOpenedAtMs;
    private static boolean chronicleCommented;
    private static final Set<String> noteMatchedGroups = new HashSet<>();

    static boolean matchNoteGroup(String group) {
        var screen = Minecraft.getInstance().screen;
        if (!(screen instanceof NoteScreen)) return false;
        if (currentScreen != screen) onScreenOpened(screen);
        return noteMatchedGroups.add(group);
    }

    private CharaScreenSensor() {}

    public static void resetRound() {
        parasiteSpokenThisRound = false;
        nonCharaActiveTicks = 0;
        quitHoverAt = 0;
        quitHovered = null;
    }

    public static void clear() {
        resetRound();
        chronicleOpenedAtMs = 0;
        chronicleCommented = false;
        noteMatchedGroups.clear();
        currentScreen = null;
        chatInput = null;
        chatGroups.clear();
        nextChatAt = 0;
    }

    public static void onScreenOpened(Screen screen) {
        if (currentScreen != screen) {
            chatGroups.clear();
            if (screen instanceof NoteScreen || currentScreen instanceof NoteScreen) noteMatchedGroups.clear();
            chronicleOpenedAtMs = screen instanceof ChronicleScreen ? Util.getMillis() : 0;
            chronicleCommented = false;
        }
        currentScreen = screen;
        chatInput = null;
        quitHoverAt = 0;
        quitHovered = null;
        if (screen instanceof ChatScreen) for (var child : screen.children()) {
            if (child instanceof EditBox input) { chatInput = input; break; }
        }
    }

    public static void onScreenClosed(Screen screen) {
        if (screen instanceof NoteScreen) noteMatchedGroups.clear();
        if (screen instanceof ChronicleScreen) { chronicleOpenedAtMs = 0; chronicleCommented = false; }
        if (currentScreen != screen) return;
        currentScreen = null;
        chatInput = null;
        chatGroups.clear();
        quitHoverAt = 0;
        quitHovered = null;
    }

    private static boolean metaActive() {
        return CharaClientConfig.full() && !CharaMetaMemory.inCalm();
    }

    private static boolean relevant() {
        return CharaHud.inRound() || CharaClientArchive.isSoulless() || CharaEffects.isGenocideActive();
    }

    public static void tick(Minecraft client) {
        if (client.screen != currentScreen) {
            if (client.screen == null) { if (currentScreen != null) onScreenClosed(currentScreen); }
            else onScreenOpened(client.screen);
        }
        if (client.screen instanceof ChronicleScreen && !chronicleCommented && chronicleOpenedAtMs > 0
                && Util.getMillis() - chronicleOpenedAtMs >= 3000L && CharaClientConfig.enabled()
                && !CharaMetaMemory.inCalm() && CharaClientArchive.isSoulless()) {
            chronicleCommented = true;
            CharaDialogueOverlay.reactMeta("meta.chronicle", 120_000L);
        }
        if (!metaActive()) { quitHovered = null; quitHoverAt = 0; return; }
        if (client.screen instanceof ChatScreen && chatInput != null && relevant()) sniffChat();
        var player = client.player;
        if (parasiteSpokenThisRound || !CharaClientArchive.isSoulless() || CharaHud.inRound()
                || player == null || client.level == null || client.isPaused() || client.screen != null
                || SREGameWorldComponent.KEY.get(client.level).getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE
                || !GameUtils.isPlayerAliveAndSurvival(player)) return;
        if (++nonCharaActiveTicks < 100 || nonCharaActiveTicks % 10 != 0) return;
        var mainHand = player.getMainHandItem();
        boolean killer = SREClient.gameComponent != null && SREClient.gameComponent.isKillerTeam(player);
        var role = SREClient.getCachedPlayerRole();
        String path = role == null ? "" : role.identifier().getPath();
        String key = null;
        if (killer && mainHand.getItem() instanceof KnifeItem) key = "meta.parasite.knife";
        else if (!killer && CharaItems.gun(mainHand)) key = "meta.parasite.gun";
        else if (path.contains("doctor") || path.contains("medic") || path.contains("nurse")) key = "meta.parasite.heal";
        else if (WorldModifierComponent.KEY.get(client.level).isModifier(player, SEModifiers.REFUGEE)) key = "meta.parasite.refugee";
        if (key != null) {
            parasiteSpokenThisRound = true;
            CharaDialogueOverlay.reactMeta(key, 60_000L);
        }
    }

    private static void sniffChat() {
        String text = chatInput.getValue();
        if (text.isEmpty() || text.startsWith("/")) return;
        text = text.toLowerCase(Locale.ROOT);
        String group, key;
        if (!chatGroups.contains("name") && contains(text, "chara", "frisk", "962", "无魂", "soulless")) {
            group = "name"; key = "meta.chat_sniff.name";
        } else if (!chatGroups.contains("plea") && contains(text, "救命", "别杀我", "放过我", "help", "spare me", "dont kill", "don't kill")) {
            group = "plea"; key = "meta.chat_sniff.plea";
        } else if (!chatGroups.contains("sorry") && contains(text, "对不起", "抱歉", "sorry")) {
            group = "sorry";
            key = (CharaHud.inRound() && !CharaHud.isHuman()) || CharaClientArchive.isSoulless()
                    ? "meta.chat_sniff.sorry_genocide" : "meta.chat_sniff.sorry";
        } else return;
        long now = Util.getMillis();
        if (now < nextChatAt) return;
        chatGroups.add(group);
        nextChatAt = now + 60_000L;
        CharaDialogueOverlay.sayPassiveCorner(key, 60_000L);
    }

    private static boolean contains(String text, String... words) {
        for (String word : words) if (text.contains(word)) return true;
        return false;
    }

    public static void renderOverScreen(Screen screen, GuiGraphics g, int mouseX, int mouseY) {
        if (!(screen instanceof PauseScreen) || !metaActive() || !relevant()) {
            quitHovered = null; quitHoverAt = 0; return;
        }
        AbstractWidget hovered = null;
        for (var child : screen.children()) {
            if (child instanceof AbstractWidget widget
                    && widget.getMessage().getContents() instanceof TranslatableContents tc
                    && Set.of("menu.disconnect", "menu.returnToMenu", "menu.quit").contains(tc.getKey())
                    && widget.isMouseOver(mouseX, mouseY)) { hovered = widget; break; }
        }
        if (hovered == null) { quitHovered = null; quitHoverAt = 0; return; }
        long now = Util.getMillis();
        if (quitHovered != hovered) {
            quitHovered = hovered;
            quitHoverAt = now;
            quitVariantSeed = java.util.concurrent.ThreadLocalRandom.current().nextInt();
        }
        if (now - quitHoverAt < 800L) return;
        var font = Minecraft.getInstance().font;
        var line = CharaClientArchive.text(CharaClientArchive.pickVariantKey(CharaEffects.isGenocideActive() || CharaHud.state().getInt("lv") >= 19
                ? "pause.quit_genocide" : "pause.quit", quitVariantSeed));
        int width = font.width(line);
        int x = hovered.getX() + hovered.getWidth() + 5;
        int y = hovered.getY() + (hovered.getHeight() - font.lineHeight) / 2;
        if (x + width + 3 > screen.width) { x = hovered.getX(); y = hovered.getY() + hovered.getHeight() + 3; }
        float scale = Math.min(1F, Math.max(1, screen.width - x - 4) / (float) Math.max(1, width));
        g.pose().pushPose();
        g.pose().translate(x, y, 650);
        g.pose().scale(scale, scale, 1);
        g.fill(-2, -1, width + 2, font.lineHeight + 1, 0xD51A0308);
        g.drawString(font, line, 0, 0, 0xFFFF263E, false);
        g.pose().popPose();
    }
}
