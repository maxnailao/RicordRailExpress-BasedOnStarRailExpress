/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.content.vote.client;

import com.mojang.blaze3d.systems.RenderSystem;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.backpack.BackpackManager;
import io.wifi.starrailexpress.backpack.BackpackState;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.data.ClientPlayerDataCache;
import io.wifi.starrailexpress.client.gui.screen.ingame.RoleCardScreen;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics;
import io.wifi.starrailexpress.client.ui.CinemaSculptAssets;
import io.wifi.starrailexpress.client.ui.RoleFlagRenderer;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.client.util.PinYinUtils;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import io.wifi.starrailexpress.progression.SelfSelectGate;
import net.exmo.sre.loading.CinemaUiBridge;
import net.exmo.sre.loading.CinemaUiBridge.Spring;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.SREDisableManager;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import org.agmas.noellesroles.client.screen.VintageTrainTicketTheme;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.lwjgl.glfw.GLFW;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * <b>贯通第一幕 → 第三幕的实感黄铜职业凭证暗匣 & 塔罗扇形手牌（Conductor's Brass Pass-Slot）</b>。
 *
 * <p>
 * 彻底抛弃跳转外部旧界面的割裂方式：本装置直接驻留在第一幕（模式传令钟）、第二幕（观星车厢地图投票）
 * 与第三幕（发车启程长镜头）的左下角控制台边缘，永不关闭投票屏、永不打断倒计时与发车动画。
 * 点击或按 {@code C} 键可展开 5 张扇形实体职业卡手牌（支持一键抛物线插卡 / 弹簧弹卡，以及内嵌曜石黄铜
 * 「活页密令职业检索簿」——自动置顶当前/胜出地图的专属职业并带全部 14×17 专属旗帜）；
 * 当服务端真正开始本局初始化锁定时，黄铜检票槽自动“哐当”扣下重型封门铁闸（PASS LOCKED）。
 * </p>
 */
@Environment(EnvType.CLIENT)
public final class OpeningRolePassDrawer {

    public record PassKind(int index, String key, FactionCardType type, String name, String enTag, int accentColor) {
    }

    private static final PassKind[] KINDS = {
            new PassKind(0, "killer", FactionCardType.KILLER, "杀手卡", "KILLER", 0xFFD94A4E),
            new PassKind(1, "civilian", FactionCardType.CIVILIAN, "平民卡", "CIVILIAN", 0xFF63BA7E),
            new PassKind(2, "neutral", FactionCardType.NEUTRAL, "中立卡", "NEUTRAL", 0xFFE3AD4F),
            new PassKind(3, "neutral_for_killer", FactionCardType.NEUTRAL_FOR_KILLER, "狼中卡", "TWILIGHT", 0xFFA76CD4),
            new PassKind(4, "selfselect", null, "自选卡", "MASTER", 0xFFF3CF83)
    };

    private static final int[] FACTION_TABS = {0, 4, 1, 2, 3, 5};
    private static final String[] FACTION_TAB_NAMES = {"全部", "杀手", "平民", "中立", "狼中", "警长"};
    private static final int[] FACTION_TAB_COLORS = {
            SRETheme.GILT, 0xFFE05A5E, 0xFF68BE82, 0xFFE3B152, 0xFFB074DE, 0xFF62B8E0
    };

    /** 必须放在所有静态常量数组初始化之后，防止构造器读取未初始化的 KINDS / FACTION_TABS。 */
    public static final OpeningRolePassDrawer SHARED = new OpeningRolePassDrawer();

    private enum Mode {
        DOCKED,
        FAN_HAND,
        ROLE_INDEX
    }

    private long nextDockCheck;
    private int ownedMask;
    private String ownedLabel = "";
    private int lastTotal = -1;
    private static CinemaUiBridge.BakedArt peek;
    private static int bakedMask = -1;
    private Mode mode = Mode.DOCKED;
    private boolean pickerCivilianOnly;
    private int pickerFactionFilter = 0; // 0 = 全部
    private String searchText = "";
    private float roleScroll;
    private float roleScrollTarget;
    private float roleMaxScroll;

    private final Spring drawerSpring = new Spring(0.0F, 260.0F, 20.0F);
    private final Spring slotHoverSpring = new Spring(0.0F, 280.0F, 20.0F);
    private final Spring shutterSpring = new Spring(0.0F, 340.0F, 18.0F);
    private final Spring[] cardHoverSprings = new Spring[KINDS.length];

    // 抛物线插卡/弹卡物理演出
    private int flyingKindIndex = -1;
    private boolean flyingInsert = true;
    private float flyingProgress = 1.0F;
    private float flyStartX, flyStartY;
    private long slotClampSparkAt;

    // 浮现反馈微条
    private String toastText = "";
    private int toastColor = SRETheme.GILT;
    private long toastUntilMs;

    // 当帧上下文（由第一/二/三幕传入）
    private boolean lastModeSupportsCards = true;
    private boolean lastIsDepartureAct;
    private boolean lastLockedByRound;
    private final List<SRERole> contextSpecialRoles = new ArrayList<>();
    private final Set<ResourceLocation> contextSpecialRoleIds = new HashSet<>();

    // 当帧热区缓存
    private float lastOpenVal;
    private int slotX, slotY, slotW, slotH;
    private int hoveredCardIndex = -1;
    private final float[] cardCx = new float[KINDS.length];
    private final float[] cardCy = new float[KINDS.length];
    private float lastCardW, lastCardH;
    private int closeOverlayX, closeOverlayY, closeOverlayW, closeOverlayH;
    private int cancelActiveX, cancelActiveY, cancelActiveW, cancelActiveH;
    private int pickerPanelX, pickerPanelY, pickerPanelW, pickerPanelH;
    private int searchBoxX, searchBoxY, searchBoxW, searchBoxH;
    private int roleGridX, roleGridY, roleGridW, roleGridH;
    private int roleCols = 3;
    private int roleCardW = 140;
    private int roleCardH = 30;
    private final List<SRERole> filteredRoles = new ArrayList<>();
    private final int[] tabX = new int[FACTION_TABS.length];
    private final int[] tabW = new int[FACTION_TABS.length];
    private int tabY, tabH;

    private OpeningRolePassDrawer() {
        for (int i = 0; i < KINDS.length; i++) {
            cardHoverSprings[i] = new Spring(0.0F, 290.0F, 20.0F);
        }
    }

    /** 查询玩家当前是否已在检票暗匣装填职业卡（供第三幕实体车票压印联名副印章）。 */
    public boolean hasEquippedPass() {
        return RoleCardScreen.activeUsedKindIndex() >= 0;
    }

    /** 返回当前装填凭证的简明联名印文（如 "杀手卡"、"自选 · 医生"）。 */
    public String equippedPassLabel() {
        int idx = RoleCardScreen.activeUsedKindIndex();
        if (idx < 0 || idx >= KINDS.length) {
            return "";
        }
        PassKind kind = KINDS[idx];
        ResourceLocation roleId = RoleCardScreen.getLastSelectedRoleId();
        if ((idx == 1 || idx == 4) && roleId != null) {
            SRERole role = TMMRoles.ROLES.get(roleId);
            if (role != null) {
                return kind.name + " · " + role.getName().getString();
            }
        }
        return kind.name;
    }

    /** 若已通过自选/平民卡锁定具体职业，返回其 14×17 专属旗帜精灵。 */
    @Nullable
    public ResourceLocation equippedRoleFlag() {
        int idx = RoleCardScreen.activeUsedKindIndex();
        if (idx != 1 && idx != 4) {
            return null;
        }
        ResourceLocation id = RoleCardScreen.getLastSelectedRoleId();
        if (id == null) {
            return null;
        }
        return RoleFlagRenderer.resolveRoleSprite(TMMRoles.ROLES.get(id));
    }

    public boolean isExpanded() {
        return mode != Mode.DOCKED;
    }

    /** 当前展开幕布遮罩强度（0=完全收起，1=完全展开），供宿主投票屏在展开时隐藏底层前景避免穿字。 */
    public float expandedAlpha() {
        return Mth.clamp(lastOpenVal, 0.0F, 1.0F);
    }

    public void closeDrawer() {
        mode = Mode.DOCKED;
        nextDockCheck = 0;
        searchText = "";
        lastOpenVal = 0.0F;
        drawerSpring.snap(0.0F);
    }

    /** 根据模式 ID 查询该模式是否支持职业卡（未知时安全视为支持）。 */
    public static boolean doesModeSupportCards(@Nullable String rawModeId) {
        if (rawModeId == null || rawModeId.isBlank()) {
            return true;
        }
        String path = VoteModePresentation.path(rawModeId);
        if (path.isBlank()) {
            return true;
        }
        for (var e : SREGameModes.GAME_MODES.entrySet()) {
            if (e.getKey() != null && path.equalsIgnoreCase(e.getKey().getPath())) {
                GameMode gm = e.getValue();
                return gm == null || gm.supportsRoleCards();
            }
        }
        return true;
    }

