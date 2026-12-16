package io.wifi.starrailexpress.tutorial;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.api.RoleMethodDispatcher;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.cca.SRETrainWorldComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.traindummy.TrainDummyEntity;
import io.wifi.starrailexpress.traindummy.TrainDummySettings;
import io.wifi.starrailexpress.util.SREItemUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

/**
 * 新手教程模式。
 *
 * <p>这是一个只能在单人教程世界中游玩的流程模式：不依赖地图/房间配置，
 * 开局后先让玩家调整常用按键，然后按脚本逐步教学。所有字幕与常驻提示都
 * 由 {@link TutorialSubtitleS2CPayload} / {@link TutorialHintS2CPayload}
 * 发给客户端，由客户端画在 actionbar 位置。</p>
 *
 * <p>整个流程按 {@link Step} 顺序推进，每一步可以带若干条 2 秒字幕，
 * 也可以等待某个操作完成。状态会写入 NBT，退出存档后再进入可以继续。</p>
 */
public class TutorialGameMode extends GameMode {

    /** 教程步骤（严格按顺序推进）。 */
    public enum Step {
        KEYBINDS,
        INTRO,
        EAT_TASK,
        SKILL_TRANSITION,
        SKILL_READY,
        SKILL_DONE,
        ROLE_INTRO,
        ROLE_INTRO_DONE,
        VOICE,
        REVOLVER_INTRO,
        REVOLVER,
        REVOLVER_DONE,
        KILLER_SETUP,
        KNIFE_DUMMY,
        INSTINCT_INTRO,
        INSTINCT,
        INSTINCT_DONE,
        FINAL,
        END
    }

    /** 当前步骤内部的阶段。 */
    private enum Phase {
        NONE,
        DELAY,
        LINES,
        WAIT,
        END
    }

    private record Line(Component text, int durationTicks) {
        Line(Component text) {
            this(text, 40);
        }
    }

    private static final int MONEY_FOR_KILLER = 1000;

    private Step step = Step.KEYBINDS;
    private Phase phase = Phase.NONE;
    private int lineIndex;
    private int lineTimer;
    private int startDelay;
    private UUID tutorialPlayerUuid;
    private UUID dummyUuid;
    private boolean conditionMet;
    private int dummyRespawnTimer;
    /** 等待按键设置时定期重发打开界面，避免客户端加载慢时错过首个包。 */
    private int keybindsResendTimer;
    /** 客户端重新进入存档后，需要把当前正在显示的字幕/提示重新发送一次。 */
    private boolean resumeNeeded;

    public TutorialGameMode(ResourceLocation identifier) {
        super(identifier, 60, 1);
    }

    @Override
    public boolean hasSafeTime() {
        return false;
    }

    @Override
    public boolean shouldRecordPlayerStats() {
        return false;
    }

    @Override
    public boolean enforcesPlayAreaElimination() {
        return false;
    }

    @Override
    public boolean canHaveMeeting() {
        return false;
    }

    @Override
    public boolean canHaveMeetingVote() {
        return false;
    }

    @Override
    public void showReplay(ServerLevel world, io.wifi.starrailexpress.cca.SREGameRoundEndComponent roundEnd,
            SREGameWorldComponent gameComponent) {
        // 教程不展示回放
    }

    @Override
    public void gameStarted(ServerLevel serverWorld, SREGameWorldComponent gameComponent,
            ArrayList<ServerPlayer> readyPlayerList) {
        // 教程不播放开局函数，避免修改玩家搭建好的教程世界
    }

    @Override
    public void beforeInitializeGame(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent,
            List<ServerPlayer> players) {
        // 教程世界保持原样：不执行 baseInitialize（不传送、不发钥匙/信封、不重置地图）
    }

