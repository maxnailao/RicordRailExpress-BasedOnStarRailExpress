package io.wifi.starrailexpress.client.gui.screen;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.client.model.GeneralModel;
import io.wifi.starrailexpress.cca.CS2InventoryComponent;
import io.wifi.starrailexpress.client.sticker.StickerView;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import io.wifi.starrailexpress.client.gui.widget.SreButton;
import io.wifi.starrailexpress.client.gui.widget.SreSlider;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.client.ui.UiText;
import io.wifi.starrailexpress.content.sticker.StickerCatalog;
import io.wifi.starrailexpress.content.sticker.StickerHelper;
import io.wifi.starrailexpress.content.sticker.StickerPlacement;
import io.wifi.starrailexpress.network.StickerSaveC2SPayload;
import io.wifi.starrailexpress.network.SkinStickerC2SPayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Collection;
import java.util.function.Consumer;
import java.util.List;

/**
 * 贴纸工作台：给刀 / 手枪 / 球棒贴贴纸、调位置、调大小、调旋转。
 *
 * <h2>交互</h2>
 * <ul>
 * <li>左侧是道具实时预览（<b>带当前皮肤</b>）与 3 个贴纸槽位；</li>
 * <li>右侧是贴纸库，点一下把贴纸贴到当前槽位；</li>
 * <li>预览里左键拖动贴纸改位置、滚轮缩放、右键移除；下方滑杆调大小 / 旋转；</li>
 * <li>「应用」把结果发给服务端（服务端校验后写物品组件），「清空」清掉全部贴纸。</li>
 * </ul>
 *
 * <p>
 * 预览使用携带临时贴纸的物品副本，
 * 只有点「应用」才会发包，拖来拖去不会刷网络。
 *
 * <p>
 * 视觉全部走 {@link SRETheme} / {@link UiSurface} / {@link UiText} 的黄铜 HUD 主题，
 * 按钮复用 {@link SreButton}（会被模组统一改成扁平黄铜按钮），滑杆为 {@link SreSlider}。
 */
@Environment(EnvType.CLIENT)
public class StickerEditorScreen extends Screen {

    private static final int MAX = StickerPlacement.MAX_PER_ITEM;

    /** 正在编辑的武器（背包里的真实 stack，预览渲染与它做身份比较）。 */
    private final ItemStack stack;
    /** 编辑的是不是副手。 */
    private final boolean offhand;
    /** 关闭后返回的界面（null = 直接回到游戏）。 */
    @Nullable
    private final Screen parent;

    /** 3 个贴纸槽位（null = 空）。 */
    private final StickerPlacement[] slots = new StickerPlacement[MAX];
    private int selectedSlot = 0;
    private int paletteIndex = 0;

    // 布局（init 里按屏幕尺寸算，render / 命中检测共用）
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private int contentX;
    private int contentY;
    private int contentW;
    private int contentH;
    private int previewX;
    private int previewY;
    private int previewSize;
    private int itemOriginX;
    private int itemOriginY;
    private int itemScreenSize;
    private int activeTabX, activeTabWidth;
    private final StickerView view3d = new StickerView();
    private boolean orbiting;
    private boolean flipped;
    private boolean showBack;
    private static final int FLIP_WIDTH = 36;
    private int slotsX;
    private int slotsY;
    private int slotW;
    private int slotH;
    private int paletteX;
    private int rightW;
    private int paletteY;
    private int paletteCell;
    private int paletteGap;
    private int paletteCols;
    private int paletteViewHeight;
    private int paletteScroll;
    private int paletteMaxScroll;
    private int hintY;

    private SreSlider sizeSlider;
    private SreSlider rotationSlider;
    private boolean syncingSliders;
    private boolean dragging;
    private float dragOffsetX;
    private float dragOffsetY;

    public StickerEditorScreen(ItemStack stack, boolean offhand, @Nullable Screen parent) {
        super(Component.translatable("screen.sre.stickers.title"));
        this.stack = stack;
        this.offhand = offhand;
        this.parent = parent;
        List<StickerPlacement> existing = StickerHelper.get(stack).stream()
                .filter(p -> unlocked(p.id())).toList();
        paletteIndex = -1;
        for (int i = 0; i < StickerCatalog.size(); i++) {
            if (unlocked(StickerCatalog.all().get(i).id())) {
                paletteIndex = i;
                break;
            }
        }
        for (int i = 0; i < MAX && i < existing.size(); i++) {
            StickerPlacement placement = existing.get(i);
            // 旧数据 / 手改 NBT 可能让贴纸越出道具范围，进界面前先按旋转后的半宽夹回可见区域
            slots[i] = placement.surface() != null ? placement : new StickerPlacement(placement.id(),
                    clampCenterX(placement.x(), placement),
                    clampCenterY(placement.y(), placement),
                    placement.size(), placement.rotation());
        }
        if (slots[0] != null) {
            paletteIndex = indexOf(slots[0].id());
        }
    }

    private Runnable closePanel;
    private String skinId;
    private Component skinLabel;
    private Consumer<String> selectEquipped;
    private Collection<StickerEditorScreen> drafts;
    private List<StickerPlacement> initialLayout;
    private static final List<String> TAB_TYPES = List.of("knife", "revolver", "bat");

    public static StickerEditorScreen forSkin(ItemStack preview, String id, String name) {
        StickerEditorScreen editor = new StickerEditorScreen(preview, false, null);
        editor.initialLayout = editor.compact();
        editor.skinId = id;
        editor.skinLabel = Component.literal(name);
        return editor;
    }

    /** Use screen coordinates so item previews, scissoring and mouse input share the same bounds. */
    public void initPanel(Minecraft client, int x, int y, int w, int h, Runnable close,
            Consumer<String> selectEquipped, Collection<StickerEditorScreen> drafts) {
        this.selectEquipped = selectEquipped;
        this.drafts = drafts;
        closePanel = close;
        panelX = x;
        panelY = y;
        panelW = w;
        panelH = h;
        clearWidgets();
        setFocused(null);
        setDragging(false);
        orbiting = false;
        dragging = false;
        init(client, client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight());
    }

