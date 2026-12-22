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

package io.wifi.starrailexpress.mixin.network;

import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerChatPacketFilterMixin {
    @Shadow public ServerPlayer player;

    // 必须在构造聊天包之前截断，否则服务器会登记客户端从未收到的签名。
    @Inject(method = "sendPlayerChatMessage", at = @At("HEAD"), cancellable = true)
    private void sre$hideDeadChatFromPelicanBelly(PlayerChatMessage message, ChatType.Bound type, CallbackInfo ci) {
        if (!PelicanManager.isStashed(player)) return;
        ServerPlayer sender = player.server.getPlayerList().getPlayer(message.link().sender());
        if (GameUtils.isPlayerSpectator(sender)) {
            ci.cancel();
        }
    }
}
