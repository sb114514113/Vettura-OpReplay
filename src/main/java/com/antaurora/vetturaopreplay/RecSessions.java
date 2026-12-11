package com.antaurora.vetturaopreplay;

import com.antaurora.vettura.vehicle.PickupTruckEntity;
import com.antaurora.vetturaopreplay.net.OpNet;
import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/**
 * 服务端录制：客户端每刻把一份整车状态快照发上来，这里按顺序攒成片段。
 *
 * <p>录的是「车当时是什么样」（含速度），不是「按了什么键」。
 */
public final class RecSessions {

    private static final Map<UUID, Session> BY_PLAYER = new HashMap<>();
    private static final int MIN_TICKS = 20;
    private static final int STALL_TICKS = 100;

    private RecSessions() {
    }

    static final class Session {
        UUID playerId;
        UUID vehicleId;
        ServerLevel level;
        Clip clip = new Clip();
        ByteArrayOutputStream data = new ByteArrayOutputStream(1 << 16);
        int ticks;
        double distance;
        double speed;
        double lastX;
        double lastZ;
        long lastSample;
        int statusCooldown;
    }

    public static boolean recording(ServerPlayer player) {
        return player != null && BY_PLAYER.containsKey(player.getUUID());
    }

    public static void start(ServerPlayer player, OpNet.RecStart msg) {
        if (player == null) {
            return;
        }
        if (BY_PLAYER.containsKey(player.getUUID())) {
            stop(player);
        }
        if (PlaySessions.activeOnVehicle(msg.vehicle())) {
            msg(player, "这台车正在无人复刻，先等它跑完或按 F7 停下");
            return;
        }
        ServerLevel level = player.serverLevel();
        Entity entity = level.getEntity(msg.vehicle());
        if (!(entity instanceof PickupTruckEntity truck) || truck.isRemoved()) {
            msg(player, "找不到那台车，先上车再按 F8");
            return;
        }
        if (truck.seatOf(player) != 0) {
            msg(player, "要坐在 0 号驾驶位才能录制");
            return;
        }
        if (truck.devPhysics() == null) {
            msg(player, "车辆物理还没就绪，过一秒再按");
            return;
        }
        if (msg.wheels() <= 0) {
            msg(player, "这台车没有轮子数据，录不了整车状态");
            return;
        }
        Session s = new Session();
        s.playerId = player.getUUID();
        s.vehicleId = msg.vehicle();
        s.level = level;
        s.clip.vehicle = BuiltInRegistries.ENTITY_TYPE.getKey(truck.getType()).toString();
        s.clip.uid = truck.getUUID().toString();
        s.clip.dim = level.dimension().location().toString();
        s.clip.wheels = msg.wheels();
        s.clip.x = msg.x();
        s.clip.y = msg.y();
        s.clip.z = msg.z();
        s.clip.yaw = msg.yaw();
        s.clip.created = System.currentTimeMillis();
        s.clip.id = "clip-" + s.clip.created;
        s.clip.name = Clip.defaultName(s.clip.created);
        net.minecraft.world.item.ItemStack held = ClipBinding.heldReplayItem(player);
        if (held != null) {
            java.util.UUID bound = ClipBinding.bound(held);
            if (bound == null) {
                ClipBinding.bind(held, truck);
                msg(player, "这段录完就归这个复刻器了（已绑定到这台车）");
            } else if (!bound.equals(truck.getUUID())) {
                msg(player, "手上的复刻器绑的是另一台车，这段照样录，但它放不了");
            }
        }
        s.lastX = msg.x();
        s.lastZ = msg.z();
        s.lastSample = level.getGameTime();
        BY_PLAYER.put(player.getUUID(), s);
        msg(player, "● 开始录制整车状态（" + s.clip.wheels + " 轮 · 上限 "
                + Clip.clockOf(OpConfig.maxTicks()) + "），再按 F8 结束");
    }

