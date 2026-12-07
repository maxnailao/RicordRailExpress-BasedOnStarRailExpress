package org.agmas.noellesroles.role_data.innocence;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

public final class FirefighterRoleData extends SimpleRoleData {
    public boolean axePurchased;
    public boolean extinguisherPurchased;

    public FirefighterRoleData(RoleDataContext context) {
        super(context);
    }

    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putBoolean("axePurchased", axePurchased);
        tag.putBoolean("extinguisherPurchased", extinguisherPurchased);
    }

    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        axePurchased = tag.getBoolean("axePurchased");
        extinguisherPurchased = tag.getBoolean("extinguisherPurchased");
    }
}
