package pro.fazeclan.river.stupid_express.role.arsonist.item;

import io.wifi.starrailexpress.content.item.RevolverItem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import pro.fazeclan.river.stupid_express.role.arsonist.ArsonistRoleData;

/** Uses revolver handling and a server-side, nonlethal shot. */
public class FireGunItem extends RevolverItem {
    public FireGunItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) return InteractionResultHolder.sidedSuccess(stack, true);
        if (!(player instanceof ServerPlayer shooter)) return InteractionResultHolder.fail(stack);
        ArsonistRoleData data = ArsonistRoleData.of(shooter);
        if (data == null || data.arsonMoment || !data.shootFireGunFor(shooter, hand)) {
            return InteractionResultHolder.fail(stack);
        }
        return InteractionResultHolder.sidedSuccess(stack, false);
    }

}