    public static void sample(ServerPlayer player, byte[] frame) {
        if (player == null || frame == null) {
            return;
        }
        Session s = BY_PLAYER.get(player.getUUID());
        if (s == null) {
            return;
        }
        if (s.ticks >= OpConfig.maxTicks()) {
            finish(player, s, "到达时长上限");
            return;
        }
        if (frame.length != Snapshot.bytes(s.clip.wheels)) {
            return;
        }
        Entity entity = s.level.getEntity(s.vehicleId);
        if (!(entity instanceof PickupTruckEntity truck) || truck.isRemoved()) {
            finish(player, s, "车辆不在了");
            return;
        }
        s.data.write(frame, 0, frame.length);
        s.ticks++;
        s.lastSample = s.level.getGameTime();
        double dx = truck.getX() - s.lastX;
        double dz = truck.getZ() - s.lastZ;
        double step = Math.sqrt(dx * dx + dz * dz);
        if (step < 50.0) {
            s.distance += step;
        }
        s.speed = step * 20.0 * 3.6;
        s.lastX = truck.getX();
        s.lastZ = truck.getZ();
    }

    public static void stop(ServerPlayer player) {
        if (player == null) {
            return;
        }
        Session s = BY_PLAYER.get(player.getUUID());
        if (s != null) {
            finish(player, s, "结束录制");
        }
    }

    private static void finish(ServerPlayer player, Session s, String reason) {
        BY_PLAYER.remove(s.playerId);
        Clip c = s.clip;
        c.frames = s.ticks;
        c.data = s.data.toByteArray();
        c.distance = s.distance;
        if (s.ticks < MIN_TICKS) {
            msg(player, "只录到 " + s.ticks + " 刻，太短，已丢弃");
            return;
        }
        if (ClipStore.save(player.getServer(), c) != null) {
            msg(player, "已保存整车状态：" + c.name + " · " + c.clock() + " · "
                    + Math.round(c.distance) + " 格 · " + c.frames + " 帧（" + reason + "）");
        } else {
            msg(player, "保存失败，看看服务端日志");
        }
    }

    /** 服务端每刻检查：人下车、车没了、客户端断流都算收尾。 */
    public static void tickServer(MinecraftServer server) {
        if (BY_PLAYER.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<UUID, Session>> it = BY_PLAYER.entrySet().iterator();
        while (it.hasNext()) {
            Session s = it.next().getValue();
            ServerPlayer player = server.getPlayerList().getPlayer(s.playerId);
            if (player == null) {
                it.remove();
                continue;
            }
            Entity entity = s.level.getEntity(s.vehicleId);
            if (!(entity instanceof PickupTruckEntity truck) || truck.isRemoved()) {
                it.remove();
                msg(player, "录制中止：车辆不在了");
                continue;
            }
            if (truck.getControllingPassenger() != player) {
                finish(player, s, "已离开驾驶位");
                continue;
            }
            if (s.level.getGameTime() - s.lastSample > STALL_TICKS) {
                finish(player, s, "客户端断流");
                continue;
            }
            if (--s.statusCooldown <= 0) {
                s.statusCooldown = 4;
                OpNet.toPlayer(player, new OpNet.Status(truck.getId(), OpNet.Status.PHASE_REC,
                        s.clip.name, 0, 0, false, (float) s.speed, 0.0f, (float) s.distance, s.ticks));
            }
        }
    }

    public static void delete(ServerPlayer player, UUID vehicle, String id) {
        if (player == null) {
            return;
        }
        if (ClipStore.delete(player.getServer(), id)) {
            msg(player, "已删除这段复刻");
        }
        sendList(player, vehicle);
    }

    /** GUI 列表：只给这台车的片段。 */
    public static void sendList(ServerPlayer player, UUID vehicle) {
        if (player == null) {
            return;
        }
        java.util.List<Clip> out = new java.util.ArrayList<>();
        String want = vehicle == null ? "" : vehicle.toString();
        for (Clip c : ClipStore.list(player.getServer())) {
            if (want.isEmpty() || c.uid.equals(want)) {
                out.add(c);
            }
        }
        OpNet.toPlayer(player, new OpNet.ModeState(PlayerModes.selfDrive(player.getUUID())));
        OpNet.toPlayer(player, OpNet.ClipList.of(out));
    }

    static void msg(ServerPlayer player, String text) {
        if (player != null) {
            player.sendSystemMessage(Component.literal("[复刻] " + text));
        }
    }
}
