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

package io.wifi.starrailexpress.client;

import io.wifi.starrailexpress.client.gui.SecurityMonitorFeedRenderer;
import io.wifi.starrailexpress.content.block.CameraBlock;
import io.wifi.starrailexpress.content.block.SecurityMonitorBlock;
import io.wifi.starrailexpress.network.SecurityCameraExitRequestPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/**
 * 客户端本地持有的监控模式状态。
 * <p>
 * 集成服务器与房主客户端共享 JVM，客户端渲染和输入只读取本机收到的监控状态。
 */
public final class SecurityCameraClientState {
    private static boolean isInSecurityMode = false;
    private static BlockPos currentCameraPos = null;
    private static BlockPos currentMonitorPos;
    private static float currentYaw = 0.0f;
    private static int currentCameraId = -1;

    private static boolean preventShiftTillNextKeyUp = false;

    private SecurityCameraClientState() {
    }

    private static void onInputUpdate(Input input) {
        // resets input
        if (isInSecurityMode() || ReporterTerminalClient.isActive()) {
            input.down = false;
            input.up = false;
            input.left = false;
            input.right = false;
            input.forwardImpulse = 0;
            input.leftImpulse = 0;
        }
        input.shiftKeyDown = false;
        input.jumping = false;
    }

    public static void modifyInputUpdate(Input instance, LocalPlayer player) {
        // 记者终端页面同样冻结本体移动，避免退出后位置已经跑偏
        if (isInSecurityMode() || ReporterTerminalClient.isActive()) {
            onInputUpdate(instance);
            preventShiftTillNextKeyUp = true;
        } else if (preventShiftTillNextKeyUp) {
            if (!instance.shiftKeyDown) {
                preventShiftTillNextKeyUp = false;
            } else {
                instance.shiftKeyDown = false;
            }
        }
    }

    public static boolean onEarlyKeyPress(int key, int scanCode, int action, int modifiers) {
        if (!isInSecurityMode())
            return false;
        if (action != GLFW.GLFW_PRESS)
            return false;
        var options = Minecraft.getInstance().options;
        // ESC 键退出监控模式 - 发送退出请求到服务端
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player != null) {
                // 发送退出请求到服务端
                ClientPlayNetworking.send(new SecurityCameraExitRequestPayload());
            }
            return true;
        } else if (options.keyInventory.matches(key, scanCode)) {
            return true;
        }
        if (options.keyJump.matches(key, scanCode)) {
            return true;
        }
        if (options.keyShift.matches(key, scanCode)) {
            return false;
        }
        return false;
    }

    public static boolean setupCameraMod(Camera camera, BlockGetter level, Entity entity,
            boolean detached, boolean thirdPersonReverse, float partialTick) {

        if (!isInSecurityMode())
            return false;
        if (SecurityMonitorFeedRenderer.isCapturing()) {
            BlockState state = level.getBlockState(currentMonitorPos);
            Direction facing = state.hasProperty(SecurityMonitorBlock.FACING)
                    ? state.getValue(SecurityMonitorBlock.FACING) : Direction.NORTH;
            camera.setRotation(facing.toYRot(), 0.0F);
            camera.setPosition(currentMonitorPos.getCenter().add(
                    facing.getStepX() * 0.55D, 1.0D, facing.getStepZ() * 0.55D));
            return true;
        }
        BlockState state = level.getBlockState(currentCameraPos);
        if (state.getBlock() instanceof CameraBlock) {
            currentYaw = state.getValue(CameraBlock.FACING).getOpposite().toYRot();
        }
        camera.setRotation(currentYaw, 0.0F);
        Vec3 position = currentCameraPos.getCenter().add(0.0D, -1.2D, 0.0D);
        camera.setPosition(position);
        return true;
    }

    public static boolean isInSecurityMode() {
        return isInSecurityMode;
    }

    public static BlockPos getCurrentCameraPos() {
        return currentCameraPos;
    }

    public static int getCurrentCameraId() {
        return currentCameraId;
    }

    public static void enter(BlockPos cameraPos, BlockPos monitorPos, float yaw, int cameraId) {
        if (!monitorPos.equals(currentMonitorPos)) {
            SecurityMonitorFeedRenderer.reset();
        }
        currentCameraPos = cameraPos;
        currentMonitorPos = monitorPos;
        currentYaw = yaw;
        currentCameraId = cameraId;
        isInSecurityMode = true;
    }

    public static void exit() {
        isInSecurityMode = false;
        currentCameraPos = null;
        currentMonitorPos = null;
        currentYaw = 0.0F;
        currentCameraId = -1;
        SecurityMonitorFeedRenderer.close();
    }
}
