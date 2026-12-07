package org.agmas.noellesroles.game.roles.neutral.panda;

import io.wifi.starrailexpress.api.RoleComponent;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.component.ModComponents;
import org.ladysnake.cca.api.v3.component.ComponentKey;

public class PandaComponent implements RoleComponent {
    public static final ComponentKey<PandaComponent> KEY = ModComponents.panda;
    private final Player player;
    private boolean panda;
    private boolean eating;

    public PandaComponent(Player player) {
        this.player = player;
    }

    @Override
    public Player getPlayer() {
        return player;
    }

    public boolean isPanda() {
        return panda;
    }

    public boolean isEating() {
        return eating;
    }

    public void setForm(boolean panda, boolean eating) {
        if (this.panda == panda && this.eating == eating) return;
        this.panda = panda;
        this.eating = eating;
        if (!player.level().isClientSide) KEY.sync(player);
    }

    @Override
    public void init() {
        clear();
    }

    @Override
    public void clear() {
        setForm(false, false);
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer recipient) {
        return true;
    }

    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putBoolean("isPanda", panda);
        tag.putBoolean("eating", eating);
    }

    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        panda = tag.getBoolean("isPanda");
        eating = tag.getBoolean("eating");
    }
}