    @Override
    public void initializeGame(ServerLevel world, SREGameWorldComponent game, List<ServerPlayer> players) {
        discardDummy(world);
        resetState();

        game.setPlayerCount(players.size());
        WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(world);
        modifiers.modifiers.clear();
        modifiers.sync();

        SRETrainWorldComponent.KEY.get(world).reset();
        SREWorldBlackoutComponent.KEY.get(world).reset();
        game.resetDrawnCategories();
        SREGameTimeComponent.KEY.get(world).reset();
        // 清理上一次对局可能遗留的结算数据，避免客户端弹出旧结算界面
        SREGameRoundEndComponent roundEnd = SREGameRoundEndComponent.KEY.get(world);
        roundEnd.players.clear();
        roundEnd.CustomWinnerPlayers.clear();
        roundEnd.CustomWinnerTitle = null;
        roundEnd.CustomWinnerSubtitle = null;
        roundEnd.CustomWinnerID = "";
        roundEnd.CustomWinnerColor = 0;
        roundEnd.setWinStatus(GameUtils.WinStatus.NONE);
        game.clearRoleMap(true);

        ServerPlayer chosen = players.isEmpty() ? null : players.get(0);
        if (chosen != null) {
            this.tutorialPlayerUuid = chosen.getUUID();
            for (ServerPlayer other : world.players()) {
                if (other != chosen) {
                    other.setGameMode(GameType.SPECTATOR);
                    other.setInvulnerable(false);
                }
            }
            preparePlayerForTutorial(chosen);
            enterStep(world, chosen, Step.KEYBINDS);
            SRE.LOGGER.info("[Tutorial] initialized for player {} in world {}", chosen.getName().getString(),
                    world.dimension().location());
        } else {
            SRE.LOGGER.warn("[Tutorial] initializeGame called without any ready player; tutorial will not advance");
        }
    }

    /** 把玩家清理成“刚进入教程”的干净状态。 */
    private void preparePlayerForTutorial(ServerPlayer player) {
        GameUtils.resetPlayer(player);
        player.removeAllEffects();
        player.setGameMode(GameType.ADVENTURE);
        player.setInvulnerable(true);
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);

        HashSet<Item> cooldownItems = new HashSet<>(player.getCooldowns().cooldowns.keySet());
        for (Item item : cooldownItems) {
            player.getCooldowns().removeCooldown(item);
        }