    /**
     * 每帧渲染：先画左下角常驻黄铜检票插槽，若展开则叠绘全屏轻雾 + 扇形手牌或内嵌密令职业检索簿。
     *
     * @param modeSupportsCards 当前或领先模式是否允许职业卡
     * @param isDepartureAct    是否处于第三幕（锁站发车承接期）
     * @param specialRoles      当前悬停/胜出地图的专属职业列表（选职业时自动置顶加金星）
     */
    public void render(GuiGraphics g, Font font, int width, int height, int mouseX, int mouseY, float dt,
                       boolean modeSupportsCards, boolean isDepartureAct, @Nullable List<SRERole> specialRoles) {
        render(g, font, width, height, mouseX, mouseY, dt, modeSupportsCards, isDepartureAct, specialRoles, -1);
    }

    /**
     * 每帧渲染：静息态绘制左下角常驻黄铜检票插槽；展开态独立升层并彻底遮蔽底层页面，杜绝跨页穿字。
     *
     * @param modeSupportsCards 当前或领先模式是否允许职业卡
     * @param isDepartureAct    是否处于第三幕（锁站发车承接期）
     * @param specialRoles      当前悬停/胜出地图的专属职业列表（选职业时自动置顶加金星）
     * @param remainingSeconds  当前投票剩余秒数（<0 表示不显示）
     */
    public void render(GuiGraphics g, Font font, int width, int height, int mouseX, int mouseY, float dt,
                       boolean modeSupportsCards, boolean isDepartureAct, @Nullable List<SRERole> specialRoles,
                       int remainingSeconds) {
        long now = System.nanoTime();
        boolean refresh = mode != Mode.DOCKED || now >= nextDockCheck;
        if (refresh) {
            nextDockCheck = now + 200_000_000L;
            RoleCardScreen.syncRoundTransitionStatic();
            int total = 0;
            ownedMask = 0;
            BackpackState bp = localBackpack();
            for (int i = 0; bp != null && i < KINDS.length; i++) {
                var type = KINDS[i].type;
                int amount = type == null ? bp.selfSelectCards : bp.cards.getOrDefault(type, 0);
                if (amount > 0) {
                    total += amount;
                    ownedMask |= 1 << i;
                }
            }
            if (total != lastTotal) {
                ownedLabel = "职业卡暗匣 (" + total + ")";
                lastTotal = total;
            }
        }
        this.lastModeSupportsCards = modeSupportsCards;
        this.lastIsDepartureAct = isDepartureAct;
        if (mode != Mode.DOCKED && !contextSpecialRoles.equals(specialRoles)) {
            contextSpecialRoles.clear();
            contextSpecialRoleIds.clear();
            if (specialRoles != null) {
                for (SRERole role : specialRoles) {
                    if (role != null && role.identifier() != null && contextSpecialRoleIds.add(role.identifier())) {
                        contextSpecialRoles.add(role);
                    }
                }
            }
        }

        boolean locked = refresh ? isRoundLocked() : lastLockedByRound;
        if (locked && !lastLockedByRound && mode != Mode.DOCKED) {
            mode = Mode.DOCKED;
            showToast("检票封箱 · 发车已锁定凭证", SRETheme.GILT);
        }
        lastLockedByRound = locked;

        // 推进物理弹簧与抛物线插卡动画
        float safeDt = Mth.clamp(dt, 0.0F, 0.05F);
        float openVal = CinemaUiBridge.motionEnabled()
                ? drawerSpring.step(mode != Mode.DOCKED ? 1.0F : 0.0F, safeDt)
                : (mode != Mode.DOCKED ? 1.0F : 0.0F);
        lastOpenVal = Mth.clamp(openVal, 0.0F, 1.0F);
        float shutterVal = CinemaUiBridge.motionEnabled()
                ? shutterSpring.step(locked ? 1.0F : 0.0F, safeDt)
                : (locked ? 1.0F : 0.0F);
        if (flyingProgress < 1.0F) {
            flyingProgress = Math.min(1.0F, flyingProgress + safeDt * 2.85F);
            if (flyingProgress >= 1.0F && flyingInsert) {
                slotClampSparkAt = System.currentTimeMillis();
            }
        }

        // 计算左下角常驻黄铜检票插槽坐标（留足上下内边距，杜绝底边裁字或与卡槽口重叠）
        boolean compact = width < 540 || height < 310;
        slotW = compact ? 148 : 172;
        slotH = compact ? 42 : 46;
        slotX = compact ? 10 : 16;
        slotY = height - slotH - (compact ? 6 : 10);

        boolean hoverSlot = mode == Mode.DOCKED && !locked
                && inside(mouseX, mouseY, slotX - 4, slotY - 14, slotW + 8, slotH + 16);
        float slotHover = CinemaUiBridge.motionEnabled()
                ? slotHoverSpring.step(hoverSlot ? 1.0F : 0.0F, safeDt)
                : (hoverSlot ? 1.0F : 0.0F);

        // 1. 仅在暗匣未完全展开时绘制左下角插槽与反馈微条，展开后彻底让位，防止底部插槽文字渗入职业卡选择界面
        if (openVal < 0.38F) {
            renderDockedPassSlot(g, font, slotHover, shutterVal, locked, isDepartureAct);
            if (flyingProgress < 1.0F && flyingKindIndex >= 0 && flyingKindIndex < KINDS.length) {
                renderFlyingCard(g);
            }
            renderToast(g, font, width);
        }

        // 2. 展开态：独立升层渲染塔罗扇形手牌 或 内嵌活页密令职业检索簿
        if (openVal > 0.02F) {
            renderExpandedOverlay(g, font, width, height, mouseX, mouseY, safeDt, openVal, remainingSeconds);
        }
    }

