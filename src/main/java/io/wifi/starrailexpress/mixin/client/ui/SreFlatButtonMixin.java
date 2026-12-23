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

package io.wifi.starrailexpress.mixin.client.ui;

import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.exmo.sre.loading.PreWorldUiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.LockIconButton;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 统一 SRE 自定义 GUI 里的普通按钮外观为「扁平黄铜 HUD 卡片按钮」
 * （深炭灰底 {@code #242424} + 1px 暗铜色描边 + 明亮黄铜文字）。
 *
 * <p>
 * 未进世界的子页单独使用直角主题；其他页面维持原有的本模组按钮范围。
 */
@Mixin(AbstractButton.class)
public abstract class SreFlatButtonMixin extends AbstractWidget {

    protected SreFlatButtonMixin(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Shadow
    public abstract void renderString(GuiGraphics guiGraphics, Font font, int color);

    @Inject(method = "renderWidget(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", at = @At("HEAD"), cancellable = true)
    private void sre$renderFlatHudButton(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick,
            CallbackInfo ci) {
        Object self = this;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft != null && PreWorldUiTheme.shouldThemeWidgets(minecraft.screen)
                && (self instanceof Button || self instanceof CycleButton<?>)
                && !(self instanceof ImageButton || self instanceof SpriteIconButton || self instanceof LockIconButton)) {
            PreWorldUiTheme.controlFrame(guiGraphics, getX(), getY(), getWidth(), getHeight(),
                    active, isHovered(), isFocused(), alpha);
            int text = !active ? PreWorldUiTheme.DIM : isHoveredOrFocused() ? PreWorldUiTheme.HIGHLIGHT : PreWorldUiTheme.TEXT;
            renderString(guiGraphics, minecraft.font, SRETheme.withAlpha(text, Math.round(alpha * 255)));
            ci.cancel();
            return;
        }
        Class<?> selfClass = self.getClass();
        if (selfClass != Button.class && selfClass != CycleButton.class) {
            return;
        }
        if (minecraft == null || !sre$isCustomSreGuiScreen(minecraft.screen)) {
            return;
        }

        boolean hovered = this.active && this.isHoveredOrFocused();
        UiSurface.controlCard(guiGraphics, this.getX(), this.getY(), this.getWidth(), this.getHeight(),
                hovered ? 1.0F : 0.0F, false, this.active, SRETheme.GOLD, this.alpha);

        int textColor = !this.active ? SRETheme.MUTED
                : (hovered ? SRETheme.BRASS_BRIGHT : SRETheme.TEXT);
        this.renderString(guiGraphics, minecraft.font, SRETheme.withAlpha(textColor, Math.round(this.alpha * 255.0F)));
        ci.cancel();
    }

    @Unique
    private static boolean sre$isCustomSreGuiScreen(Screen screen) {
        if (screen == null || screen instanceof TitleScreen || screen instanceof PauseScreen) {
            return false;
        }
        String name = screen.getClass().getName();
        // 仅跳过保留原主题的界面（主标题 / Endfield 大厅圆盘 / 复古车票开箱商店仓库 / 对局背包）
        if (name.equals("net.exmo.sre.loading.StarRailExpressTitleScreen")
                || name.equals("io.wifi.starrailexpress.client.gui.screen.ingame.MenuHubScreen")
                || name.equals("io.wifi.starrailexpress.client.gui.screen.ingame.RoleCardScreen")
                || name.equals("io.wifi.starrailexpress.client.gui.screen.ingame.ShopScreen")
                || name.equals("io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen")
                || name.equals("io.wifi.starrailexpress.client.gui.screen.ingame.LimitedHandledScreen")
                || name.equals("org.agmas.noellesroles.client.screen.CS2WarehouseScreen")
                || name.equals("org.agmas.noellesroles.client.screen.CS2CaseOpeningScreen")
                || name.equals("org.agmas.noellesroles.client.screen.CS2OpenCountScreen")
                || name.equals("org.agmas.noellesroles.client.screen.CS2ShopScreen")
                || name.equals("org.agmas.noellesroles.client.screen.CS2BoxPreviewScreen")
                || name.equals("org.agmas.noellesroles.client.screen.CS2BatchOpeningScreen")
                || name.equals("org.agmas.noellesroles.client.screen.SelfSelectCardScreen")
                || name.equals("org.agmas.noellesroles.client.screen.SkinPreviewScreen")) {
            return false;
        }
        return name.startsWith("io.wifi.")
                || name.startsWith("org.agmas.")
                || name.startsWith("net.exmo.")
                || name.startsWith("pro.fazeclan.")
                || name.startsWith("io.sre.");
    }
}
