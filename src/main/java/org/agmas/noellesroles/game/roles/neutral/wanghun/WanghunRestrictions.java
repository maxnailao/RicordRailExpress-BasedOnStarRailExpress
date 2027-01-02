package org.agmas.noellesroles.game.roles.neutral.wanghun;

import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.init.ModEffects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 保存施加前的限制效果，结束时只撤销本职业施加的部分。 */
public final class WanghunRestrictions {
    private final Map<Holder<MobEffect>, MobEffectInstance> previous = new LinkedHashMap<>();
    private long started;

    public void apply(Player player, boolean chat) {
        started = player.level().getGameTime();
        for (var effect : effects(chat)) {
            var old = player.getEffect(effect);
            if (old != null) previous.put(effect, new MobEffectInstance(old));
            player.addEffect(new MobEffectInstance(effect, -1, 0, false, false, false));
        }
    }

    private static List<Holder<MobEffect>> effects(boolean chat) {
        return chat ? List.of(ModEffects.MOVE_BANED, ModEffects.USED_BANED, ModEffects.SKILL_BANED, ModEffects.CHAT_BAN)
                : List.of(ModEffects.MOVE_BANED, ModEffects.USED_BANED, ModEffects.SKILL_BANED);
    }

    public void restore(Player player, boolean chat) {
        long elapsed = Math.max(0, player.level().getGameTime() - started);
        for (var effect : effects(chat)) {
            var current = player.getEffect(effect);
            // 镜头惩罚每三十刻刷新移动与物品限制。原版效果合并保留无限时长，
            // 却可能把粒子显示改为 true，因此这两项不能靠粒子标志识别归属。
            // 有限时长、更高等级、环境效果和显示图标的外来控制继续保留。
            boolean cameraRestriction = effect.equals(ModEffects.MOVE_BANED) || effect.equals(ModEffects.USED_BANED);
            if (current != null && !(current.isInfiniteDuration() && current.getAmplifier() == 0
                    && !current.isAmbient() && (cameraRestriction || !current.isVisible()) && !current.showIcon())) continue;
            player.removeEffect(effect);
            var old = previous.get(effect);
            if (old == null) continue;
            int remaining = old.isInfiniteDuration() ? -1 : (int) Math.max(0, old.getDuration() - elapsed);
            if (remaining != 0) player.addEffect(new MobEffectInstance(effect, remaining, old.getAmplifier(),
                    old.isAmbient(), old.isVisible(), old.showIcon()));
        }
        previous.clear();
    }

    public CompoundTag snapshot() {
        var tag = new CompoundTag();
        tag.putLong("started", started);
        var effects = new ListTag();
        for (var effect : previous.values()) effects.add(effect.save());
        tag.put("previous", effects);
        return tag;
    }
    /** 恢复原限制快照，时间戳随回溯节点平移，重新施加时不覆盖旧效果备份。 */
    public void readSnapshot(CompoundTag tag,long shift){
        previous.clear();started=tag.getLong("started")+shift;
        var list=tag.getList("previous",10);
        for(int i=0;i<list.size();i++){var effect=MobEffectInstance.load(list.getCompound(i));if(effect!=null)previous.put(effect.getEffect(),effect);}
    }
    public void reassert(Player player,boolean chat){
        for(var effect:effects(chat))player.addEffect(new MobEffectInstance(effect,-1,0,false,false,false));
    }
}