    private void renderDockedPassSlot(GuiGraphics g, Font font, float hover, float shutter,
                                      boolean locked, boolean isDepartureAct) {
        float t = CinemaUiBridge.motionEnabled() ? CinemaUiBridge.continuousSeconds() : 0.0F;
        int activeIdx = RoleCardScreen.activeUsedKindIndex();
        int liftY = Math.round(hover * 3.0F);
        int x = slotX;
        int y = slotY - liftY;
        float cx = x + slotW * 0.5F;

        // 底部柔和暖辉
        int glowCol = locked ? SRETheme.RED : (activeIdx >= 0 ? KINDS[activeIdx].accentColor : SRETheme.GOLD);
        float glowAlpha = (activeIdx >= 0 ? 0.24F : 0.14F) + hover * 0.16F;
        CinemaUiBridge.fillRadialGlow(g, cx, y + slotH * 0.45F, slotW * 0.62F, slotH * 0.95F,
                SRETheme.withAlpha(glowCol, glowAlpha), glowCol & 0x00FFFFFF, true);

        // 插槽上方微露的实体牌角 / 已插卡面
        if (activeIdx >= 0) {
            // 已装填：实体职业卡半截插在黄铜咬口中！
            PassKind active = KINDS[activeIdx];
            int cardW = 34;
            int cardH = 34;
            int cardX = x + 16;
            int cardY = y - 13 - Math.round(hover * 4.0F);
            drawMiniPhysicalCard(g, active, cardX, cardY, cardW, cardH, -4.0F, 1.0F, true);
            ResourceLocation chosenFlag = equippedRoleFlag();
            if (chosenFlag != null) {
                RoleFlagRenderer.drawFramedFlag(g, chosenFlag, cardX + cardW - 6, cardY - 4, 1,
                        active.accentColor, 1.0F, false);
            }
        } else if (!drawPeek(g, x + slotW / 2, y - Math.round(hover * 5))) {
            // 未装填：5 张扇形牌角微微探出插槽口，像等待抽出的塔罗手牌
            for (int i = 0; i < KINDS.length; i++) {
                float u = (i - 2.0F);
                int cnt = ownedMask & (1 << i);
                float peekLift = hover * 5.0F + (cnt > 0 ? 3.0F : 0.0F);
                float px = cx + u * 13.5F - 11.0F;
                float py = y - 8.0F - peekLift + Math.abs(u) * 2.0F;
                drawMiniPhysicalCard(g, KINDS[i], Math.round(px), Math.round(py), 22, 22,
                        u * 6.5F, cnt > 0 ? 0.94F : 0.40F, false);
            }
        }

        // 黄铜铆钉插槽外壳（盖住卡牌下半截，形成真实的“插进卡槽”层次！）
        if (!CinemaSculptAssets.draw(g, CinemaSculptAssets.Art.PASS_SLOT_BEZEL, x, y, slotW, slotH, -1)) {
            UiSurface.obsidianPanel(g, x, y, slotW, slotH, glowCol, 0.94F);
        }

        // 槽口微光灯丝
        int mouthCol = locked ? SRETheme.RED
                : (isDepartureAct ? (Mth.sin(t * 7.5F) > 0 ? SRETheme.GILT : SRETheme.AMBER)
                : (activeIdx >= 0 ? KINDS[activeIdx].accentColor : SRETheme.GOLD));
        g.fill(x + 18, y + 10, x + slotW - 18, y + 12, SRETheme.withAlpha(mouthCol, 0.78F));

        // 左侧状态宝石指示灯
        float pulse = 0.72F + 0.28F * Mth.sin(t * (isDepartureAct ? 8.0F : 3.2F));
        CinemaUiBridge.drawDiamond(g, x + 15, y + slotH - 15, 3, SRETheme.withAlpha(mouthCol, pulse));

        // 状态文字与快捷提示（铁闸合拢超过 45% 时停止绘制底层文字，防止与铁闸铭文叠字）
        if (shutter <= 0.45F) {
            int textX = x + 24;
            int textMaxW = slotW - 34;
            int line1Y = y + 17;
            int line2Y = y + 30;
            if (locked) {
                g.drawString(font, MapUiGraphics.clip(font, "检票封箱 - 已锁定", textMaxW),
                        textX, line1Y, SRETheme.GILT, false);
                String sub = activeIdx >= 0 ? equippedPassLabel() : "PASS LOCKED";
                g.drawString(font, MapUiGraphics.clip(font, sub, textMaxW),
                        textX, line2Y, SRETheme.MUTED, false);
            } else if (activeIdx >= 0) {
                g.drawString(font, MapUiGraphics.clip(font, "已装填: " + equippedPassLabel(), textMaxW),
                        textX, line1Y, SRETheme.GILT, false);
                String sub = isDepartureAct ? "[C] 终检窗口 - 改/退" : "[C] 换卡 / 弹簧退卡";
                g.drawString(font, MapUiGraphics.clip(font, sub, textMaxW),
                        textX, line2Y, isDepartureAct ? SRETheme.AMBER : SRETheme.MUTED, false);
            } else {
                String title = isDepartureAct ? "终检窗口 - 职业卡" : ownedLabel;
                g.drawString(font, MapUiGraphics.clip(font, title, textMaxW),
                        textX, line1Y, hover > 0.2F ? SRETheme.GILT : SRETheme.IVORY, false);
                String sub = !lastModeSupportsCards ? "该班次不支持(自动退)"
                        : (isDepartureAct ? "[C] 发车前最后装填" : "[C] 展开扇形凭证手牌");
                g.drawString(font, MapUiGraphics.clip(font, sub, textMaxW),
                        textX, line2Y, !lastModeSupportsCards ? SRETheme.AMBER : SRETheme.MUTED, false);
            }
        }

        // 重型黄铜封门铁闸（先 flush 再以近不透明金属渐变盖住，杜绝透字）
        if (shutter > 0.02F) {
            g.flush();
            int shH = Math.round(slotH * Mth.clamp(shutter, 0.0F, 1.0F));
            int shBot = y + Math.min(slotH - 3, shH);
            g.fillGradient(x + 3, y + 3, x + slotW - 3, shBot, 0xF72A2018, 0xFC140F12);
            g.fill(x + 3, Math.max(y + 3, shBot - 1), x + slotW - 3, Math.min(y + slotH - 2, shBot + 1),
                    SRETheme.GILT);
            if (shutter > 0.55F) {
                float textA = Mth.clamp((shutter - 0.55F) / 0.45F, 0.0F, 1.0F);
                g.drawCenteredString(font, "检票封箱 - PASS LOCKED", x + slotW / 2, y + 12,
                        SRETheme.withAlpha(SRETheme.GILT, textA));
                String lockedSub = activeIdx >= 0 ? equippedPassLabel() : "本局凭证已锁定";
                g.drawCenteredString(font, MapUiGraphics.clip(font, lockedSub, slotW - 16),
                        x + slotW / 2, y + 25, SRETheme.withAlpha(SRETheme.BODY, textA));
            }
        }

        // 咬口夹紧火星（插卡落定瞬间 0.45s）
        float sparkT = (System.currentTimeMillis() - slotClampSparkAt) / 450.0F;
        if (sparkT >= 0.0F && sparkT < 1.0F && CinemaUiBridge.motionEnabled()) {
            var sp = CinemaUiBridge.quads(g, true);
            Matrix4f m = g.pose().last().pose();
            float alpha = 1.0F - sparkT;
            for (int i = 0; i < 10; i++) {
                float a = -Mth.PI * (0.12F + 0.76F * (i / 9.0F));
                float dist = 8.0F + SRETheme.easeOutCubic(sparkT) * (24.0F + (i % 3) * 10.0F);
                float sx = cx + Mth.cos(a) * dist;
                float sy = y + 10.0F + Mth.sin(a) * dist;
                CinemaUiBridge.putStrokeSegment(sp, m, sx, sy,
                        sx - Mth.cos(a) * 5.5F * alpha, sy - Mth.sin(a) * 5.5F * alpha,
                        1.2F, SRETheme.withAlpha(i % 2 == 0 ? SRETheme.GILT : SRETheme.EMBER, alpha));
            }
        }
    }

    private void renderFlyingCard(GuiGraphics g) {
        float t = SRETheme.easeInOutCubic(flyingProgress);
        float dstX = slotX + slotW * 0.5F;
        float dstY = slotY + 6.0F;
        float sx = flyingInsert ? flyStartX : dstX;
        float sy = flyingInsert ? flyStartY : dstY;
        float ex = flyingInsert ? dstX : flyStartX;
        float ey = flyingInsert ? dstY : flyStartY;
        float px = Mth.lerp(t, sx, ex);
        float py = Mth.lerp(t, sy, ey) - Mth.sin(t * Mth.PI) * 58.0F;
        float scale = flyingInsert ? Mth.lerp(t, 1.0F, 0.44F) : Mth.lerp(t, 0.48F, 0.96F);
        float deg = (1.0F - t) * (flyingInsert ? -18.0F : 16.0F);
        int cw = Math.max(18, Math.round(58 * scale));
        int ch = Math.max(24, Math.round(78 * scale));
        drawMiniPhysicalCard(g, KINDS[flyingKindIndex], Math.round(px - cw * 0.5F), Math.round(py - ch * 0.5F),
                cw, ch, deg, 1.0F - (flyingInsert ? Math.max(0.0F, (t - 0.78F) / 0.22F) : 0.0F), true);
    }

