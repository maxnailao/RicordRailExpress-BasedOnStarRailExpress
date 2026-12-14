package io.wifi.starrailexpress.network.prob;

import com.google.gson.Gson;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.game.MapManager;
import io.wifi.starrailexpress.game.data.MapConfig.MapEntry;
import io.wifi.starrailexpress.game.data.ServerMapConfig;
import io.wifi.starrailexpress.mapsystem.MapPackageRepository;
import io.wifi.starrailexpress.network.*;
import io.wifi.starrailexpress.register.SREReceiverRegister;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.commands.ListRolesCommand;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.config.NoellesRolesConfig.SpawnInfo;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

public final class Probability {
    public record Value(boolean enabled, double weight, int chance, int max) {}
    public record Row(int tab, String id, String name, int group, String tags, boolean locked,
                      boolean fresh, int color, Value value, Value defaults) {
        public String key() { return tab + "/" + id; }
    }
    public record State(List<Row> rows, Map<String,Value> globals) {}
    public record Changes(Map<String,Value> edits) {}
    private static final Gson JSON = new Gson();

    public static byte[] pack(Object data) {
        var out = new ByteArrayOutputStream();
        try (var zip = new GZIPOutputStream(out)) {
            zip.write(JSON.toJson(data).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) { throw new UncheckedIOException(e); }
        return out.toByteArray();
    }

    public static <T> T unpack(byte[] bytes, Class<T> type) {
        try (var zip = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
            byte[] data = zip.readNBytes(8388609);
            if (data.length > 8388608) throw new IllegalArgumentException();
            return JSON.fromJson(new String(data, StandardCharsets.UTF_8), type);
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    public record Request(int tab, boolean flag, byte[] data) implements CustomPacketPayload {
        public static final Type<Request> ID = new Type<>(ResourceLocation.fromNamespaceAndPath("starrailexpress", "prob_request"));
        public static final StreamCodec<FriendlyByteBuf,Request> CODEC = StreamCodec.of(
                (b,p) -> b.writeByte(p.tab).writeBoolean(p.flag).writeByteArray(p.data),
                b -> new Request(b.readByte(), b.readBoolean(), b.readByteArray(30000)));
        public Type<Request> type() { return ID; }
    }
    public record Snapshot(int tab, boolean flag, byte[] data) implements CustomPacketPayload {
        public static final Type<Snapshot> ID = new Type<>(ResourceLocation.fromNamespaceAndPath("starrailexpress", "prob_snapshot"));
        public static final StreamCodec<FriendlyByteBuf,Snapshot> CODEC = StreamCodec.of(
                (b,p) -> b.writeByte(p.tab).writeBoolean(p.flag).writeByteArray(p.data),
                b -> new Snapshot(b.readByte(), b.readBoolean(), b.readByteArray(990000)));
        public Type<Snapshot> type() { return ID; }
    }
    public record Save(int tab, boolean flag, byte[] data) implements CustomPacketPayload {
        public static final Type<Save> ID = new Type<>(ResourceLocation.fromNamespaceAndPath("starrailexpress", "prob_save"));
        public static final StreamCodec<FriendlyByteBuf,Save> CODEC = StreamCodec.of(
                (b,p) -> b.writeByte(p.tab).writeBoolean(p.flag).writeByteArray(p.data),
                b -> new Save(b.readByte(), b.readBoolean(), b.readByteArray(30000)));
        public Type<Save> type() { return ID; }
    }
    public record Result(int tab, boolean flag, byte[] data) implements CustomPacketPayload {
        public static final Type<Result> ID = new Type<>(ResourceLocation.fromNamespaceAndPath("starrailexpress", "prob_result"));
        public static final StreamCodec<FriendlyByteBuf,Result> CODEC = StreamCodec.of(
                (b,p) -> b.writeByte(p.tab).writeBoolean(p.flag).writeByteArray(p.data),
                b -> new Result(b.readByte(), b.readBoolean(), b.readByteArray(990000)));
        public Type<Result> type() { return ID; }
    }
    public static void types() {
        PayloadTypeRegistry.playC2S().register(Request.ID, Request.CODEC);
        PayloadTypeRegistry.playC2S().register(Save.ID, Save.CODEC);
        PayloadTypeRegistry.playS2C().register(Snapshot.ID, Snapshot.CODEC);
        PayloadTypeRegistry.playS2C().register(Result.ID, Result.CODEC);
    }

    private static boolean allowed(ServerPlayer player) {
        if (player.hasPermissions(2)) return true;
        player.sendSystemMessage(Component.literal("需要管理员权限").withColor(0xff5555));
        return false;
    }

    public static int open(ServerPlayer player, int tab, boolean open) {
        if (!allowed(player)) return 0;
        byte[] bytes = pack(scan(player.server, new HashMap<>()));
        if (bytes.length > 990000) {
            player.sendSystemMessage(Component.literal("概率配置过大").withColor(0xff5555));
            return 0;
        }
        ServerPlayNetworking.send(player, new Snapshot(Math.clamp(tab,0,2), open, bytes));
        return 1;
    }

    public static void receivers() {
        ServerPlayNetworking.registerGlobalReceiver(Request.ID, (p,c) -> open(c.player(),p.tab,p.flag));
        ServerPlayNetworking.registerGlobalReceiver(Save.ID, (p,c) -> {
            var player = c.player();
            if (!allowed(player)) return;
            try {
                apply(player.server, unpack(p.data, Changes.class).edits);
                byte[] bytes = pack(scan(player.server, new HashMap<>()));
                if (bytes.length > 990000) throw new IllegalArgumentException();
                ServerPlayNetworking.send(player,new Result(p.tab,true,bytes));
            } catch (RuntimeException e) {
                com.mojang.logging.LogUtils.getLogger().warn("Probability update failed",e);
                ServerPlayNetworking.send(player,new Result(p.tab,false,new byte[0]));
            }
        });
    }

    private static State scan(MinecraftServer server, Map<String,MapEntry> entries) {
        var h = HarpyModLoaderConfig.HANDLER.instance();
        var n = NoellesRolesConfig.HANDLER.instance();
        List<Row> rows = new ArrayList<>();
        TMMRoles.ROLES.forEach((key,r) -> {
            if (r == TMMRoles.DISCOVERY_CIVILIAN || r == TMMRoles.LOOSE_END || r.isOtherModeRole()) return;
            String id = key.toString();
            var s = n.roleDetails.maps.getOrDefault(key,r.spawnInfo);
            int group = r.isVigilanteTeam()?4:r.isNeutralTeamBase()?3:r.isKillerTeam()?2:r.isInnocent()?1:5;
            String tags = (r.hasMapSpawnRestriction() || (s.map!=null && !s.map.isEmpty())?"地图限定 ":"")
                    + (r.getOccupiedRoleCount()>1 || r.defaultMaxCount==0?"绑定/特殊":"");
            boolean locked = !r.canSetSpawnInfoInConfig();
            rows.add(new Row(0,id,"",group,tags,locked,false,0,
                    new Value(!h.disabled.contains(id),h.roleWeights.getOrDefault(id,1f),s.enableChance,s.maxSpawn),
                    new Value(true,1,locked?s.enableChance:r.defaultEnableChance,locked?s.maxSpawn:r.defaultMaxCount)));
        });
        for (var m : HMLModifiers.snapshot()) {
            String id = m.identifier().toString();
            var s = n.modifierDetails.maps.getOrDefault(m.identifier(),m.spawnInfo);
            String tags = (m.killerOnly?"仅杀手 ":"")+(m.civilianOnly?"仅平民 ":"")
                    +(m.notVigilante?"排除警长 ":"")+(!m.boundRoles.isEmpty()?"绑定职业":"");
            rows.add(new Row(1,id,"",0,tags,false,false,0,
                    new Value(!h.disabledModifiers.contains(id),1,s.enableChance,s.maxSpawn),
                    new Value(true,1,m.defaultEnableChance,m.defaultMaxCount)));
        }
        for (var e : ServerMapConfig.getInstance(server).getMaps()) entries.put(e.id,e);
        Set<String> known = Set.copyOf(entries.keySet());
        for (String id : MapManager.getAvailableMaps(server.overworld(),true)) {
            entries.computeIfAbsent(id,k -> {
                var e = MapPackageRepository.peekManifestSync(server,k).map(p -> p.manifest().toVoteEntry()).orElseGet(MapEntry::new);
                e.id=k;
                if (e.displayName==null) e.displayName=k;
                e.canSelect=false;
                e.weight=1;
                return e;
            });
        }
        entries.forEach((id,e) -> rows.add(new Row(2,id,Objects.toString(e.displayName,id),0,
                known.contains(id)?"":"未登记",
                false,!known.contains(id),e.color==null?0:e.getColor(),
                new Value(e.canSelect,e.weight,e.minCount,e.maxCount),
                new Value(known.contains(id),1,-1,-1))));
        rows.sort(Comparator.comparingInt(Row::tab).thenComparingInt(Row::group).thenComparing(Row::id));
        return new State(rows,Map.of("0",new Value(h.useCustomRoleWeights,1,0,1),
                "1",new Value(true,h.modifierMultiplier,0,h.modifierMaximum),
                "2",new Value(true,1,0,SREConfig.instance().mapRandomCount)));
    }

    private static void apply(MinecraftServer server, Map<String,Value> edits) {
        var entries = new HashMap<String,MapEntry>();
        var state = scan(server,entries);
        Map<String,Row> index = new HashMap<>();
        state.rows.forEach(r -> index.put(r.key(),r));
        for (var change : edits.entrySet()) {
            String key = change.getKey();
            Value v = change.getValue();
            var r = index.get(key);
            if (!Double.isFinite(v.weight) || v.weight<0 || v.weight>Float.MAX_VALUE) throw new IllegalArgumentException();
            if (r == null) {
                if (!state.globals.containsKey(key) || key.equals("1") && v.max<0
                        || key.equals("2") && (v.max==0 || v.max< -1)) throw new IllegalArgumentException();
            } else if (r.tab==2 ? (v.weight>Integer.MAX_VALUE || (int)v.weight!=v.weight
                    || (v.chance!=r.value.chance && (v.chance<-1 || v.chance>999))
                    || (v.max!=r.value.max && (v.max<-1 || v.max>999))
                    || (v.chance>=0 && v.max>=0 && v.chance>v.max)) :
                    (v.chance!=r.value.chance && (r.locked || v.chance< -1 || v.chance>10000))
                    || (v.max!=r.value.max && (r.locked || v.max< (r.tab==0?-1:-2) || v.max>99)))
                throw new IllegalArgumentException(key);
        }
        var h = HarpyModLoaderConfig.HANDLER.instance();
        var n = NoellesRolesConfig.HANDLER.instance();
        var maps = ServerMapConfig.getInstance(server);
        if (edits.containsKey("0")) h.useCustomRoleWeights=edits.get("0").enabled;
        if (edits.containsKey("1")) {
            h.modifierMultiplier=edits.get("1").weight;
            h.modifierMaximum=edits.get("1").max;
        }
        if (edits.containsKey("2")) SREConfig.instance().mapRandomCount=edits.get("2").max;
        for (Row r : state.rows) {
            Value v = edits.get(r.key());
            if (v==null || v.equals(r.value)) continue;
            if (r.tab==2) {
                var e = entries.get(r.id);
                e.canSelect=v.enabled;
                e.weight=(int)v.weight;
                e.minCount=v.chance;
                e.maxCount=v.max;
                if (r.fresh) maps.getMaps().add(e);
                continue;
            }
            var disabled = r.tab==0?h.disabled:h.disabledModifiers;
            disabled.removeIf(r.id::equals);
            if (!v.enabled) disabled.add(r.id);
            var id = ResourceLocation.parse(r.id);
            if (r.tab==0 && v.weight!=r.value.weight) h.roleWeights.put(r.id,(float)v.weight);
            if (r.locked || v.chance==r.value.chance && v.max==r.value.max) continue;
            SpawnInfo s;
            if (r.tab==0) {
                var role=TMMRoles.ROLES.get(id);
                s=role.spawnInfo=n.roleDetails.maps.computeIfAbsent(id,k->role.spawnInfo);
            } else {
                var mod=HMLModifiers.snapshot().stream().filter(m->m.identifier().equals(id)).findFirst().orElseThrow();
                s=mod.spawnInfo=n.modifierDetails.maps.computeIfAbsent(id,k->mod.spawnInfo);
            }
            s.enableChance=v.chance;
            s.maxSpawn=v.max;
        }
        if (edits.keySet().stream().anyMatch(k->!k.startsWith("2"))) {
            HarpyModLoaderConfig.HANDLER.save();
            NoellesRolesConfig.HANDLER.save();
            HarpyModLoaderConfig.HANDLER.syncToClient(server);
            NoellesRolesConfig.HANDLER.syncToClient(server);
            var packet=ListRolesCommand.getRoleAndModifierEnableInfoPacket(false);
            server.getPlayerList().getPlayers().forEach(p->ServerPlayNetworking.send(p,packet));
        }
        if (edits.keySet().stream().anyMatch(k->k.startsWith("2"))) {
            SREConfig.HANDLER.save();
            maps.saveConfig(server);
            SREConfig.HANDLER.syncToClient(server);
            MapIntroData.invalidate();
            SyncMapConfigPayload.sendToAllPlayers();
            SREReceiverRegister.broadcastMapRotation(server);
        }
    }
}