        SREPlayerTaskComponent.KEY.get(player).init();
        SREAbilityPlayerComponent.KEY.get(player).init();
        RoleUtils.changeRoleSilently(player, TMMRoles.CIVILIAN);
    }

    @Override
    public void tickServerGameLoop(ServerLevel world, SREGameWorldComponent game) {
        // 旧版本在单人游戏中可能被客户端同步覆盖成“对局已开始但阶段为空”的坏存档；
        // 检测到这种状态时重新初始化教程，避免玩家只能看着空流程。
        if (phase == Phase.NONE) {
            ServerPlayer candidate = tutorialPlayerUuid != null
                    ? world.getServer().getPlayerList().getPlayer(tutorialPlayerUuid)
                    : world.players().stream().findFirst().orElse(null);
            if (candidate != null) {
                SRE.LOGGER.warn("[Tutorial] active tutorial had empty phase; restarting tutorial state");
                initializeGame(world, game, List.of(candidate));
            }
            return;
        }
        if (tutorialPlayerUuid == null) {
            return;
        }
        ServerPlayer player = world.getServer().getPlayerList().getPlayer(tutorialPlayerUuid);
        if (player == null) {
            return;
        }

        if (resumeNeeded) {
            resumeNeeded = false;
            resumeDisplay(world, player);
            return;
        }

        switch (phase) {
            case DELAY -> {
                if (--startDelay <= 0) {
                    phase = Phase.LINES;
                    sendCurrentLine(player);
                }
            }
            case LINES -> {
                pollWaitCondition(world, player);
                if (--lineTimer <= 0) {
                    List<Line> lines = linesForStep(step);
                    lineIndex++;
                    if (lineIndex < lines.size()) {
                        Line next = lines.get(lineIndex);
                        sendLine(player, next);
                        lineTimer = next.durationTicks();
                    } else {
                        onLinesFinished(world, player);
                    }
                }
            }
            case WAIT -> {
                pollWaitCondition(world, player);
                if (conditionMet) {
                    advanceToNext(world, player);
                } else if (step == Step.KEYBINDS && --keybindsResendTimer <= 0) {
                    ServerPlayNetworking.send(player, new TutorialOpenKeybindsS2CPayload());
                    keybindsResendTimer = 40;
                }
            }
            case END -> endTutorial(world);
            default -> {
            }
        }
    }

    // ==================== 流程推进 ====================

    private void enterStep(ServerLevel world, ServerPlayer player, Step newStep) {
        this.step = newStep;
        this.lineIndex = 0;
        this.lineTimer = 0;
        this.startDelay = 0;
        this.conditionMet = false;
        sendHint(player, Component.empty());
        SRE.LOGGER.info("[Tutorial] step -> {}", newStep);

        switch (newStep) {
            case END -> {
                phase = Phase.END;
                endTutorial(world);
            }
            case KEYBINDS -> {
                phase = Phase.WAIT;
                keybindsResendTimer = 40;
                ServerPlayNetworking.send(player, new TutorialOpenKeybindsS2CPayload());
            }
            case INTRO -> {
                int fade = SREGameWorldComponent.KEY.get(world).getFade();
                if (fade > 0) {
                    phase = Phase.DELAY;
                    startDelay = fade + 5;
                } else {
                    beginLines(player);
                }
            }
            case EAT_TASK -> {
                // 先下发任务再播“吃东西任务”这句字幕，玩家在字幕期间就能直接去拿食物
                assignEatTask(player);
                beginLines(player);
            }
            case SKILL_READY -> {
                switchRole(player, ModRoles.NOISEMAKER);
                beginLines(player);
            }
            case ROLE_INTRO -> {
                phase = Phase.WAIT;
                sendHint(player, hintRoleIntro());
            }
            case VOICE -> {
                phase = Phase.WAIT;
                sendHint(player, hintVoice());
            }
            case REVOLVER -> {
                giveRevolver(player);
                spawnDummy(world, player, true);
                beginLines(player);
            }
            case KILLER_SETUP -> {
                SREItemUtils.clearItem(player, stack -> stack.is(TMMItemTags.GUNS));
                switchRole(player, TMMRoles.KILLER);
                // 切换职业会发放初始刀，教学中改由玩家自行购买。
                SREItemUtils.clearItem(player, TMMItems.KNIFE);
                SREPlayerShopComponent.KEY.get(player).setBalance(MONEY_FOR_KILLER);
                beginLines(player);
            }
            case KNIFE_DUMMY -> {
                spawnDummy(world, player, false);
                beginLines(player);
            }
            default -> beginLines(player);
        }
    }

    private void beginLines(ServerPlayer player) {
        List<Line> lines = linesForStep(step);
        if (lines.isEmpty()) {
            onLinesFinished(player.serverLevel(), player);
            return;
        }
        phase = Phase.LINES;
        lineIndex = 0;
        Line first = lines.get(0);
        sendLine(player, first);
        lineTimer = first.durationTicks();
    }

    private void onLinesFinished(ServerLevel world, ServerPlayer player) {
        switch (step) {
            case INTRO, SKILL_TRANSITION, SKILL_DONE, ROLE_INTRO_DONE, REVOLVER_INTRO, REVOLVER_DONE, FINAL ->
                advanceToNext(world, player);
            case EAT_TASK -> {
                phase = Phase.WAIT;
                sendHint(player, hintEatTask());
                if (conditionMet) {
                    advanceToNext(world, player);
                }
            }
            case SKILL_READY -> {
                phase = Phase.WAIT;
                sendHint(player, hintSkill());
                if (conditionMet) {
                    advanceToNext(world, player);
                }
            }
            case REVOLVER, KNIFE_DUMMY -> {
                phase = Phase.WAIT;
                if (step == Step.KNIFE_DUMMY) {
                    sendHint(player, hintKnifeCharge());
                }
                if (conditionMet) {
                    advanceToNext(world, player);
                }
            }
            case KILLER_SETUP, INSTINCT -> {
                phase = Phase.WAIT;
                sendHint(player, hintForStep(step));
                if (conditionMet) {
                    advanceToNext(world, player);
                }
            }
            default -> advanceToNext(world, player);
        }
    }

    private void advanceToNext(ServerLevel world, ServerPlayer player) {
        if (step == Step.END) {
            return;
        }
        Step next = Step.values()[step.ordinal() + 1];
        enterStep(world, player, next);
    }

    private void resumeDisplay(ServerLevel world, ServerPlayer player) {
        switch (phase) {
            case DELAY -> {
                // 继续等待淡入结束即可
            }
            case LINES -> {
                List<Line> lines = linesForStep(step);
                if (lineIndex >= 0 && lineIndex < lines.size()) {
                    Component text = lines.get(lineIndex).text();
                    ServerPlayNetworking.send(player,
                            new TutorialSubtitleS2CPayload(text, Math.max(1, lineTimer)));
                }
            }
            case WAIT -> {
                if (step == Step.KEYBINDS) {
                    ServerPlayNetworking.send(player, new TutorialOpenKeybindsS2CPayload());
                } else {
                    Component hint = hintForStep(step);
                    if (hint != null) {
                        sendHint(player, hint);
                    }
                }
            }
            case END -> endTutorial(world);
            default -> {
            }
        }
    }

    private void endTutorial(ServerLevel world) {
        // 让 GameUtils 走正常的淡出，随后由本模式轻量收尾（不记回放/战绩）
        if (SREGameWorldComponent.KEY.get(world).getGameStatus()
                == SREGameWorldComponent.GameStatus.ACTIVE) {
            GameUtils.stopGame(world);
        }
    }

    // ==================== 等待条件 ====================

    private void pollWaitCondition(ServerLevel world, ServerPlayer player) {
        if (conditionMet) {
            return;
        }
        boolean satisfied = switch (step) {
            case EAT_TASK -> {
                SREPlayerTaskComponent task = SREPlayerTaskComponent.KEY.get(player);
                yield task != null && !task.tasks.containsKey(SREPlayerTaskComponent.Task.EAT);
            }
            case REVOLVER -> isDummyDown(world, GameConstants.DeathReasons.REVOLVER);
            case KNIFE_DUMMY -> isDummyDown(world, GameConstants.DeathReasons.KNIFE);
            default -> false;
        };
        if (satisfied) {
            conditionMet = true;
            return;
        }
        // 假人实体意外丢失时，隔一小段时间补一个，避免流程卡死
        if (step == Step.REVOLVER || step == Step.KNIFE_DUMMY) {
            ensureDummy(world, player, step == Step.REVOLVER);
        }
    }

    private boolean isDummyDown(ServerLevel world, ResourceLocation expectedReason) {
        TrainDummyEntity dummy = findDummy(world);
        if (dummy == null || dummy.virtualHp() > 0) {
            return false;
        }
        String reason = dummy.deathReasonId();
        return reason != null && reason.equals(expectedReason.toString());
    }

    private void ensureDummy(ServerLevel world, ServerPlayer player, boolean killerDummy) {
        if (findDummy(world) != null) {
            dummyRespawnTimer = 20;
            return;
        }
        if (dummyRespawnTimer > 0) {
            dummyRespawnTimer--;
            return;
        }
        spawnDummy(world, player, killerDummy);
    }

    /** 仅接受当前教程玩家在对应步骤触发的完成事件。 */
    public void notifyCondition(ServerPlayer player, Step expectedStep) {
        if (player == null || tutorialPlayerUuid == null || !tutorialPlayerUuid.equals(player.getUUID())) {
            return;
        }
        if (step != expectedStep) {
            return;
        }
        if (phase == Phase.LINES) {
            conditionMet = true;
            return;
        }
        if (phase == Phase.WAIT) {
            conditionMet = true;
            advanceToNext(player.serverLevel(), player);
        }
    }

    public Step getStep() {
        return step;
    }

    // ==================== 具体操作 ====================

    private void assignEatTask(ServerPlayer player) {
        SREPlayerTaskComponent task = SREPlayerTaskComponent.KEY.get(player);
        task.tasks.clear();
        task.parallelTaskTypes.clear();
        task.parallelTaskGenerated = false;
        task.tasks.put(SREPlayerTaskComponent.Task.EAT, new SREPlayerTaskComponent.EatTask());
        task.timesGotten.put(SREPlayerTaskComponent.Task.EAT, 1);
        task.sync();
    }

    private void switchRole(ServerPlayer player, SRERole role) {
        RoleUtils.changeRoleSilently(player, role);
        SREAbilityPlayerComponent.KEY.get(player).init();
    }

    private void giveRevolver(ServerPlayer player) {
        player.addItem(new ItemStack(TMMItems.REVOLVER));
    }

    private TrainDummyEntity findDummy(ServerLevel world) {
        if (dummyUuid == null) {
            return null;
        }
        Entity entity = world.getEntity(dummyUuid);
        return entity instanceof TrainDummyEntity dummy ? dummy : null;
    }

    private void discardDummy(ServerLevel world) {
        TrainDummyEntity dummy = findDummy(world);
        if (dummy != null) {
            dummy.discard();
        }
        dummyUuid = null;
    }

    private void spawnDummy(ServerLevel world, ServerPlayer player, boolean killerDummy) {
        discardDummy(world);

        TrainDummyEntity dummy = TrainDummyEntity.TYPE.create(world);
        if (dummy == null) {
            dummyRespawnTimer = 20;
            return;
        }

        Vec3 direction = player.getLookAngle();
        Vec3 flat = new Vec3(direction.x, 0, direction.z);
        if (flat.lengthSqr() < 1.0E-4) {
            double yaw = Math.toRadians(player.getYRot());
            flat = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        }
        flat = flat.normalize();

        float dummyYaw = player.getYRot() + 180.0F;
        boolean placed = false;
        for (double distance : new double[] { 5.0, 4.0, 3.0, 2.0, 1.5, 1.0 }) {
            for (double side : new double[] { 0.0, 0.75, -0.75, 1.5, -1.5 }) {
                double x = player.getX() + flat.x * distance - flat.z * side;
                double z = player.getZ() + flat.z * distance + flat.x * side;
                for (double dy : new double[] { 0.0, 1.0, -1.0, 2.0, -2.0 }) {
                    dummy.moveTo(x, player.getY() + dy, z, dummyYaw, 0.0F);
                    dummy.setYHeadRot(dummyYaw);
                    if (world.noCollision(dummy)) {
                        placed = true;
                        break;
                    }
                }
                if (placed) {
                    break;
                }
            }
            if (placed) {
                break;
            }
        }
        if (!placed) {
            dummy.moveTo(player.getX() + flat.x * 5.0, player.getY(), player.getZ() + flat.z * 5.0, dummyYaw, 0.0F);
            dummy.setYHeadRot(dummyYaw);
        }

        TrainDummySettings settings = new TrainDummySettings();
        settings.virtualHp = 20;
        settings.corpseOnDeath = false;
        if (killerDummy) {
            settings.held = new ItemStack(TMMItems.KNIFE);
        }
        dummy.applySettings(settings, settings.held);
        if (killerDummy) {
            dummy.setCustomName(Component.translatable("tutorial.dummy.killer"));
            dummy.setCustomNameVisible(true);
        }
        world.addFreshEntity(dummy);
        this.dummyUuid = dummy.getUUID();
        this.dummyRespawnTimer = 20;
    }

    // ==================== 字幕与提示 ====================

    private static Component keybind(String name) {
        return Component.keybind(name);
    }

    private void sendLine(ServerPlayer player, Line line) {
        ServerPlayNetworking.send(player, new TutorialSubtitleS2CPayload(line.text(), line.durationTicks()));
    }

    private void sendCurrentLine(ServerPlayer player) {
        List<Line> lines = linesForStep(step);
        if (lineIndex >= 0 && lineIndex < lines.size()) {
            Line line = lines.get(lineIndex);
            sendLine(player, line);
            lineTimer = line.durationTicks();
        }
    }

    private void sendHint(ServerPlayer player, Component hint) {
        ServerPlayNetworking.send(player, new TutorialHintS2CPayload(hint == null ? Component.empty() : hint));
    }

    private Component hintForStep(Step step) {
        return switch (step) {
            case EAT_TASK -> hintEatTask();
            case SKILL_READY -> hintSkill();
            case ROLE_INTRO -> hintRoleIntro();
            case VOICE -> hintVoice();
            case KILLER_SETUP -> hintShop();
            case KNIFE_DUMMY -> hintKnifeCharge();
            case INSTINCT -> Component.translatable("tutorial.hint.instinct",
                    keybind("key.starrailexpress.instinct"));
            default -> null;
        };
    }

    private static Component hintEatTask() {
        return Component.translatable("tutorial.hint.eat_task",
                keybind("key.noellesroles.taskinstinct"));
    }

    private static Component hintSkill() {
        return Component.translatable("tutorial.hint.skill",
                keybind("key.noellesroles.ability"));
    }

    private static Component hintRoleIntro() {
        return Component.translatable("tutorial.hint.role_intro",
                keybind("key.noellesroles.role_intro"));
    }

    private static Component hintVoice() {
        return Component.translatable("tutorial.hint.voice",
                keybind("key.voice_chat"),
                keybind("key.push_to_talk"));
    }

    private static Component hintShop() {
        return Component.translatable("tutorial.hint.shop",
                keybind("key.inventory"));
    }

    private static Component hintKnifeCharge() {
        return Component.translatable("tutorial.hint.knife_charge");
    }

    private List<Line> linesForStep(Step step) {
        return switch (step) {
            case INTRO -> List.of(
                    new Line(Component.translatable("tutorial.line.welcome_1")),
                    new Line(Component.translatable("tutorial.line.welcome_2")),
                    new Line(Component.translatable("tutorial.line.welcome_3")),
                    new Line(Component.translatable("tutorial.line.welcome_4")),
                    new Line(Component.translatable("tutorial.line.see_task_key",
                            keybind("key.noellesroles.taskinstinct"))));
            case EAT_TASK -> List.of(
                    new Line(Component.translatable("tutorial.line.eat_task_given")));
            case SKILL_TRANSITION -> List.of(
                    new Line(Component.translatable("tutorial.line.try_skill")));
            case SKILL_READY -> List.of(
                    new Line(Component.translatable("tutorial.line.noisemaker_ready")));
            case SKILL_DONE -> List.of(
                    new Line(Component.translatable("tutorial.line.skill_done")),
                    new Line(Component.translatable("tutorial.line.roles_varied")),
                    new Line(Component.translatable("tutorial.line.role_intro_tip",
                            keybind("key.noellesroles.role_intro"))));
            case ROLE_INTRO_DONE -> List.of(
                    new Line(Component.translatable("tutorial.line.learn_communication")),
                    new Line(Component.translatable("tutorial.line.say_something")));
            case REVOLVER_INTRO -> List.of(
                    new Line(Component.translatable("tutorial.line.learn_hard")));
            case REVOLVER -> List.of(
                    new Line(Component.translatable("tutorial.line.revolver_intro")),
                    new Line(Component.translatable("tutorial.line.shoot_dummy")));
            case REVOLVER_DONE -> List.of(
                    new Line(Component.translatable("tutorial.line.shoot_done")),
                    new Line(Component.translatable("tutorial.line.revolver_warning")),
                    new Line(Component.translatable("tutorial.line.revolver_penalty")),
                    new Line(Component.translatable("tutorial.line.revolver_rule")),
                    new Line(Component.translatable("tutorial.line.killer_disguise")),
                    new Line(Component.translatable("tutorial.line.killer_tips")));
            case KILLER_SETUP -> List.of(
                    new Line(Component.translatable("tutorial.line.killer_ready")));
            case KNIFE_DUMMY -> List.of(
                    new Line(Component.translatable("tutorial.line.knife_ready")),
                    new Line(Component.translatable("tutorial.line.knife_try_dummy")),
                    new Line(Component.translatable("tutorial.line.knife_charge_tutorial")));
            case INSTINCT_INTRO -> List.of(
                    new Line(Component.translatable("tutorial.line.knife_done")),
                    new Line(Component.translatable("tutorial.line.killer_basics")),
                    new Line(Component.translatable("tutorial.line.instinct_intro"), 60),
                    new Line(Component.translatable("tutorial.line.instinct_title")),
                    new Line(Component.translatable("tutorial.line.instinct_difference")));
            case INSTINCT -> List.of(
                    new Line(Component.translatable("tutorial.line.instinct_enable",
                            keybind("key.starrailexpress.instinct"))));
            case INSTINCT_DONE -> List.of(
                    new Line(Component.translatable("tutorial.line.instinct_done")),
                    new Line(Component.translatable("tutorial.line.instinct_reminder")),
                    new Line(Component.translatable("tutorial.line.instinct_positions")),
                    new Line(Component.translatable("tutorial.line.instinct_green")),
                    new Line(Component.translatable("tutorial.line.instinct_red")),
                    new Line(Component.translatable("tutorial.line.instinct_other")));
            case FINAL -> List.of(
                    new Line(Component.translatable("tutorial.line.final_1")),
                    new Line(Component.translatable("tutorial.line.final_2")),
                    new Line(Component.translatable("tutorial.line.final_3")),
                    new Line(Component.translatable("tutorial.line.final_4", keybind("key.inventory"))),
                    new Line(Component.translatable("tutorial.line.final_5", keybind("key.inventory")), 70),
                    new Line(Component.translatable("tutorial.line.final_6",
                            keybind("key.noellesroles.role_intro"))),
                    new Line(Component.translatable("tutorial.line.final_7")),
                    new Line(Component.translatable("tutorial.line.final_8")),
                    new Line(Component.translatable("tutorial.line.final_9")));
            default -> List.of();
        };
    }

    // ==================== 收尾 ====================

    /**
     * 教程结束时的轻量收尾（由 GameUtils.finalizeGame 调用）。
     * 不走回放、战绩、排行榜等正常对局结算，也不清除玩家在教程世界里摆放的物品。
     */
    public void finalizeTutorial(ServerLevel world) {
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(world);
        ServerPlayer player = tutorialPlayerUuid == null ? null
                : world.getServer().getPlayerList().getPlayer(tutorialPlayerUuid);

        if (player != null) {
            sendHint(player, Component.empty());
            // 如果被管理员中途叫停，也把仍在显示的字幕清掉
            ServerPlayNetworking.send(player, new TutorialSubtitleS2CPayload(Component.empty(), 1));
        }
        discardDummy(world);

        RoleMethodDispatcher.onEndGame(world);
        OnGameEnd.EVENT.invoker().onGameEnd(world, game);

        if (player != null) {
            GameUtils.resetPlayer(player);
            player.removeAllEffects();
            player.setInvulnerable(false);
            player.setHealth(player.getMaxHealth());
            player.getFoodData().setFoodLevel(20);
            HashSet<Item> cooldownItems = new HashSet<>(player.getCooldowns().cooldowns.keySet());
            for (Item item : cooldownItems) {
                player.getCooldowns().removeCooldown(item);
            }
            SREAbilityPlayerComponent.KEY.get(player).init();
        }

        game.clearRoleMap(true);
        game.setPlayerCount(0);
        game.isSkillAvailable = false;

        WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(world);
        modifiers.modifiers.clear();
        modifiers.sync();

        SREGameTimeComponent.KEY.get(world).reset();
        SREWorldBlackoutComponent.KEY.get(world).reset();
        // 教程结束后让列车停下（与正常对局结束后的状态一致）
        SRETrainWorldComponent train = SRETrainWorldComponent.KEY.get(world);
        train.setSpeed(0);
        train.setTime(0);
        train.setTimeOfDay(SRETrainWorldComponent.TimeOfDay.NOON);

        GameUtils.isGameStarted = false;
        GameUtils.isStartingGame = false;
        game.setGameStatus(SREGameWorldComponent.GameStatus.INACTIVE);
        resetState();
    }

    private void resetState() {
        this.step = Step.KEYBINDS;
        this.phase = Phase.NONE;
        this.lineIndex = 0;
        this.lineTimer = 0;
        this.startDelay = 0;
        this.tutorialPlayerUuid = null;
        this.dummyUuid = null;
        this.conditionMet = false;
        this.dummyRespawnTimer = 0;
        this.keybindsResendTimer = 0;
        this.resumeNeeded = false;
    }

    // ==================== 存档 ====================

    @Override
    public void writeToNbt(CompoundTag nbt, HolderLookup.Provider lookup) {
        nbt.putString("TutorialStep", step.name());
        nbt.putString("TutorialPhase", phase.name());
        nbt.putInt("TutorialLineIndex", lineIndex);
        nbt.putInt("TutorialLineTimer", lineTimer);
        nbt.putInt("TutorialStartDelay", startDelay);
        nbt.putBoolean("TutorialConditionMet", conditionMet);
        nbt.putInt("TutorialDummyTimer", dummyRespawnTimer);
        if (tutorialPlayerUuid != null) {
            nbt.putUUID("TutorialPlayer", tutorialPlayerUuid);
        }
        if (dummyUuid != null) {
            nbt.putUUID("TutorialDummy", dummyUuid);
        }
    }

    @Override
    public void readFromNbt(CompoundTag nbt, HolderLookup.Provider lookup) {
        // 单人游戏里客户端和集成服务端共用同一个 GameMode 单例对象。
        // 客户端收到 SREGameWorldComponent 同步包时也会调用本方法反序列化；
        // 如果不拦截，就会用同步包里的旧状态覆盖服务端正在运行的教程流程，
        // 表现为按键界面结束后流程直接消失（没字幕、也不会继续）。
        if (SRE.SERVER != null && !SRE.SERVER.isSameThread()) {
            return;
        }
        try {
            this.step = Step.valueOf(nbt.getString("TutorialStep"));
        } catch (IllegalArgumentException | NullPointerException e) {
            this.step = Step.KEYBINDS;
        }
        try {
            this.phase = Phase.valueOf(nbt.getString("TutorialPhase"));
        } catch (IllegalArgumentException | NullPointerException e) {
            this.phase = Phase.NONE;
        }
        this.lineIndex = nbt.getInt("TutorialLineIndex");
        this.lineTimer = nbt.getInt("TutorialLineTimer");
        this.startDelay = nbt.getInt("TutorialStartDelay");
        this.conditionMet = nbt.getBoolean("TutorialConditionMet");
        this.dummyRespawnTimer = nbt.getInt("TutorialDummyTimer");
        this.tutorialPlayerUuid = nbt.hasUUID("TutorialPlayer") ? nbt.getUUID("TutorialPlayer") : null;
        this.dummyUuid = nbt.hasUUID("TutorialDummy") ? nbt.getUUID("TutorialDummy") : null;
        this.keybindsResendTimer = 40;
        this.resumeNeeded = true;
    }
}