    private void renderExpandedOverlay(GuiGraphics g, Font font, int width, int height,
                                       int mouseX, int mouseY, float dt, float openVal, int remainingSeconds) {
        float alpha = Mth.clamp(openVal, 0.0F, 1.0F);
        // 刷空底层投票页面残留缓冲并独立升至 Z=+300，使用实感曜石剧场幕布彻底隔绝底层文字透出与深度冲突
        g.flush();
        var pose = g.pose();
        pose.pushPose();
        pose.translate(0.0F, 0.0F, 300.0F);
        try {
            float curtainAlpha = Math.min(0.985F, alpha * 1.02F);
            g.fillGradient(0, 0, width, height,
                    SRETheme.withAlpha(0xFF0A0B13, curtainAlpha),
                    SRETheme.withAlpha(0xFF05060A, curtainAlpha));
            CinemaUiBridge.fillRadialGlow(g, width * 0.5F, height * 0.56F, width * 0.48F, height * 0.46F,
                    SRETheme.withAlpha(SRETheme.GOLD, 0.16F * alpha), 0x00D9A441, true);
            CinemaUiBridge.drawCinemaVignette(g, width, height, 0.62F * alpha);

            // 右上角轻量实时投票余时铜牌（无需透过半透明底幕看底层乱字也能掌控倒计时）
            if (remainingSeconds >= 0 && mode == Mode.FAN_HAND) {
                String timerStr = "投票余时 " + remainingSeconds + "s";
                int pw = font.width(timerStr) + 16;
                int px = width - pw - 12;
                int py = 10;
                UiSurface.roundRect(g, px, py, px + pw, py + 17, 2, SRETheme.withAlpha(0xFF14111A, 0.94F * alpha));
                UiSurface.roundBorder(g, px, py, px + pw, py + 17, 2, 1,
                        SRETheme.withAlpha(remainingSeconds <= 10 ? SRETheme.SIGNAL : SRETheme.GOLD, 0.85F * alpha));
                g.drawString(font, timerStr, px + 8, py + 4,
                        SRETheme.withAlpha(remainingSeconds <= 10 ? SRETheme.SIGNAL : SRETheme.GILT, alpha), false);
            }

            if (mode == Mode.ROLE_INDEX) {
                renderRoleIndexBook(g, font, width, height, mouseX, mouseY, dt, alpha);
            } else {
                renderTarotFanHand(g, font, width, height, mouseX, mouseY, dt, alpha);
            }
        } finally {
            g.flush();
            pose.popPose();
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 展开形态 A：5 张塔罗扇形实体职业卡手牌
    // ══════════════════════════════════════════════════════════════════

    private void renderTarotFanHand(GuiGraphics g, Font font, int width, int height,
                                    int mouseX, int mouseY, float dt, float alpha) {
        float cx = width * 0.5F;
        float t = CinemaUiBridge.motionEnabled() ? CinemaUiBridge.continuousSeconds() : 0.0F;
        boolean compactH = height < 310;
        int topY = compactH ? 12 : Math.max(18, Math.round(height * 0.10F));

        // 顶部剧场标头（按真实 CJK 字高 1.42x 预留间距，与下方牌区严格分区零撞车）
        int titlePx = (width < 520 || compactH) ? 14 : 18;
        String title = lastIsDepartureAct ? "终检凭证暗匣 - 发车前最后装填" : "列车长黄铜凭证暗匣";
        CinemaUiBridge.drawHeadline(g, title, Math.round(cx), topY, titlePx, width - 96,
                SRETheme.withAlpha(SRETheme.IVORY, alpha), true);
        int divY = topY + Math.round(titlePx * 1.42F) + 5;
        CinemaUiBridge.drawDivider(g, Math.round(cx), divY, Math.min(280, width - 100), alpha * 0.85F);

        int subY = divY + 7;
        String subMsg = !lastModeSupportsCards
                ? "[提示] 当前领先班次不支持职业卡（若最终生效，开局自动全额退还）"
                : (lastIsDepartureAct
                ? "列车正在进站加载，封箱前点击牌面即可拍入检票口或弹回退卡"
                : "点击牌面拍入检票插槽，再次点击弹簧退卡（自选/平民卡可当场选职）");
        int subCol = !lastModeSupportsCards ? SRETheme.AMBER : (lastIsDepartureAct ? SRETheme.GILT : SRETheme.BODY);
        g.drawCenteredString(font, MapUiGraphics.clip(font, subMsg, width - 48),
                Math.round(cx), subY, SRETheme.withAlpha(subCol, alpha));

        // 严格界定牌区上下边界（上不压副标题、下不撞底部按钮）
        int btnY = height - (compactH ? 26 : 32);
        int cardsTopLimit = subY + 14;
        int cardsBotLimit = btnY - 8;
        int availCardsH = Math.max(76, cardsBotLimit - cardsTopLimit);

        float hoverLift = compactH ? 9.0F : 18.0F;
        float hoverScale = compactH ? 1.05F : 1.09F;
        float archDropUnit = compactH ? 3.0F : 6.2F;
        float maxCardHByAvail = (availCardsH - hoverLift - archDropUnit * 2.0F) / hoverScale;
        float cardH = Mth.clamp(maxCardHByAvail, 74.0F, 158.0F);
        float cardW = Mth.clamp(Math.min(width * 0.145F, cardH / 1.42F), 62.0F, 112.0F);
        cardH = Math.min(cardH, cardW * 1.44F);
        lastCardW = cardW;
        lastCardH = cardH;
        float spread = Math.min(cardW * 0.96F, (width - 68.0F) / 5.0F);
        float baseCy = cardsTopLimit + availCardsH * 0.50F + (1.0F - alpha) * 32.0F;

        hoveredCardIndex = -1;
        // 先自右向左判定最上层命中（模拟真实扇形手牌叠压）
        for (int i = KINDS.length - 1; i >= 0; i--) {
            float u = i - 2.0F;
            float px = cx + u * spread * alpha;
            float py = baseCy + (u * u) * archDropUnit;
            cardCx[i] = px;
            cardCy[i] = py;
            if (Math.abs(mouseX - px) <= cardW * 0.48F && Math.abs(mouseY - py) <= cardH * 0.54F && hoveredCardIndex < 0) {
                hoveredCardIndex = i;
            }
        }

        // 先画未悬停牌，flush 后以更高 Z 平面绘制悬停牌，保证相邻扇形牌的文字绝不透到悬停牌面上！
        for (int pass = 0; pass < 2; pass++) {
            if (pass == 1) {
                g.flush();
            }
            for (int i = 0; i < KINDS.length; i++) {
                boolean isHov = (i == hoveredCardIndex);
                if ((pass == 0 && isHov) || (pass == 1 && !isHov)) {
                    continue;
                }
                float u = i - 2.0F;
                float hv = CinemaUiBridge.motionEnabled()
                        ? cardHoverSprings[i].step(isHov ? 1.0F : 0.0F, dt)
                        : (isHov ? 1.0F : 0.0F);
                float angle = u * 6.4F * (1.0F - hv * 0.85F) * alpha;
                float drawX = cardCx[i];
                float drawY = cardCy[i] - hv * hoverLift;
                float scale = 1.0F + hv * (hoverScale - 1.0F);
                float cardZ = isHov ? 40.0F : (i * 2.0F);
                renderTarotPassCard(g, font, KINDS[i], drawX, drawY, cardZ, cardW * scale, cardH * scale, angle, hv, t, alpha);
            }
        }
        g.flush();

        // 底部关闭与退卡快捷按钮（始终低于牌区下沿）
        int activeIdx = RoleCardScreen.activeUsedKindIndex();
        boolean hasCancel = activeIdx >= 0;
        closeOverlayW = 112;
        closeOverlayH = 22;
        if (hasCancel) {
            cancelActiveW = 132;
            cancelActiveH = 22;
            cancelActiveX = Math.round(cx) - cancelActiveW - 8;
            cancelActiveY = btnY;
            closeOverlayX = Math.round(cx) + 8;
            closeOverlayY = btnY;
            boolean hovCancel = inside(mouseX, mouseY, cancelActiveX, cancelActiveY, cancelActiveW, cancelActiveH);
            UiSurface.controlCard(g, cancelActiveX, cancelActiveY, cancelActiveW, cancelActiveH,
                    hovCancel ? 1.0F : 0.0F, false, true, SRETheme.RED, alpha);
            g.drawCenteredString(font, "弹簧退回已装填凭证", cancelActiveX + cancelActiveW / 2, cancelActiveY + 7,
                    SRETheme.withAlpha(hovCancel ? SRETheme.IVORY : SRETheme.RED, alpha));
        } else {
            cancelActiveW = 0;
            closeOverlayX = Math.round(cx) - closeOverlayW / 2;
            closeOverlayY = btnY;
        }
        boolean hovClose = inside(mouseX, mouseY, closeOverlayX, closeOverlayY, closeOverlayW, closeOverlayH);
        UiSurface.controlCard(g, closeOverlayX, closeOverlayY, closeOverlayW, closeOverlayH,
                hovClose ? 1.0F : 0.0F, false, true, SRETheme.GOLD, alpha);
        g.drawCenteredString(font, "收起暗匣 [C / ESC]", closeOverlayX + closeOverlayW / 2, closeOverlayY + 7,
                SRETheme.withAlpha(hovClose ? SRETheme.GILT : SRETheme.BODY, alpha));
    }

    private void renderTarotPassCard(GuiGraphics g, Font font, PassKind kind, float cx, float cy, float cardZ,
                                     float w, float h, float deg, float hover, float t, float alpha) {
        boolean used = RoleCardScreen.isKindUsed(kind.index);
        int count = countOf(kind);
        int cooldown = cooldownOf(kind);
        int usedToday = dailyUsedOf(kind);
        int dailyCap = dailyCapOf(kind);
        boolean limitReached = dailyCap >= 0 && usedToday >= dailyCap;
        boolean playerGateFail = kind.type == FactionCardType.KILLER && onlinePlayerCount() > 0
                && onlinePlayerCount() < BackpackManager.KILLER_CARD_MIN_PLAYERS;
        boolean usable = used || (count > 0 && cooldown <= 0 && !limitReached && !playerGateFail);

        var pose = g.pose();
        pose.pushPose();
        pose.translate(cx, cy, cardZ);
        if (Math.abs(deg) > 0.01F) {
            pose.mulPose(new Quaternionf().rotationZ(deg * Mth.DEG_TO_RAD));
        }

        int x = Math.round(-w * 0.5F);
        int y = Math.round(-h * 0.5F);
        int iw = Math.max(40, Math.round(w));
        int ih = Math.max(56, Math.round(h));

        // 悬停或已装填时的外发光
        if (hover > 0.06F || used) {
            CinemaUiBridge.fillRadialGlow(g, 0, 0, w * 0.72F, h * 0.68F,
                    SRETheme.withAlpha(kind.accentColor, (used ? 0.30F : 0.24F * hover) * alpha),
                    kind.accentColor & 0x00FFFFFF, true);
        }

        // 先铺实底曜石卡板，彻底阻断下方叠压牌的文字透出
        g.fillGradient(x + 1, y + 1, x + iw - 1, y + ih - 1,
                SRETheme.withAlpha(0xFF16131D, alpha), SRETheme.withAlpha(0xFF0A0910, alpha));
        int borderCol = used ? SRETheme.GILT : (usable ? SRETheme.blendColors(SRETheme.BORDER, kind.accentColor, 0.45F + hover * 0.55F) : 0xFF3A353D);
        UiSurface.obsidianPanel(g, x, y, iw, ih, borderCol, alpha * (usable ? 0.98F : 0.88F));

        // 顶部阵营鎏金光带
        g.fillGradient(x + 4, y + 3, x + iw - 4, y + 6,
                SRETheme.withAlpha(kind.accentColor, (usable ? 0.85F : 0.30F) * alpha),
                SRETheme.withAlpha(SRETheme.GILT, (usable ? 0.65F : 0.15F) * alpha));

        // 悬停烫金斜扫光
        if (hover > 0.15F && CinemaUiBridge.motionEnabled()) {
            float sweep = ((t * 1.4F + kind.index * 0.25F) % 1.8F) - 0.3F;
            if (sweep >= 0.0F && sweep <= 1.0F) {
                var glint = CinemaUiBridge.quads(g, true);
                Matrix4f m = pose.last().pose();
                float gx = Mth.lerp(sweep, x, x + iw);
                int c0 = SRETheme.withAlpha(0xFFFFF0C4, 0.24F * hover * alpha);
                int c1 = 0x00FFF0C4;
                CinemaUiBridge.putQuad(glint, m, gx - 14, y + 4, c1, gx, y + 4, c0,
                        gx - 18, y + ih - 4, c0, gx - 32, y + ih - 4, c1);
            }
        }

        // 中央复古卡面艺术图框（小高度自适应收缩，给下方名称与状态留足垂直间距）
        int artBoxSize = Mth.clamp(Math.min(iw - 18, Math.round(ih * (ih < 105 ? 0.36F : 0.43F))), 24, 56);
        int artX = -artBoxSize / 2;
        int artY = y + (ih < 105 ? 10 : 14);
        UiSurface.roundRect(g, artX - 3, artY - 3, artX + artBoxSize + 3, artY + artBoxSize + 3, 2,
                SRETheme.withAlpha(0xFF0A0910, 0.96F * alpha));
        UiSurface.roundBorder(g, artX - 3, artY - 3, artX + artBoxSize + 3, artY + artBoxSize + 3, 2, 1,
                SRETheme.withAlpha(kind.accentColor, 0.55F * alpha));
        ResourceLocation tex = VintageTrainTicketTheme.getFactionCardTexture(kind.key);
        g.flush();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        float bright = usable ? 1.0F : 0.45F;
        RenderSystem.setShaderColor(bright, bright, bright, alpha);
        g.blit(tex, artX, artY, artBoxSize, artBoxSize, 0, 0, 32, 32, 32, 32);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();

        // 若已装填：盖上鎏金火漆已装填印章
        if (used) {
            UiSurface.drawWaxSeal(g, font, artX + artBoxSize - 4, artY + artBoxSize - 4, 30.0F, "已插",
                    UiSurface.SealStyle.GOLD, 1.0F, alpha);
        }

        // 卡名与状态
        int textY = artY + artBoxSize + (ih < 105 ? 5 : 8);
        g.drawCenteredString(font, MapUiGraphics.clip(font, kind.name, iw - 8), 0, textY,
                SRETheme.withAlpha(used ? SRETheme.GILT : (usable ? SRETheme.IVORY : SRETheme.MUTED), alpha));

        String status;
        int statusCol;
        if (used) {
            status = (kind.type == null || kind.type == FactionCardType.CIVILIAN) ? "[已装] 改/退" : "[已装] 点退";
            statusCol = SRETheme.GREEN;
        } else if (count <= 0) {
            status = "未持有 (0)";
            statusCol = SRETheme.MUTED;
        } else if (cooldown > 0) {
            status = "冷却 " + cooldown + " 局";
            statusCol = SRETheme.AMBER;
        } else if (limitReached) {
            status = dailyCap == 0 ? "今日已禁用" : "今日上限已满";
            statusCol = SRETheme.RED;
        } else if (playerGateFail) {
            status = "需 " + BackpackManager.KILLER_CARD_MIN_PLAYERS + " 人局";
            statusCol = SRETheme.AMBER;
        } else {
            status = "持有 x" + count;
            statusCol = kind.accentColor;
        }
        int statusY = textY + 12;
        if (statusY + 9 <= y + ih - 4) {
            g.drawCenteredString(font, MapUiGraphics.clip(font, status, iw - 10), 0, statusY,
                    SRETheme.withAlpha(statusCol, alpha));
        }

        // 今日额度琥珀圆点或底部英文微标（仅空间充裕时绘制，绝不撞 status！）
        int pipY = y + ih - 10;
        if (pipY > statusY + 11) {
            if (dailyCap > 0 && dailyCap <= 6) {
                int pipSpan = dailyCap * 8;
                int px0 = -pipSpan / 2 + 4;
                for (int p = 0; p < dailyCap; p++) {
                    boolean spent = p < usedToday;
                    CinemaUiBridge.drawDiamond(g, px0 + p * 8, pipY, 2,
                            SRETheme.withAlpha(spent ? SRETheme.RED : SRETheme.GILT, (spent ? 0.55F : 0.90F) * alpha));
                }
            } else {
                g.drawCenteredString(font, kind.enTag, 0, pipY - 3, SRETheme.withAlpha(SRETheme.BRONZE, 0.78F * alpha));
            }
        }

        pose.popPose();
    }

    // ══════════════════════════════════════════════════════════════════
    // 展开形态 B：内嵌曜石黄铜「活页密令职业检索簿」（自选卡 / 平民卡直选）
    // ══════════════════════════════════════════════════════════════════

    private void renderRoleIndexBook(GuiGraphics g, Font font, int width, int height,
                                     int mouseX, int mouseY, float dt, float alpha) {
        pickerPanelW = Mth.clamp(Math.round(width * 0.80F), 320, 620);
        pickerPanelH = Mth.clamp(Math.round(height * 0.80F), 210, 390);
        pickerPanelX = (width - pickerPanelW) / 2;
        pickerPanelY = (height - pickerPanelH) / 2 + Math.round((1.0F - alpha) * 18.0F);

        g.flush();
        g.fillGradient(pickerPanelX + 1, pickerPanelY + 1, pickerPanelX + pickerPanelW - 1, pickerPanelY + pickerPanelH - 1,
                SRETheme.withAlpha(0xFF15121C, alpha), SRETheme.withAlpha(0xFF0A0910, alpha));
        UiSurface.obsidianPanel(g, pickerPanelX, pickerPanelY, pickerPanelW, pickerPanelH, SRETheme.GILT, alpha);

        // 顶部标题与返回扇形手牌按钮
        String title = pickerCivilianOnly ? "平民凭证 - 指定平民职业" : "自选凭证 - 活页密令检录簿";
        g.drawString(font, title, pickerPanelX + 16, pickerPanelY + 13, SRETheme.withAlpha(SRETheme.GILT, alpha), false);

        closeOverlayW = 74;
        closeOverlayH = 18;
        closeOverlayX = pickerPanelX + pickerPanelW - closeOverlayW - 12;
        closeOverlayY = pickerPanelY + 9;
        boolean hovBack = inside(mouseX, mouseY, closeOverlayX, closeOverlayY, closeOverlayW, closeOverlayH);
        UiSurface.controlCard(g, closeOverlayX, closeOverlayY, closeOverlayW, closeOverlayH,
                hovBack ? 1.0F : 0.0F, false, true, SRETheme.GOLD, alpha);
        g.drawCenteredString(font, "< 回手牌", closeOverlayX + closeOverlayW / 2, closeOverlayY + 5,
                SRETheme.withAlpha(hovBack ? SRETheme.GILT : SRETheme.BODY, alpha));

        // 阵营筛选项（窄屏时自动与搜索框分两行，彻底消除挤压！）
        tabY = pickerPanelY + 32;
        tabH = 18;
        int curTabX = pickerPanelX + 14;
        for (int i = 0; i < FACTION_TABS.length; i++) {
            int ft = FACTION_TABS[i];
            boolean enabled = !pickerCivilianOnly || ft == 1;
            int tw = Math.max(36, font.width(FACTION_TAB_NAMES[i]) + 14);
            tabX[i] = curTabX;
            tabW[i] = tw;
            boolean sel = pickerFactionFilter == ft;
            boolean hov = enabled && inside(mouseX, mouseY, curTabX, tabY, tw, tabH);
            UiSurface.controlCard(g, curTabX, tabY, tw, tabH, hov ? 1.0F : 0.0F, sel, enabled,
                    FACTION_TAB_COLORS[i], alpha);
            g.drawCenteredString(font, FACTION_TAB_NAMES[i], curTabX + tw / 2, tabY + 5,
                    SRETheme.withAlpha(sel ? SRETheme.GILT : (enabled ? SRETheme.BODY : SRETheme.MUTED), alpha));
            curTabX += tw + 5;
        }

        // 即时拼音/ID 搜索框（宽屏居右同行，窄屏独立换行给足宽度！）
        boolean splitSearchRow = (pickerPanelX + pickerPanelW - 14 - (curTabX + 6)) < 118;
        if (splitSearchRow) {
            searchBoxX = pickerPanelX + 14;
            searchBoxY = tabY + tabH + 5;
            searchBoxW = pickerPanelW - 28;
        } else {
            searchBoxX = Math.max(curTabX + 6, pickerPanelX + pickerPanelW - 186);
            searchBoxY = tabY;
            searchBoxW = Math.max(116, pickerPanelX + pickerPanelW - 14 - searchBoxX);
        }
        searchBoxH = tabH;
        UiSurface.roundRect(g, searchBoxX, searchBoxY, searchBoxX + searchBoxW, searchBoxY + searchBoxH, 2,
                SRETheme.withAlpha(0xFF0A0910, 0.92F * alpha));
        UiSurface.roundBorder(g, searchBoxX, searchBoxY, searchBoxX + searchBoxW, searchBoxY + searchBoxH, 2, 1,
                SRETheme.withAlpha(SRETheme.GOLD, 0.72F * alpha));
        String searchShow = searchText.isEmpty() ? "键入检索职业或拼音..." : (searchText + "_");
        g.drawString(font, MapUiGraphics.clip(font, searchShow, searchBoxW - 10),
                searchBoxX + 5, searchBoxY + 5,
                SRETheme.withAlpha(searchText.isEmpty() ? SRETheme.MUTED : SRETheme.IVORY, alpha), false);

        // 职业网格区
        roleGridX = pickerPanelX + 14;
        roleGridY = searchBoxY + searchBoxH + 8;
        roleGridW = pickerPanelW - 28;
        roleGridH = Math.max(70, pickerPanelY + pickerPanelH - roleGridY - 26);
        int gap = 6;
        roleCols = Mth.clamp((roleGridW - 8) / 136, 2, 4);
        roleCardW = (roleGridW - 12 - gap * (roleCols - 1)) / roleCols;
        roleCardH = 30;

        int totalRows = (filteredRoles.size() + roleCols - 1) / roleCols;
        int contentH = totalRows * (roleCardH + gap);
        roleMaxScroll = Math.max(0.0F, contentH - roleGridH);
        roleScrollTarget = Mth.clamp(roleScrollTarget, 0.0F, roleMaxScroll);
        roleScroll = SRETheme.approach(roleScroll, roleScrollTarget, dt, 16.0F);

        g.enableScissor(roleGridX, roleGridY, roleGridX + roleGridW, roleGridY + roleGridH);
        for (int i = 0; i < filteredRoles.size(); i++) {
            int col = i % roleCols;
            int row = i / roleCols;
            int rx = roleGridX + col * (roleCardW + gap);
            int ry = roleGridY + row * (roleCardH + gap) - Math.round(roleScroll);
            if (ry + roleCardH < roleGridY - 4 || ry > roleGridY + roleGridH + 4) {
                continue;
            }
            SRERole role = filteredRoles.get(i);
            boolean mapSpecial = role.identifier() != null && contextSpecialRoleIds.contains(role.identifier());
            boolean disabled = SREDisableManager.isRoleDisabled(role);
            boolean claimed = isClaimedByOther(role);
            boolean gated = isPlayerCountGated(role);
            boolean blocked = disabled || claimed || gated;
            boolean hov = !blocked && inside(mouseX, mouseY, rx, ry, roleCardW, roleCardH)
                    && mouseY >= roleGridY && mouseY < roleGridY + roleGridH;
            int accent = role.getColor() != 0 ? (0xFF000000 | role.getColor()) : SRETheme.GOLD;

            UiSurface.controlCard(g, rx, ry, roleCardW, roleCardH, hov ? 1.0F : 0.0F, mapSpecial, !blocked,
                    mapSpecial ? SRETheme.GILT : accent, alpha);

            // 1× 专属职业旗帜
            RoleFlagRenderer.drawFramedFlag(g, RoleFlagRenderer.resolveRoleSprite(role),
                    rx + 5, ry + 4, 1, accent, alpha * (blocked ? 0.45F : 1.0F), false);

            int tx = rx + 28;
            int avail = Math.max(24, roleCardW - 33);
            String rName = role.getName().getString();
            g.drawString(font, MapUiGraphics.clip(font, rName, avail), tx, ry + 6,
                    SRETheme.withAlpha(blocked ? SRETheme.MUTED : (hov ? SRETheme.GILT : SRETheme.IVORY), alpha), false);

            String sub;
            int subCol;
            if (disabled) {
                sub = "本局禁用";
                subCol = SRETheme.RED;
            } else if (claimed) {
                sub = "名额已满";
                subCol = SRETheme.RED;
            } else if (gated) {
                sub = "人数未达门槛";
                subCol = SRETheme.AMBER;
            } else if (mapSpecial) {
                sub = "[本站专属]";
                subCol = SRETheme.GILT;
            } else {
                sub = factionLabelFor(PlayerRoleWeightManager.getRoleType(role));
                subCol = SRETheme.MUTED;
            }
            g.drawString(font, MapUiGraphics.clip(font, sub, avail), tx, ry + 18,
                    SRETheme.withAlpha(subCol, alpha), false);
        }
        g.disableScissor();

        if (roleMaxScroll > 1.0F) {
            int thumbH = Math.max(18, Math.round(roleGridH * (roleGridH / (float) Math.max(1, contentH))));
            int thumbY = roleGridY + Math.round((roleGridH - thumbH) * (roleScroll / roleMaxScroll));
            UiSurface.scrollbar(g, roleGridX + roleGridW - UiSurface.SCROLL_WIDTH, roleGridY, roleGridH, thumbY, thumbH, false);
        }

        // 底部提示栏
        String foot = contextSpecialRoles.isEmpty()
                ? "直接键入中文或拼音即可筛选，点击职业卡面拍入检票插槽"
                : "已将当前站点专属职业置顶标金，点击即可锁定本局职业";
        g.drawCenteredString(font, MapUiGraphics.clip(font, foot, pickerPanelW - 28),
                pickerPanelX + pickerPanelW / 2, pickerPanelY + pickerPanelH - 16,
                SRETheme.withAlpha(SRETheme.GOLD_DIM, alpha));
    }

    private void renderToast(GuiGraphics g, Font font, int width) {
        long rem = toastUntilMs - System.currentTimeMillis();
        if (rem <= 0L || toastText.isBlank()) {
            return;
        }
        float alpha = Mth.clamp(rem / 450.0F, 0.0F, 1.0F);
        int tw = Math.min(width - 24, font.width(toastText) + 22);
        int tx = slotX;
        int ty = slotY - 32;
        UiSurface.roundRect(g, tx, ty, tx + tw, ty + 18, 2, SRETheme.withAlpha(0xFF120F18, 0.92F * alpha));
        UiSurface.roundBorder(g, tx, ty, tx + tw, ty + 18, 2, 1, SRETheme.withAlpha(toastColor, 0.85F * alpha));
        g.drawString(font, MapUiGraphics.clip(font, toastText, tw - 12), tx + 8, ty + 5,
                SRETheme.withAlpha(toastColor, alpha), false);
    }

    private void drawMiniPhysicalCard(GuiGraphics g, PassKind kind, int x, int y, int w, int h,
                                      float deg, float alpha, boolean brightBorder) {
        if (alpha <= 0.02F) {
            return;
        }
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x + w * 0.5F, y + h * 0.5F, 0.0F);
        if (Math.abs(deg) > 0.01F) {
            pose.mulPose(new Quaternionf().rotationZ(deg * Mth.DEG_TO_RAD));
        }
        int lx = -w / 2;
        int ly = -h / 2;
        UiSurface.roundRect(g, lx, ly, lx + w, ly + h, 2, SRETheme.withAlpha(0xFF17121A, 0.96F * alpha));
        UiSurface.roundBorder(g, lx, ly, lx + w, ly + h, 2, 1,
                SRETheme.withAlpha(brightBorder ? SRETheme.GILT : kind.accentColor, 0.88F * alpha));
        ResourceLocation tex = VintageTrainTicketTheme.getFactionCardTexture(kind.key);
        int pad = Math.max(2, w / 9);
        g.flush();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);
        try {
            g.blit(tex, lx + pad, ly + pad, Math.max(8, w - pad * 2), Math.max(8, h - pad * 2), 0, 0, 32, 32, 32, 32);
        } finally {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.disableBlend();
            RenderSystem.enableDepthTest();
        }
        pose.popPose();
    }