    private static int indexOf(String stickerId) {
        List<StickerCatalog.Sticker> all = StickerCatalog.all();
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).id().equals(stickerId)) {
                return i;
            }
        }
        return 0;
    }

    @Override
    protected void init() {
        super.init();
        if (width <= 0 || height <= 0) {
            return;
        }
        boolean embedded = closePanel != null;
        int pad = embedded ? 5 : 10;
        int headerH = embedded ? 21 : 28;
        int footerH = embedded ? 28 : 32;
        if (!embedded) {
            panelW = Math.min(width - 12, 720);
            panelH = Math.min(height - 12, 440);
            panelX = (width - panelW) / 2;
            panelY = (height - panelH) / 2;
        }
        contentX = panelX + pad;
        contentY = panelY + headerH;
        contentW = panelW - pad * 2;
        contentH = panelH - headerH - footerH;

        // ---- 左栏：预览 + 槽位 ----
        int gap = embedded ? 5 : 10;
        int leftW = Math.round(contentW * 0.44F);
        int minRight = Math.min(190, Math.max(120, contentW / 2));
        leftW = Math.min(leftW, contentW - minRight - gap);
        leftW = Math.max(leftW, Math.min(contentW / 2, 200));
        int maxLeft = Math.max(70, contentW - 96 - gap);
        leftW = Math.max(70, Math.min(leftW, maxLeft));
        int rightW = Math.max(60, contentW - leftW - gap);
        int rightX = contentX + leftW + gap;
        this.rightW = rightW;

        int slotRowH = 34;
        int previewAreaH = Math.max(56, contentH - slotRowH - 10);
        previewSize = Math.max(56, Math.min(leftW, previewAreaH));
        previewX = contentX + Math.max(0, (leftW - previewSize) / 2);
        previewY = contentY + Math.max(0, (previewAreaH - previewSize) / 2);
        itemScreenSize = Math.max(8, Math.round(previewSize * 0.78F));
        itemOriginX = previewX + previewSize / 2 - itemScreenSize / 2;
        itemOriginY = previewY + previewSize / 2 - itemScreenSize / 2;

        slotsX = contentX;
        slotsY = contentY + previewAreaH + 6;
        slotH = 22;
        slotW = Math.max(20, (leftW - 6 * (MAX - 1)) / MAX);

        // ---- 右栏：贴纸库 + 两个滑杆 ----
        if (stack.isEmpty()) {
            rightX = contentX;
            this.rightW = rightW = contentW;
            paletteIndex = -1;
        }
        paletteX = rightX;
        paletteY = contentY + 16;
        paletteGap = embedded ? 3 : 6;
        // 提示 / 滑杆固定在右栏底部；贴纸库占上方剩余空间，放不下时用滚轮滚动
        hintY = contentY + contentH - 12;
        int rotationSliderY = hintY - 20;
        int sizeSliderY = rotationSliderY - 20;
        int cellTarget = embedded ? 25 : 34;
        int count = Math.max(1, StickerCatalog.size());
        paletteCols = Math.max(1, Math.min(count, (rightW + paletteGap) / (cellTarget + paletteGap)));
        int rows = (count + paletteCols - 1) / paletteCols;
        int cellByWidth = (rightW - paletteGap * (paletteCols - 1)) / Math.max(1, paletteCols);
        paletteCell = Math.max(18, Math.min(embedded ? 29 : 36, cellByWidth));
        int gridHeight = rows * paletteCell + (rows - 1) * paletteGap;
        paletteViewHeight = Math.max(20, (stack.isEmpty() ? panelY + panelH - 8 : sizeSliderY - (embedded ? 3 : 12)) - paletteY);
        paletteMaxScroll = Math.max(0, gridHeight - paletteViewHeight);
        paletteScroll = Mth.clamp(paletteScroll, 0, paletteMaxScroll);

        if (stack.isEmpty()) return;

        if (selectEquipped != null) {
            int tabWidth = (contentW - FLIP_WIDTH - 9) / TAB_TYPES.size();
            String active = skinId.substring(0, skinId.indexOf('/'));
            if ("gun".equals(active)) active = "revolver";
            for (int i = 0; i < TAB_TYPES.size(); i++) {
                String type = TAB_TYPES.get(i);
                int x = contentX + i * (tabWidth + 3);
                Component label = Component.translatable("screen.sre.stickers.tab." + type);
                addRenderableWidget(SreButton.create(label, button -> selectEquipped.accept(type))
                        .bounds(x, panelY + (headerH - 16) / 2, tabWidth, 16).build());
                if (type.equals(active)) activeTabX = x;
            }
            activeTabWidth = tabWidth;
        }
        addRenderableWidget(SreButton.create(Component.translatable("screen.sre.stickers.flip"), button -> {
            if (view3d.active()) {
                view3d.rotate(Mth.PI, 0);
                return;
            }
            flipped = !flipped;
            showBack = !showBack;
            dragging = false;
        }).bounds(panelX + panelW - pad - FLIP_WIDTH, panelY + (headerH - 16) / 2, FLIP_WIDTH, 16).build());

        sizeSlider = new SreSlider(rightX, sizeSliderY, rightW, 18,
                StickerPlacement.MIN_SIZE, StickerPlacement.MAX_SIZE, 0.32F,
                Component.translatable("screen.sre.stickers.size"),
                value -> Math.round(value * 100.0F) + "%",
                this::onSizeChanged);
        rotationSlider = new SreSlider(rightX, rotationSliderY, rightW, 18, -180.0F, 180.0F, 0.0F,
                Component.translatable("screen.sre.stickers.rotation"),
                value -> Math.round(value) + "°",
                this::onRotationChanged);
        addRenderableWidget(sizeSlider);
        addRenderableWidget(rotationSlider);

        // ---- 底部按钮 ----
        int footerY = panelY + panelH - footerH + (embedded ? 3 : 7);
        int buttonH = 20;
        int closeW = embedded ? Math.clamp((contentW - 78) / 2, 34, 52) : 58;
        int applyW = embedded ? Math.min(70, contentW - 2 * closeW - 16) : 80;
        int clearW = closeW;
        int closeX = panelX + panelW - pad - closeW;
        int applyX = closeX - applyW - 8;
        int clearX = applyX - clearW - 8;
        addRenderableWidget(SreButton.create(Component.translatable(drafts == null
                ? "screen.sre.stickers.apply" : "screen.sre.stickers.apply_all"),
                button -> applyAndClose()).bounds(applyX, footerY, applyW, buttonH).build());
        addRenderableWidget(SreButton.create(Component.translatable("screen.sre.stickers.clear"),
                button -> clearAll()).bounds(clearX, footerY, clearW, buttonH).build());
        addRenderableWidget(SreButton.create(Component.translatable("screen.sre.stickers.close"),
                button -> onClose()).bounds(closeX, footerY, closeW, buttonH).build());

        scrollPaletteTo(paletteIndex);
        syncSliders();
    }

    // ══════════════════════════════════════════════════════════════════
    // 数据操作
    // ══════════════════════════════════════════════════════════════════

    @Nullable
    private StickerPlacement current() {
        return selectedSlot >= 0 && selectedSlot < MAX ? slots[selectedSlot] : null;
    }

    private int filledSlots() {
        int count = 0;
        for (StickerPlacement placement : slots) {
            if (placement != null) {
                count++;
            }
        }
        return count;
    }

    /** 把各槽位压成紧凑列表（跳过空槽），用于预览与保存。 */
    private List<StickerPlacement> compact() {
        List<StickerPlacement> list = new ArrayList<>(MAX);
        for (StickerPlacement placement : slots) {
            if (placement != null) {
                list.add(placement);
            }
        }
        return list;
    }

    private void syncSliders() {
        if (sizeSlider == null || rotationSlider == null) {
            return;
        }
        StickerPlacement current = current();
        syncingSliders = true;
        sizeSlider.setEnabledState(current != null);
        rotationSlider.setEnabledState(current != null);
        if (current != null) {
            sizeSlider.setValueSilently(current.size());
            rotationSlider.setValueSilently(current.rotation());
        }
        syncingSliders = false;
    }

    /** 选中某个槽位后，让右侧贴纸库的高亮跟着它走，并把它滚进可见区域。 */
    private void syncPaletteToSelection() {
        StickerPlacement current = current();
        if (current != null) {
            paletteIndex = indexOf(current.id());
            scrollPaletteTo(paletteIndex);
        }
    }

    /** 把贴纸库滚动到第 index 张可见（放不下时才有实际效果）。 */
    private void scrollPaletteTo(int index) {
        if (paletteMaxScroll <= 0 || paletteCols <= 0) {
            return;
        }
        int row = Math.max(0, index) / paletteCols;
        int rowTop = row * (paletteCell + paletteGap);
        int rowBottom = rowTop + paletteCell;
        if (rowTop < paletteScroll) {
            paletteScroll = rowTop;
        } else if (rowBottom > paletteScroll + paletteViewHeight) {
            paletteScroll = rowBottom - paletteViewHeight;
        }
        paletteScroll = Mth.clamp(paletteScroll, 0, paletteMaxScroll);
    }

    private void onSizeChanged(float size) {
        if (syncingSliders) {
            return;
        }
        StickerPlacement current = current();
        if (current == null) {
            return;
        }
        if (current.surface() != null) {
            slots[selectedSlot] = new StickerPlacement(current.id(), current.x(), current.y(), size,
                    current.rotation(), current.surface()).clamped();
            return;
        }
        StickerPlacement next = new StickerPlacement(current.id(), current.x(), current.y(),
                Mth.clamp(size, StickerPlacement.MIN_SIZE, StickerPlacement.MAX_SIZE), current.rotation());
        slots[selectedSlot] = new StickerPlacement(next.id(), clampCenterX(next.x(), next),
                clampCenterY(next.y(), next), next.size(), next.rotation());
    }

    private void onRotationChanged(float rotation) {
        if (syncingSliders) {
            return;
        }
        StickerPlacement current = current();
        if (current == null) {
            return;
        }
        if (current.surface() != null) {
            slots[selectedSlot] = new StickerPlacement(current.id(), current.x(), current.y(), current.size(),
                    rotation, current.surface()).clamped();
            return;
        }
        StickerPlacement next = new StickerPlacement(current.id(), current.x(), current.y(), current.size(),
                StickerPlacement.normalizeRotation(rotation));
        slots[selectedSlot] = new StickerPlacement(next.id(), clampCenterX(next.x(), next),
                clampCenterY(next.y(), next), next.size(), next.rotation());
    }

    private static boolean unlocked(String id) {
        var player = Minecraft.getInstance().player;
        return player != null && CS2InventoryComponent.KEY.get(player).hasSticker(id);
    }

    private void pickPalette(int index) {
        if (index < 0 || index >= StickerCatalog.size()) {
            return;
        }
        String id = StickerCatalog.all().get(index).id();
        if (!unlocked(id)) return;
        paletteIndex = index;
        scrollPaletteTo(index);
        StickerPlacement current = slots[selectedSlot];
        if (current == null) {
            var template = new StickerPlacement(id, 0.5F, 0.5F, view3d.active() ? 0.14F : 0.32F, 0);
            slots[selectedSlot] = view3d.active() ? view3d.centerPlacement(template) : template;
        } else {
            slots[selectedSlot] = new StickerPlacement(id, current.x(), current.y(), current.size(),
                    current.rotation(), current.surface());
        }
        syncSliders();
        playClick();
    }

    private void clearAll() {
        java.util.Arrays.fill(slots, null);
        selectedSlot = 0;
        syncSliders();
        playClick();
    }

    private void applyAndClose() {
        Minecraft minecraft = Minecraft.getInstance();
        if (!ClientPlayNetworking.canSend(skinId == null ? StickerSaveC2SPayload.ID : SkinStickerC2SPayload.ID)) {
            // 客户端比服务端新（服务器还是旧 jar）时不要崩：提示并保留界面
            if (minecraft.player != null) {
                minecraft.player.displayClientMessage(
                        Component.translatable("screen.sre.stickers.server_unsupported"), false);
            }
            return;
        }
        if (minecraft.player == null) return;
        var inventory = CS2InventoryComponent.KEY.get(minecraft.player);
        if (!inventory.ownsStickers(compact()) || (drafts != null
                && drafts.stream().anyMatch(d -> !inventory.ownsStickers(d.compact())))) {
            minecraft.player.displayClientMessage(Component.translatable("screen.sre.stickers.locked"), true);
            return;
        }
        if (drafts != null) {
            for (var draft : drafts) {
                var layout = draft.compact();
                if (!layout.equals(draft.initialLayout)) {
                    ClientPlayNetworking.send(new SkinStickerC2SPayload(draft.skinId, layout));
                }
            }
        } else if (skinId != null) {
            ClientPlayNetworking.send(new SkinStickerC2SPayload(skinId, compact()));
        } else {
            ClientPlayNetworking.send(new StickerSaveC2SPayload(offhand,
                    net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),
                    compact()));
        }
        if (minecraft.player != null) {
            minecraft.player.displayClientMessage(Component.translatable("screen.sre.stickers.saved"), true);
        }
        onClose();
    }

    private void playClick() {
        Minecraft.getInstance().getSoundManager()
                .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    // ══════════════════════════════════════════════════════════════════
    // 输入
    // ══════════════════════════════════════════════════════════════════

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (stack.isEmpty()) return false;
        if (view3d.active() && button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE && inPreview(mouseX, mouseY)) {
            orbiting = true;
            dragging = false;
            return true;
        }
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button == 0) {
            if (inPreview(mouseX, mouseY)) {
                int hit = hitSticker(mouseX, mouseY);
                if (hit >= 0) {
                    selectedSlot = hit;
                    syncPaletteToSelection();
                    syncSliders();
                    beginDrag(mouseX, mouseY);
                    playClick();
                    return true;
                }
                StickerPlacement current = current();
                if (current == null && (paletteIndex < 0 || paletteIndex >= StickerCatalog.size()
                        || !unlocked(StickerCatalog.all().get(paletteIndex).id()))) return true;
                if (view3d.active()) {
                    if (current == null) {
                        if (StickerCatalog.size() == 0) return true;
                        String id = StickerCatalog.all().get(Mth.clamp(paletteIndex, 0, StickerCatalog.size() - 1)).id();
                        current = new StickerPlacement(id, 0.5F, 0.5F, 0.14F, 0);
                    }
                    var hitPoint = view3d.pick(mouseX, mouseY, current);
                    if (hitPoint != null) {
                        slots[selectedSlot] = hitPoint;
                        syncSliders();
                        beginDrag(mouseX, mouseY);
                        playClick();
                    }
                    return true;
                }
                if (current != null) {
                    // 点空白处：把当前贴纸挪到点击位置（顺手开始拖拽）
                    float x = clampCenterX(toItemX(mouseX), current);
                    float y = clampCenterY(toItemY(mouseY), current);
                    slots[selectedSlot] = new StickerPlacement(current.id(), x, y, current.size(),
                            current.rotation());
                    beginDrag(mouseX, mouseY);
                    return true;
                }
                // 空槽位 + 点道具：直接把贴纸库当前选中的贴纸贴到点击处
                if (StickerCatalog.size() > 0) {
                    int index = Mth.clamp(paletteIndex, 0, StickerCatalog.size() - 1);
                    String id = StickerCatalog.all().get(index).id();
                    StickerPlacement created = new StickerPlacement(id, 0.5F, 0.5F, 0.32F, 0.0F);
                    slots[selectedSlot] = new StickerPlacement(id,
                            clampCenterX(toItemX(mouseX), created),
                            clampCenterY(toItemY(mouseY), created),
                            created.size(), created.rotation());
                    beginDrag(mouseX, mouseY);
                    syncSliders();
                    playClick();
                }
                return true;
            }
            for (int i = 0; i < MAX; i++) {
                if (inSlot(mouseX, mouseY, i)) {
                    selectedSlot = i;
                    syncPaletteToSelection();
                    syncSliders();
                    playClick();
                    return true;
                }
            }
            int cell = paletteCellAt(mouseX, mouseY);
            if (cell >= 0) {
                pickPalette(cell);
                return true;
            }
        } else if (button == 1) {
            if (inPreview(mouseX, mouseY)) {
                int hit = hitSticker(mouseX, mouseY);
                if (hit >= 0) {
                    slots[hit] = null;
                    selectedSlot = hit;
                    syncSliders();
                    playClick();
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        StickerPlacement current = current();
        if (orbiting && button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE && view3d.active()) {
            float speed = Mth.PI / previewSize;
            view3d.rotate((float) dragX * speed, (float) dragY * speed);
            return true;
        }
        if (dragging && button == 0 && current != null) {
            if (view3d.active()) {
                var next = view3d.pick(mouseX + dragOffsetX, mouseY + dragOffsetY, current);
                if (next != null) slots[selectedSlot] = next;
                return true;
            }
            float x = clampCenterX(toItemX(mouseX) + dragOffsetX, current);
            float y = clampCenterY(toItemY(mouseY) + dragOffsetY, current);
            slots[selectedSlot] = new StickerPlacement(current.id(), x, y, current.size(), current.rotation());
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE && orbiting) {
            orbiting = false;
            return true;
        }
        dragging = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        StickerPlacement current = current();
        if (inPreview(mouseX, mouseY) && current != null && scrollY != 0.0D) {
            float size = Mth.clamp(current.size() + (float) Math.signum(scrollY) * 0.02F,
                    StickerPlacement.MIN_SIZE, StickerPlacement.MAX_SIZE);
            onSizeChanged(size);
            syncSliders();
            return true;
        }
        // 贴纸库放不下时滚轮滚动（每次一格，带一点余量好让人看清边界）
        if (inPaletteView(mouseX, mouseY) && paletteMaxScroll > 0 && scrollY != 0.0D) {
            int step = paletteCell + paletteGap;
            paletteScroll = Mth.clamp(paletteScroll - (int) Math.signum(scrollY) * step, 0, paletteMaxScroll);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_DELETE) {
            if (current() != null) {
                slots[selectedSlot] = null;
                syncSliders();
                playClick();
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void beginDrag(double mouseX, double mouseY) {
        StickerPlacement current = current();
        dragging = current != null;
        if (current != null) {
            if (view3d.active()) {
                Vector3f center = view3d.project(current, 0, 0);
                dragOffsetX = center.x - (float) mouseX;
                dragOffsetY = center.y - (float) mouseY;
                return;
            }
            dragOffsetX = current.x() - toItemX(mouseX);
            dragOffsetY = current.y() - toItemY(mouseY);
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 命中检测 / 坐标换算
    // ══════════════════════════════════════════════════════════════════

    private boolean inPreview(double mouseX, double mouseY) {
        return inRect(mouseX, mouseY, previewX, previewY, previewSize, previewSize);
    }

    private boolean inSlot(double mouseX, double mouseY, int index) {
        return inRect(mouseX, mouseY, slotsX + index * (slotW + 6), slotsY, slotW, slotH);
    }

    private boolean inPaletteView(double mouseX, double mouseY) {
        return inRect(mouseX, mouseY, paletteX, paletteY, rightW, paletteViewHeight);
    }

    private int paletteCellAt(double mouseX, double mouseY) {
        if (!inPaletteView(mouseX, mouseY)) {
            return -1;
        }
        for (int i = 0; i < StickerCatalog.size(); i++) {
            int col = i % paletteCols;
            int row = i / paletteCols;
            int x = paletteX + col * (paletteCell + paletteGap);
            int y = paletteY - paletteScroll + row * (paletteCell + paletteGap);
            if (inRect(mouseX, mouseY, x, y, paletteCell, paletteCell)) {
                return i;
            }
        }
        return -1;
    }

    private static boolean inRect(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    /** 贴纸中心在屏幕上的位置。 */
    private float stickerScreenX(StickerPlacement placement) {
        return itemOriginX + (showBack ? 1.0F - placement.x() : placement.x()) * itemScreenSize;
    }

    private float stickerScreenY(StickerPlacement placement) {
        return itemOriginY + (1.0F - placement.y()) * itemScreenSize;
    }

    private float toItemX(double mouseX) {
        if (itemScreenSize <= 0) {
            return 0.5F;
        }
        float x = Mth.clamp((float) ((mouseX - itemOriginX) / itemScreenSize), 0.0F, 1.0F);
        return showBack ? 1.0F - x : x;
    }

    private float toItemY(double mouseY) {
        if (itemScreenSize <= 0) {
            return 0.5F;
        }
        return Mth.clamp(1.0F - (float) ((mouseY - itemOriginY) / itemScreenSize), 0.0F, 1.0F);
    }

    private float clampCenterX(float x, StickerPlacement placement) {
        float margin = stickerMargin(placement);
        return Mth.clamp(x, margin, 1.0F - margin);
    }

    private float clampCenterY(float y, StickerPlacement placement) {
        float margin = stickerMargin(placement);
        return Mth.clamp(y, margin, 1.0F - margin);
    }

    /** 贴纸旋转后的半宽（按旋转矩形在轴上的投影算），用于把贴纸限制在道具范围内。 */
    private static float stickerMargin(StickerPlacement placement) {
        float radians = placement.rotation() * Mth.DEG_TO_RAD;
        float extent = Math.abs(Mth.cos(radians)) + Math.abs(Mth.sin(radians));
        return Math.min(0.49F, placement.size() * 0.5F * extent);
    }

    private int hitSticker(double mouseX, double mouseY) {
        for (int i = MAX - 1; i >= 0; i--) {
            StickerPlacement placement = slots[i];
            if (placement == null) {
                continue;
            }
            if (view3d.active()) {
                if (view3d.contains(placement, mouseX, mouseY)) return i;
                continue;
            }
            float centerX = stickerScreenX(placement);
            float centerY = stickerScreenY(placement);
            float half = placement.size() * 0.5F * itemScreenSize;
            float radians = placement.rotation() * Mth.DEG_TO_RAD;
            float cos = Mth.cos(radians);
            float sin = Mth.sin(radians);
            float dx = ((float) mouseX - centerX) * (showBack ? -1 : 1);
            float dy = -((float) mouseY - centerY);
            float localX = dx * cos + dy * sin;
            float localY = -dx * sin + dy * cos;
            if (Math.abs(localX) <= half && Math.abs(localY) <= half) {
                return i;
            }
        }
        return -1;
    }

    // ══════════════════════════════════════════════════════════════════
    // 渲染
    // ══════════════════════════════════════════════════════════════════

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (closePanel == null) UiSurface.backdrop(graphics, width, height);
        UiSurface.panel(graphics, panelX, panelY, panelW, panelH);
        // 标题条下方一条极淡的黄铜压边，把标题和内容分开
        graphics.fill(contentX, contentY - 1, panelX + panelW - 10, contentY,
                SRETheme.withAlpha(SRETheme.BRASS, 0x33));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);

        if (stack.isEmpty()) {
            Component hint = Component.translatable("sre.command.stickers.need_item");
            UiText.draw(graphics, font, Component.literal(io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics
                    .clip(font, hint.getString(), contentW)), contentX, panelY + 6, SRETheme.TITLE);
            if (mouseY < contentY && inRect(mouseX, mouseY, panelX, panelY, panelW, panelH)
                    && font.width(hint) > contentW) {
                graphics.renderTooltip(font, hint, mouseX, mouseY);
            }
            renderPalette(graphics, mouseX, mouseY);
            renderTooltips(graphics, mouseX, mouseY);
            return;
        }
        if (selectEquipped != null) {
            graphics.fill(activeTabX, contentY - 3, activeTabX + activeTabWidth, contentY - 1, SRETheme.BRASS_BRIGHT);
        } else {
            renderTitle(graphics);
        }
        renderPreview(graphics);
        renderSlots(graphics, mouseX, mouseY);
        renderPalette(graphics, mouseX, mouseY);
        renderHints(graphics, mouseX, mouseY);
    }

    private void renderTitle(GuiGraphics graphics) {
        Component titleText = Component.translatable("screen.sre.stickers.title")
                .withStyle(ChatFormatting.BOLD);
        UiText.draw(graphics, font, titleText, contentX, panelY + (closePanel == null ? 10 : 6), SRETheme.TITLE);
        Component subtitle = Component.translatable("screen.sre.stickers.subtitle",
                skinLabel == null ? stack.getHoverName() : skinLabel, filledSlots(), MAX);
        int subtitleWidth = Math.max(20, panelW - 20 - font.width(titleText) - 12 - FLIP_WIDTH);
        UiText.drawRight(graphics, font,
                Component.literal(io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics
                        .clip(font, subtitle.getString(), subtitleWidth)),
                panelX + panelW - 10 - FLIP_WIDTH, panelY + (closePanel == null ? 10 : 6), SRETheme.MUTED);

    }

    private void renderHints(GuiGraphics graphics, int mouseX, int mouseY) {
        String hint = paletteIndex < 0 && !view3d.active() ? "screen.sre.stickers.locked"
                : view3d.active() ? "screen.sre.stickers.hint.3d" : "screen.sre.stickers.hint.drag";
        if (closePanel != null) {
            UiText.draw(graphics, font, Component.literal(io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics
                    .clip(font, Component.translatable(hint).getString(), contentW)),
                    contentX, hintY, SRETheme.MUTED);
            renderTooltips(graphics, mouseX, mouseY);
            return;
        }
        Component countHint = Component.translatable("screen.sre.stickers.hint.count", MAX);
        int countHintWidth = font.width(countHint);
        UiText.draw(graphics, font,
                Component.literal(io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics.clip(font,
                        Component.translatable(hint).getString(),
                        Math.max(30, contentW - countHintWidth - 10))),
                contentX, hintY, SRETheme.MUTED);
        UiText.drawRight(graphics, font, countHint,
                panelX + panelW - 10, hintY, SRETheme.CARD_BORDER);

        // 页脚左侧提醒「改动要点应用」，避免拖完直接关掉以为已保存
        int noteMaxWidth = Math.max(40, contentW - 230);
        UiText.draw(graphics, font,
                Component.literal(io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics.clip(font,
                        Component.translatable("screen.sre.stickers.hint.save").getString(), noteMaxWidth)),
                contentX, panelY + panelH - 20, SRETheme.CARD_BORDER);

        renderTooltips(graphics, mouseX, mouseY);
    }

    private void renderPreview(GuiGraphics graphics) {
        UiSurface.card(graphics, previewX, previewY, previewSize, previewSize,
                SRETheme.SURFACE_BOTTOM_ALT, SRETheme.CARD_BORDER, UiSurface.RADIUS_CARD);

        // 浅格子：帮助判断贴纸在道具上的相对位置
        for (int i = 1; i <= 3; i++) {
            int gx = previewX + previewSize * i / 4;
            int gy = previewY + previewSize * i / 4;
            graphics.fill(gx, previewY + 4, gx + 1, previewY + previewSize - 4,
                    SRETheme.withAlpha(SRETheme.BRASS, 0x14));
            graphics.fill(previewX + 4, gy, previewX + previewSize - 4, gy + 1,
                    SRETheme.withAlpha(SRETheme.BRASS, 0x14));
        }

        graphics.flush();
        graphics.enableScissor(previewX, previewY, previewX + previewSize, previewY + previewSize);
        PoseStack pose = graphics.pose();
        pose.pushPose();
        try {
            renderHandFace(graphics);
            // 单独绘制编辑层，模型深度不会再遮住贴纸及控制点。
            pose.translate(0, 0, 400);
            for (StickerPlacement placement : slots) {
                if (!view3d.active() && placement != null) drawPreviewSticker(graphics, placement);
            }
            pose.translate(0, 0, 1);
            drawSelection(graphics);
            graphics.flush();
        } finally {
            pose.popPose();
            graphics.disableScissor();
        }
    }

    private void renderHandFace(GuiGraphics graphics) {
        ItemStack preview = stack.copy();
        StickerHelper.clear(preview);
        var renderer = minecraft.getItemRenderer();
        var model = renderer.getModel(preview, minecraft.level, minecraft.player, 0);
        boolean left = (minecraft.player != null && minecraft.player.getMainArm() == HumanoidArm.LEFT) ^ offhand;
        var context = left ? ItemDisplayContext.FIRST_PERSON_LEFT_HAND : ItemDisplayContext.FIRST_PERSON_RIGHT_HAND;
        PoseStack hand = new PoseStack();
        // GeneralModel 按当前物品选择皮肤对应的手持变换。
        GeneralModel.pushCurrentRenderStack(preview);
        try {
            model.getTransforms().getTransform(context).apply(left, hand);
        } finally {
            GeneralModel.popCurrentRenderStack();
        }
        // 用第一人称静止持物位置到眼睛的向量判断玩家侧，避免侧握时仅凭 Z 分量误判。
        Matrix4f transform = hand.last().pose();
        Vector3f eye = new Vector3f(left ? 0.56F : -0.56F, 0.52F, 0.72F)
                .sub(transform.m30(), transform.m31(), transform.m32());
        Vector3f normal = hand.last().normal().transform(new Vector3f(0, 0, 1));
        showBack = (normal.dot(eye) < 0) ^ flipped;
        var mesh = model instanceof GeneralModel general ? general.stickerMesh(preview, context) : null;
        view3d.update(mesh, previewX, previewY, previewSize, showBack);
        if (view3d.active()) StickerHelper.set(preview, compact());

        PoseStack pose = graphics.pose();
        pose.pushPose();
        try {
            if (view3d.active()) {
                view3d.apply(pose);
            } else {
                pose.translate(itemOriginX + itemScreenSize / 2.0F, itemOriginY + itemScreenSize / 2.0F, 150);
                pose.scale(itemScreenSize, -itemScreenSize, itemScreenSize);
                if (showBack) pose.mulPose(Axis.YP.rotationDegrees(180));
            }
            // 使用手持几何，但抵消握持角度和偏移，使编辑平面和鼠标坐标一一对应。
            if (Math.abs(transform.determinant()) > 1.0E-7F) pose.mulPose(new Matrix4f(transform).invert());
            renderer.render(preview, context, left, pose, graphics.bufferSource(),
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, model);
            graphics.flush();
        } finally {
            pose.popPose();
        }
    }

    private void drawPreviewSticker(GuiGraphics graphics, StickerPlacement placement) {
        ResourceLocation texture = StickerCatalog.texture(placement.id());
        if (texture == null) return;
        PoseStack pose = graphics.pose();
        pose.pushPose();
        try {
            pose.translate(stickerScreenX(placement), stickerScreenY(placement), 0);
            pose.mulPose(Axis.ZP.rotationDegrees(showBack ? placement.rotation() : -placement.rotation()));
            float scale = placement.size() * itemScreenSize / 64.0F;
            pose.scale(scale, scale, 1);
            graphics.blit(texture, -32, -32, 64, 64, showBack ? 64.0F : 0.0F, 0.0F,
                    showBack ? -64 : 64, 64, 64, 64);
        } finally {
            pose.popPose();
        }
    }

    private void drawSelection(GuiGraphics graphics) {
        // 选中贴纸的旋转矩形 + 四角把手
        StickerPlacement current = current();
        if (current != null) {
            if (view3d.active()) {
                if (!view3d.visible(current)) return;
                float r = current.size() / 2;
                Vector3f[] points = { view3d.project(current, -r, -r), view3d.project(current, r, -r),
                        view3d.project(current, r, r), view3d.project(current, -r, r) };
                for (int i = 0; i < points.length; i++) {
                    var a = points[i];
                    var b = points[(i + 1) % points.length];
                    drawLine(graphics, a.x, a.y, b.x, b.y, SRETheme.BRASS_BRIGHT);
                }
                return;
            }
            float centerX = stickerScreenX(current);
            float centerY = stickerScreenY(current);
            float half = current.size() * 0.5F * itemScreenSize;
            float radians = current.rotation() * Mth.DEG_TO_RAD;
            float cos = Mth.cos(radians);
            float sin = Mth.sin(radians);
            float[][] corners = new float[4][2];
            float[][] local = { { -half, -half }, { half, -half }, { half, half }, { -half, half } };
            for (int i = 0; i < 4; i++) {
                corners[i][0] = centerX + (showBack ? -1 : 1) * (cos * local[i][0] - sin * local[i][1]);
                corners[i][1] = centerY - (sin * local[i][0] + cos * local[i][1]);
            }
            int color = SRETheme.withAlpha(SRETheme.BRASS_BRIGHT, 0xD0);
            for (int i = 0; i < 4; i++) {
                int next = (i + 1) % 4;
                drawLine(graphics, corners[i][0], corners[i][1], corners[next][0], corners[next][1], color);
            }
            for (float[] corner : corners) {
                graphics.fill(Math.round(corner[0]) - 1, Math.round(corner[1]) - 1,
                        Math.round(corner[0]) + 2, Math.round(corner[1]) + 2, SRETheme.TITLE);
            }
        }
    }

    private void renderSlots(GuiGraphics graphics, int mouseX, int mouseY) {
        for (int i = 0; i < MAX; i++) {
            int x = slotsX + i * (slotW + 6);
            StickerPlacement placement = slots[i];
            boolean selected = i == selectedSlot;
            boolean hover = inSlot(mouseX, mouseY, i);
            int fill = selected ? SRETheme.SELECTED_TOP : (hover ? SRETheme.CARD_BG_HOVER : SRETheme.CARD_BG);
            int border = selected ? SRETheme.BRASS : SRETheme.BORDER;
            UiSurface.card(graphics, x, slotsY, slotW, slotH, fill, border, UiSurface.RADIUS_ROW);

            graphics.drawString(font, String.valueOf(i + 1), x + 4, slotsY + 7,
                    selected ? SRETheme.TITLE : SRETheme.MUTED, false);
            if (placement != null) {
                ResourceLocation texture = StickerCatalog.texture(placement.id());
                int iconSize = Math.max(8, Math.min(16, slotW - 18));
                int iconX = x + 12;
                int iconY = slotsY + (slotH - iconSize) / 2;
                if (texture != null) {
                    graphics.blit(texture, iconX, iconY, iconSize, iconSize, 0.0F, 0.0F, 64, 64, 64, 64);
                }
                int textX = iconX + iconSize + 3;
                int maxWidth = x + slotW - 3 - textX;
                if (maxWidth >= 14) {
                    Component name = StickerCatalog.displayName(placement.id());
                    String clipped = io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics
                            .clip(font, name.getString(), maxWidth);
                    graphics.drawString(font, clipped, textX, slotsY + 7, SRETheme.TEXT, false);
                }
            } else {
                graphics.drawString(font, Component.translatable("screen.sre.stickers.slot.empty"),
                        x + 12, slotsY + 7, SRETheme.CARD_BORDER, false);
            }
        }
    }

    private void renderPalette(GuiGraphics graphics, int mouseX, int mouseY) {
        if (selectEquipped == null) {
            UiText.draw(graphics, font, Component.translatable("screen.sre.stickers.palette")
                    .withStyle(ChatFormatting.BOLD), paletteX, contentY + 2, SRETheme.BRASS);
        } else {
            String count = filledSlots() + "/" + MAX;
            int nameWidth = rightW - font.width(count) - 6;
            String name = io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics
                    .clip(font, skinLabel.getString(), nameWidth);
            UiText.draw(graphics, font, Component.literal(name), paletteX, contentY + 2, SRETheme.BRASS);
            UiText.drawRight(graphics, font, Component.literal(count), paletteX + rightW, contentY + 2, SRETheme.MUTED);
            if (inRect(mouseX, mouseY, paletteX, contentY, rightW, 14)) {
                graphics.renderTooltip(font, skinLabel, mouseX, mouseY);
            }
        }

        int viewTop = paletteY;
        int viewBottom = paletteY + paletteViewHeight;
        graphics.enableScissor(paletteX, viewTop, paletteX + rightW, viewBottom);
        for (int i = 0; i < StickerCatalog.size(); i++) {
            StickerCatalog.Sticker sticker = StickerCatalog.all().get(i);
            int col = i % paletteCols;
            int row = i / paletteCols;
            int x = paletteX + col * (paletteCell + paletteGap);
            int y = paletteY - paletteScroll + row * (paletteCell + paletteGap);
            if (y + paletteCell <= viewTop || y >= viewBottom) {
                continue;
            }
            boolean hover = inRect(mouseX, mouseY, x, y, paletteCell, paletteCell);
            boolean locked = !unlocked(sticker.id());
            boolean chosen = !locked && paletteIndex == i;
            int fill = hover ? SRETheme.CARD_BG_HOVER : SRETheme.SURFACE_BOTTOM_ALT;
            int border = chosen ? SRETheme.BRASS : (hover ? SRETheme.GOLD_DIM : SRETheme.CARD_BORDER);
            UiSurface.card(graphics, x, y, paletteCell, paletteCell, fill, border, UiSurface.RADIUS_ROW);
            ResourceLocation texture = StickerCatalog.texture(sticker.id());
            if (texture != null) {
                int inset = Math.max(2, paletteCell / 10);
                graphics.blit(texture, x + inset, y + inset, paletteCell - inset * 2,
                        paletteCell - inset * 2, 0.0F, 0.0F, 64, 64, 64, 64);
            }
            if (locked) {
                graphics.fill(x + 1, y + 1, x + paletteCell - 1, y + paletteCell - 1, 0xA5000000);
                int lx = x + paletteCell - 11, ly = y + paletteCell - 11;
                graphics.renderOutline(lx + 1, ly, 5, 6, SRETheme.BRASS_BRIGHT);
                graphics.fill(lx, ly + 4, lx + 7, ly + 9, SRETheme.BRASS_BRIGHT);
            }
            // 当前选中的贴纸：顶部一条用贴纸自己的强调色，比统一黄铜更容易和图标对上
            if (chosen) {
                graphics.fill(x + 2, y + 2, x + paletteCell - 2, y + 4,
                        sticker.accent() | 0xFF000000);
            }
        }
        graphics.disableScissor();

        if (paletteMaxScroll > 0) {
            int trackX = paletteX + rightW - UiSurface.SCROLL_WIDTH;
            int gridHeight = paletteMaxScroll + paletteViewHeight;
            int thumbH = Math.max(18, Math.round(paletteViewHeight * (paletteViewHeight / (float) gridHeight)));
            int thumbY = viewTop + Math.round((paletteViewHeight - thumbH)
                    * (paletteScroll / (float) paletteMaxScroll));
            boolean hover = inRect(mouseX, mouseY, trackX, viewTop, UiSurface.SCROLL_WIDTH,
                    paletteViewHeight);
            UiSurface.scrollbar(graphics, trackX, viewTop, paletteViewHeight, thumbY, thumbH, hover);
        }
    }

    private void renderTooltips(GuiGraphics graphics, int mouseX, int mouseY) {
        int cell = paletteCellAt(mouseX, mouseY);
        if (cell >= 0) {
            String id = StickerCatalog.all().get(cell).id();
            var label = StickerCatalog.displayName(id).copy();
            if (!unlocked(id)) label.append(" · ").append(Component.translatable("screen.sre.stickers.locked"));
            graphics.renderTooltip(font, label, mouseX, mouseY);
            return;
        }
        for (int i = 0; i < MAX; i++) {
            StickerPlacement placement = slots[i];
            if (placement != null && inSlot(mouseX, mouseY, i)) {
                graphics.renderTooltip(font, StickerCatalog.displayName(placement.id()), mouseX, mouseY);
                return;
            }
        }
    }

    /** 画一条 1px 线（GuiGraphics 没有线段 API，这里按整数栅格逐点填充）。 */
    private static void drawLine(GuiGraphics graphics, float x1, float y1, float x2, float y2, int color) {
        int steps = Math.max(1, (int) Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1)));
        for (int i = 0; i <= steps; i++) {
            float t = i / (float) steps;
            int x = Math.round(x1 + (x2 - x1) * t);
            int y = Math.round(y1 + (y2 - y1) * t);
            graphics.fill(x, y, x + 1, y + 1, color);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        if (closePanel != null) {
            closePanel.run();
        } else if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }
}