    // ══════════════════════════════════════════════════════════════════
    // 输入交互（消费展开态全部输入；静息态仅消费卡槽区域与 C 快捷键）
    // ══════════════════════════════════════════════════════════════════

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return mode != Mode.DOCKED;
        }
        if (mode == Mode.DOCKED) {
            if (inside(mouseX, mouseY, slotX - 4, slotY - 16, slotW + 8, slotH + 18)) {
                if (isRoundLocked()) {
                    showToast("列车已锁定发车，凭证暗匣已封箱", SRETheme.RED);
                    playSound(SoundEvents.IRON_DOOR_CLOSE, 1.2F, 0.35F);
                } else {
                    openFanHand();
                }
                return true;
            }
            return false;
        }

        if (mode == Mode.FAN_HAND) {
            if (hoveredCardIndex >= 0 && hoveredCardIndex < KINDS.length) {
                onFanCardClicked(hoveredCardIndex);
                return true;
            }
            if (cancelActiveW > 0 && inside(mouseX, mouseY, cancelActiveX, cancelActiveY, cancelActiveW, cancelActiveH)) {
                cancelActiveCard();
                return true;
            }
            if (inside(mouseX, mouseY, closeOverlayX, closeOverlayY, closeOverlayW, closeOverlayH)) {
                closeWithSound();
                return true;
            }
            // 点空白处收起暗匣
            closeWithSound();
            return true;
        }

        if (mode == Mode.ROLE_INDEX) {
            if (inside(mouseX, mouseY, closeOverlayX, closeOverlayY, closeOverlayW, closeOverlayH)) {
                mode = Mode.FAN_HAND;
                searchText = "";
                playSound(SoundEvents.BOOK_PAGE_TURN, 0.95F, 0.55F);
                return true;
            }
            if (!inside(mouseX, mouseY, pickerPanelX, pickerPanelY, pickerPanelW, pickerPanelH)) {
                closeWithSound();
                return true;
            }
            for (int i = 0; i < FACTION_TABS.length; i++) {
                int ft = FACTION_TABS[i];
                if ((!pickerCivilianOnly || ft == 1) && inside(mouseX, mouseY, tabX[i], tabY, tabW[i], tabH)) {
                    pickerFactionFilter = ft;
                    rebuildFilteredRoles();
                    playSound(SoundEvents.UI_BUTTON_CLICK.value(), 1.15F, 0.40F);
                    return true;
                }
            }
            if (inside(mouseX, mouseY, roleGridX, roleGridY, roleGridW, roleGridH)) {
                int gap = 6;
                for (int i = 0; i < filteredRoles.size(); i++) {
                    int col = i % roleCols;
                    int row = i / roleCols;
                    int rx = roleGridX + col * (roleCardW + gap);
                    int ry = roleGridY + row * (roleCardH + gap) - Math.round(roleScroll);
                    if (inside(mouseX, mouseY, rx, ry, roleCardW, roleCardH)) {
                        selectSpecificRole(filteredRoles.get(i), rx + roleCardW * 0.5F, ry + roleCardH * 0.5F);
                        return true;
                    }
                }
            }
            return true;
        }
        return false;
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double verticalAmount) {
        if (mode == Mode.ROLE_INDEX && verticalAmount != 0) {
            roleScrollTarget = Mth.clamp(roleScrollTarget - (float) verticalAmount * 36.0F, 0.0F, roleMaxScroll);
            return true;
        }
        return mode != Mode.DOCKED;
    }

    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (mode == Mode.ROLE_INDEX) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                mode = Mode.FAN_HAND;
                searchText = "";
                playSound(SoundEvents.BOOK_PAGE_TURN, 0.95F, 0.55F);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !searchText.isEmpty()) {
                searchText = searchText.substring(0, searchText.length() - 1);
                rebuildFilteredRoles();
                return true;
            }
            return true;
        }
        if (mode == Mode.FAN_HAND) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_C) {
                closeWithSound();
                return true;
            }
            if (keyCode >= GLFW.GLFW_KEY_1 && keyCode <= GLFW.GLFW_KEY_5) {
                onFanCardClicked(keyCode - GLFW.GLFW_KEY_1);
                return true;
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_C) {
            if (isRoundLocked()) {
                showToast("列车已锁定发车，凭证暗匣已封箱", SRETheme.RED);
                playSound(SoundEvents.IRON_DOOR_CLOSE, 1.2F, 0.35F);
            } else {
                openFanHand();
            }
            return true;
        }
        return false;
    }

    public boolean charTyped(char codePoint, int modifiers) {
        if (mode == Mode.ROLE_INDEX && !Character.isISOControl(codePoint)) {
            if (searchText.length() < 24) {
                searchText += codePoint;
                rebuildFilteredRoles();
            }
            return true;
        }
        return mode != Mode.DOCKED;
    }

    // ══════════════════════════════════════════════════════════════════
    // 业务指令执行与物理动效触发
    // ══════════════════════════════════════════════════════════════════

    private void openFanHand() {
        mode = Mode.FAN_HAND;
        drawerSpring.snap(0.12F);
        playSound(SoundEvents.BOOK_PAGE_TURN, 1.08F, 0.65F);
    }

    private void closeWithSound() {
        mode = Mode.DOCKED;
        searchText = "";
        playSound(SoundEvents.BOOK_PAGE_TURN, 0.88F, 0.45F);
    }

    private void onFanCardClicked(int index) {
        PassKind kind = KINDS[index];
        if (RoleCardScreen.isKindUsed(index)) {
            if (kind.type == null || kind.type == FactionCardType.CIVILIAN) {
                openRoleIndex(kind.type == FactionCardType.CIVILIAN);
                return;
            }
            cancelActiveCard();
            return;
        }
        int count = countOf(kind);
        if (count <= 0) {
            showToast("未持有" + kind.name, SRETheme.RED);
            playSound(SoundEvents.VILLAGER_NO, 1.05F, 0.40F);
            return;
        }
        int cd = cooldownOf(kind);
        if (cd > 0) {
            showToast(kind.name + "冷却中（剩余 " + cd + " 局）", SRETheme.AMBER);
            playSound(SoundEvents.VILLAGER_NO, 1.0F, 0.40F);
            return;
        }
        int cap = dailyCapOf(kind);
        if (cap >= 0 && dailyUsedOf(kind) >= cap) {
            showToast(cap == 0 ? (kind.name + "今日已禁用") : (kind.name + "今日使用次数已满"), SRETheme.RED);
            playSound(SoundEvents.VILLAGER_NO, 1.0F, 0.40F);
            return;
        }
        if (kind.type == FactionCardType.KILLER && onlinePlayerCount() > 0
                && onlinePlayerCount() < BackpackManager.KILLER_CARD_MIN_PLAYERS) {
            showToast("杀手卡需满 " + BackpackManager.KILLER_CARD_MIN_PLAYERS + " 人局方可使用", SRETheme.AMBER);
            playSound(SoundEvents.VILLAGER_NO, 1.0F, 0.40F);
            return;
        }

        // 若已装填其它卡，先提示退回旧卡
        int prev = RoleCardScreen.activeUsedKindIndex();
        if (prev >= 0 && prev != index) {
            cancelActiveCardSilent(prev);
        }

        if (kind.type == null || kind.type == FactionCardType.CIVILIAN) {
            openRoleIndex(kind.type == FactionCardType.CIVILIAN);
            return;
        }

        sendCommand("sre:pass activate " + kind.key);
        RoleCardScreen.markKindRequested(index, count);
        launchFlyCard(index, true, cardCx[index], cardCy[index]);
        mode = Mode.DOCKED;
        showToast("已拍入检票槽 · " + kind.name, kind.accentColor);
        playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.18F, 0.55F);
    }

    private void openRoleIndex(boolean civilianOnly) {
        this.pickerCivilianOnly = civilianOnly;
        this.pickerFactionFilter = civilianOnly ? 1 : 0;
        this.searchText = "";
        this.roleScroll = 0.0F;
        this.roleScrollTarget = 0.0F;
        rebuildFilteredRoles();
        this.mode = Mode.ROLE_INDEX;
        playSound(SoundEvents.BOOK_PAGE_TURN, 1.15F, 0.60F);
    }

    private void selectSpecificRole(SRERole role, float originX, float originY) {
        if (role == null || SREDisableManager.isRoleDisabled(role) || isClaimedByOther(role) || isPlayerCountGated(role)) {
            if (role != null) {
                org.agmas.noellesroles.game.roles.neutral.chara.client.CharaUiMeta.onRoleCardPick(role, true);
            }
            playSound(SoundEvents.VILLAGER_NO, 1.05F, 0.40F);
            return;
        }
        int kindIndex = pickerCivilianOnly ? 1 : 4;
        int before = countOf(KINDS[kindIndex]);
        if (!RoleCardScreen.isKindUsed(kindIndex) && before <= 0) {
            showToast("未持有" + KINDS[kindIndex].name, SRETheme.RED);
            return;
        }
        int prev = RoleCardScreen.activeUsedKindIndex();
        if (prev >= 0 && prev != kindIndex) {
            cancelActiveCardSilent(prev);
        }
        if (pickerCivilianOnly) {
            // 平民卡改选具体职业时需先退回旧平民卡占位，否则 BackpackManager.activateCard 会判重拒绝
            if (RoleCardScreen.isKindUsed(1)) {
                sendCommand("sre:pass cancel civilian");
            }
            RoleCardScreen.markKindRequested(1, Math.max(1, before));
            RoleCardScreen.setLastSelectedRoleId(role.identifier());
            sendCommand("sre:pass activate civilian " + role.identifier());
        } else {
            if (!RoleCardScreen.isKindUsed(4)) {
                RoleCardScreen.markKindRequested(4, before);
            }
            RoleCardScreen.setLastSelectedRoleId(role.identifier());
            sendCommand("sre:pass selfselect " + role.identifier());
            org.agmas.noellesroles.game.roles.neutral.chara.client.CharaUiMeta.onRoleCardPick(role, false);
        }
        launchFlyCard(kindIndex, true, originX, originY);
        mode = Mode.DOCKED;
        searchText = "";
        showToast("已锁定凭证 · " + role.getName().getString(), SRETheme.GILT);
        playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.24F, 0.60F);
    }

    private void cancelActiveCard() {
        int activeIdx = RoleCardScreen.activeUsedKindIndex();
        if (activeIdx < 0 || activeIdx >= KINDS.length) {
            return;
        }
        PassKind kind = KINDS[activeIdx];
        var prev = RoleCardScreen.getLastSelectedRoleId();
        cancelActiveCardSilent(activeIdx);
        org.agmas.noellesroles.game.roles.neutral.chara.client.CharaUiMeta.onRoleCardCancel(prev);
        launchFlyCard(activeIdx, false, slotX + slotW * 0.5F + 64.0F, slotY - 64.0F);
        showToast("已弹簧退回 · " + kind.name + "（额度已返还）", SRETheme.GILT);
        playSound(SoundEvents.DISPENSER_DISPENSE, 1.35F, 0.45F);
    }

    private void cancelActiveCardSilent(int idx) {
        if (idx < 0 || idx >= KINDS.length) {
            return;
        }
        PassKind kind = KINDS[idx];
        sendCommand("sre:pass cancel " + kind.key);
        RoleCardScreen.clearKindUsed(idx);
    }

    private void launchFlyCard(int kindIndex, boolean insert, float x, float y) {
        this.flyingKindIndex = kindIndex;
        this.flyingInsert = insert;
        this.flyStartX = x;
        this.flyStartY = y;
        this.flyingProgress = 0.0F;
    }

    private void showToast(String msg, int color) {
        this.toastText = msg;
        this.toastColor = color;
        this.toastUntilMs = System.currentTimeMillis() + 2_600L;
    }

    private void rebuildFilteredRoles() {
        filteredRoles.clear();
        String q = searchText == null ? "" : searchText.trim().toLowerCase(Locale.ROOT);
        for (SRERole role : TMMRoles.ROLES.values()) {
            if (role == null || !SelfSelectGate.isBaseSelectable(role)) {
                continue;
            }
            int ft = PlayerRoleWeightManager.getRoleType(role);
            if (pickerCivilianOnly && ft != 1) {
                continue;
            }
            if (!pickerCivilianOnly && pickerFactionFilter != 0 && ft != pickerFactionFilter) {
                continue;
            }
            if (!q.isEmpty()) {
                String name = role.getName().getString();
                if (!name.toLowerCase(Locale.ROOT).contains(q)
                        && !role.identifier().toString().toLowerCase(Locale.ROOT).contains(q)
                        && !PinYinUtils.contains(q, name)) {
                    continue;
                }
            }
            filteredRoles.add(role);
        }
        // 本站专属特殊职业自动置顶标金，其次按可用状态与名称排序
        filteredRoles.sort(Comparator
                .comparing((SRERole r) -> r.identifier() != null && contextSpecialRoleIds.contains(r.identifier())).reversed()
                .thenComparing(r -> SREDisableManager.isRoleDisabled(r) || isClaimedByOther(r) || isPlayerCountGated(r))
                .thenComparing(r -> r.getName().getString()));
        roleScroll = 0.0F;
        roleScrollTarget = 0.0F;
    }

    // ==================== 客户端数据读取辅助 ====================

    @Nullable
    private static BackpackState localBackpack() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) {
            return null;
        }
        return ClientPlayerDataCache.backpack(mc.player.getUUID());
    }

    private static int countOf(PassKind kind) {
        BackpackState bp = localBackpack();
        if (bp == null) {
            return 0;
        }
        return kind.type == null ? bp.selfSelectCards : bp.cards.getOrDefault(kind.type, 0);
    }

    public static void invalidatePeek() {
        if (peek != null) peek.release(Minecraft.getInstance());
        peek = null;
        bakedMask = -1;
    }

    private boolean drawPeek(GuiGraphics g, int center, int y) {
        if (bakedMask != ownedMask) {
            invalidatePeek();
            bakedMask = ownedMask;
            peek = CinemaUiBridge.bakeSkija("vote/card_peek", 88, 36, 2, canvas -> {
                var resources = Minecraft.getInstance().getResourceManager();
                for (int i = 0; i < KINDS.length; i++) {
                    int u = i - 2;
                    boolean owned = (ownedMask & (1 << i)) != 0;
                    float alpha = owned ? 0.94F : 0.40F;
                    var id = VintageTrainTicketTheme.getFactionCardTexture(KINDS[i].key);
                    try (var input = resources.open(id);
                         var image = io.github.humbleui.skija.Image.makeFromEncoded(input.readAllBytes());
                         var paint = new io.github.humbleui.skija.Paint().setAntiAlias(true)) {
                        canvas.save();
                        canvas.translate(44 + u * 13.5F, 18 + Math.abs(u) * 2 - (owned ? 3 : 0));
                        canvas.rotate(u * 6.5F);
                        canvas.drawRRect(io.github.humbleui.types.RRect.makeLTRB(-11, -11, 11, 11, 2),
                                paint.setColor(SRETheme.withAlpha(KINDS[i].accentColor, 0.88F * alpha)));
                        canvas.drawRRect(io.github.humbleui.types.RRect.makeLTRB(-10, -10, 10, 10, 1),
                                paint.setColor(SRETheme.withAlpha(0xFF17121A, 0.96F * alpha)));
                        canvas.drawImageRect(image, io.github.humbleui.types.Rect.makeLTRB(-9, -9, 9, 9),
                                paint.setColor(SRETheme.withAlpha(0xFFFFFFFF, alpha)));
                        canvas.restore();
                    } catch (java.io.IOException error) {
                        throw new java.io.UncheckedIOException(error);
                    }
                }
            });
        }
        if (peek == null) return false;
        peek.draw(g, center - 44, y - 15, 88, 36, -1);
        return true;
    }

    private static int cooldownOf(PassKind kind) {
        BackpackState bp = localBackpack();
        if (bp == null || kind.type == null) {
            return 0;
        }
        return Math.max(0, bp.cooldownRounds(kind.type));
    }

    private static int dailyUsedOf(PassKind kind) {
        BackpackState bp = localBackpack();
        if (bp == null || !LocalDate.now().toString().equals(bp.dailyUsageDay)) {
            return 0;
        }
        return kind.type == null ? Math.max(0, bp.dailySelfSelectUses)
                : Math.max(0, bp.dailyCardUses.getOrDefault(kind.type, 0));
    }

    private static int dailyCapOf(PassKind kind) {
        BackpackState bp = localBackpack();
        if (bp != null) {
            return kind.type == null
                    ? io.wifi.starrailexpress.backpack.DailyCardUsage.getEffectiveSelfSelectLimit(bp)
                    : io.wifi.starrailexpress.backpack.DailyCardUsage.getEffectiveFactionLimit(bp, kind.type);
        }
        SREConfig cfg = SREConfig.HANDLER.instance();
        if (cfg == null || !cfg.enableDailyCardLimit) {
            return -1;
        }
        int cap = kind.type == null ? cfg.dailySelfSelectCardLimit : cfg.dailyFactionCardLimit;
        return cap <= 0 ? -1 : cap;
    }

    private static int onlinePlayerCount() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getConnection() == null) {
            return 0;
        }
        return mc.getConnection().getOnlinePlayers().size();
    }

    private static boolean isRoundLocked() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) {
            return false;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(mc.level);
        if (game == null) {
            return false;
        }
        return game.getGameStatus() == SREGameWorldComponent.GameStatus.STARTING
                || game.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE;
    }

    private static boolean isClaimedByOther(SRERole role) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || role == null) {
            return false;
        }
        try {
            return Harpymodloader.isRoleOverflow(role, mc.player.getUUID());
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isPlayerCountGated(SRERole role) {
        int online = onlinePlayerCount();
        if (online <= 0 || role == null) {
            return false;
        }
        int min = SelfSelectGate.minPlayers(role);
        if (min > 0 && online < min) {
            return true;
        }
        int max = SelfSelectGate.maxPlayers(role);
        return max >= 0 && online > max;
    }

    private static String factionLabelFor(int ft) {
        return switch (ft) {
            case 4 -> "杀手阵营";
            case 1 -> "平民阵营";
            case 2 -> "中立阵营";
            case 3 -> "杀手中立";
            case 5 -> "警长阵营";
            default -> "特殊职业";
        };
    }

    private static void sendCommand(String cmd) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null && mc.player.connection != null) {
            mc.player.connection.sendCommand(cmd.startsWith("/") ? cmd.substring(1) : cmd);
        }
    }

    private static void playSound(net.minecraft.sounds.SoundEvent sound, float pitch, float volume) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && sound != null) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
        }
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
