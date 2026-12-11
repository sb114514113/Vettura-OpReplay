package com.antaurora.vetturaopreplay;

import com.antaurora.vettura.vehicle.PickupTruckEntity;
import com.antaurora.vettura.vehicle.physics.VehiclePhysics;
import com.antaurora.vetturaopreplay.net.OpNet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

/**
 * 服务端回放：把录好的整车状态逐刻盖回车上。
 *
 * <p>两种跑法：
 * <ul>
 *   <li><b>无人回放</b>——驾驶位空着，服务端每刻把快照盖进去（mixin 注入在 physics.tick 的 RETURN）；</li>
 *   <li><b>自己复刻驾驶</b>——玩家自己坐进驾驶位（要先在聊天框说一句），这时车由他的客户端跑物理，
 *       所以快照按需流给他、由他在本地盖上，服务端只盯着进度。</li>
 * </ul>
 */
public final class PlaySessions {

    private static final Map<UUID, Session> BY_VEHICLE = new HashMap<>();
    private static final int STALL_TICKS = 40;
    private static final int DRIVER_STALL = 120;
    private static final int CHUNK = 100;
    private static final double NOTIFY_RADIUS = 64.0;
    private static final Random RAND = new Random();

    private PlaySessions() {
    }

    static final class Session {
        UUID vehicleId;
        ServerLevel level;
        Clip clip;
        int idx;
        int tail = -1;
        boolean finishing;
        boolean loop;
        boolean seeded;
        int elapsed;
        double speed;
        double travelled;
        double lastX;
        double lastZ;
        double msgX;
        double msgY;
        double msgZ;
        long lastVehicleTick;
        int statusCooldown;

        ServerPlayer driver;
        long playId;
        int streamed;
        long lastProgAt;
    }

    public static boolean activeOnVehicle(UUID id) {
        return BY_VEHICLE.containsKey(id);
    }

    /* ------------------------------------------------------------ 启停 */

    /** 右键车辆：认车绑定，再打开这台车的复刻界面。 */
    public static void openGui(ServerPlayer player, ItemStack stack) {
        if (player == null) {
            return;
        }
        PickupTruckEntity truck = targetTruck(player);
        if (truck == null) {
            msg(player, "身边 " + OpConfig.pickRadius() + " 格内没有车，靠近点再右键");
            return;
        }
        if (stack != null && !ensureBound(player, stack, truck)) {
            return;
        }
        OpNet.toPlayer(player, new OpNet.OpenGui(truck.getUUID(), truck.getName().getString()));
        OpNet.toPlayer(player, new OpNet.ModeState(PlayerModes.selfDrive(player.getUUID())));
        RecSessions.sendList(player, truck.getUUID());
    }

    /** 潜行右键：不开界面，直接放这台车离得最近的节点。 */
    public static void quickPlay(ServerPlayer player, ItemStack stack) {
        if (player == null || stack == null) {
            return;
        }
        PickupTruckEntity truck = targetTruck(player);
        if (truck == null) {
            msg(player, "身边 " + OpConfig.pickRadius() + " 格内没有可用的车（驾驶位要空着，别的座位随意）");
            return;
        }
        if (!ensureBound(player, stack, truck)) {
            return;
        }
        Clip c = nearestOf(player.serverLevel(), truck);
        if (c == null) {
            msg(player, "这台车还没有复刻节点。坐进驾驶位按 F8 录一段，录制起点就是节点");
            return;
        }
        double dist = horizontal(truck.getX(), truck.getZ(), c.x, c.z);
        int radius = OpConfig.nodeRadius();
        if (radius > 0 && dist > radius) {
            msg(player, "「" + c.name + "」的节点在 " + bearing(c.x - truck.getX(), c.z - truck.getZ())
                    + " 方向 " + Math.round(dist) + " 格外，先把车开进 " + radius + " 格再按");
            return;
        }
        startAt(player, truck, c, false);
    }

    /** 复刻器绑车：没绑就绑上，绑的是别的车就看原来那台还在不在。 */
    private static boolean ensureBound(ServerPlayer player, ItemStack stack, PickupTruckEntity truck) {
        UUID bound = ClipBinding.bound(stack);
        if (bound == null) {
            ClipBinding.bind(stack, truck);
            msg(player, "这个复刻器归「" + truck.getName().getString() + "」了，以后它只放这台车");
            return true;
        }
        if (bound.equals(truck.getUUID())) {
            return true;
        }
        Entity old = player.serverLevel().getEntity(bound);
        if (old instanceof PickupTruckEntity) {
            msg(player, "这个复刻器绑的是「" + ClipBinding.boundName(stack) + "」，不是眼前这台");
            return false;
        }
        ClipBinding.bind(stack, truck);
        msg(player, "原来绑的那台车找不到了，已改绑到这台");
        return true;
    }

    /** GUI 里点 ▶ / ↻：只认界面打开时那台车。 */
    public static boolean startOnVehicle(ServerPlayer player, UUID vehicleId, String clipId, boolean loop) {
        if (player == null || player.getServer() == null || vehicleId == null) {
            return false;
        }
        Entity e = player.serverLevel().getEntity(vehicleId);
        if (!(e instanceof PickupTruckEntity truck) || truck.isRemoved()) {
            msg(player, "车不在了，重新右键一次");
            return false;
        }
        double reach = OpConfig.pickRadius() + 16.0;
        if (truck.distanceToSqr(player) > reach * reach) {
            msg(player, "离那台车太远了");
            return false;
        }
        Clip c = ClipStore.byId(player.getServer(), clipId);
        if (c == null) {
            msg(player, "找不到这段复刻：" + clipId);
            return false;
        }
        return startAt(player, truck, c, loop);
    }

    /** GUI 里的「接管」：停掉这台车。 */
    public static void stopOnVehicle(ServerPlayer player, UUID vehicleId) {
        if (player == null || vehicleId == null) {
            return;
        }
        Session s = BY_VEHICLE.get(vehicleId);
        if (s == null) {
            msg(player, "这台车现在没在复刻");
            return;
        }
        stopSession(s, "你接管了，复刻结束");
    }

    private static Clip nearestOf(ServerLevel level, PickupTruckEntity truck) {
        UUID self = truck.getUUID();
        Clip best = null;
        double bd = Double.MAX_VALUE;
        String dim = level.dimension().location().toString();
        for (Clip c : ClipStore.list(level.getServer())) {
            if (!c.dim.isEmpty() && !c.dim.equals(dim)) {
                continue;
            }
            if (!c.uid.isEmpty() && !c.uid.equals(self.toString())) {
                continue;
            }
            double dx = c.x - truck.getX();
            double dz = c.z - truck.getZ();
            double d = dx * dx + dz * dz;
            if (d < bd) {
                bd = d;
                best = c;
            }
        }
        return best;
    }

    public static boolean startAt(ServerPlayer player, PickupTruckEntity truck, Clip c, boolean loop) {
        ServerLevel level = (ServerLevel) truck.level();
        if (!c.dim.isEmpty() && !c.dim.equals(level.dimension().location().toString())) {
            msg(player, "这段是在 " + c.dim + " 录的，请到那个维度再放");
            return false;
        }
        ItemStack held = ClipBinding.heldReplayItem(player);
        if (held != null) {
            UUID bound = ClipBinding.bound(held);
            if (bound == null) {
                ClipBinding.bind(held, truck);
                msg(player, "这个复刻器归「" + truck.getName().getString() + "」了");
            } else if (!bound.equals(truck.getUUID())) {
                msg(player, "这个复刻器绑的是「" + ClipBinding.boundName(held) + "」，只认那一台车");
                return false;
            }
        }
        if (c.uid.isEmpty()) {
            msg(player, "这段是旧格式录的，没有车辆绑定信息，重录一段");
            return false;
        }
        if (!c.uid.equals(truck.getUUID().toString())) {
            msg(player, "这段不是这台车录的（是另一台同型号的车），复刻器认车不认型号");
            return false;
        }
        String clipErr = checkClip(level, truck, c);
        if (clipErr != null) {
            msg(player, clipErr);
            return false;
        }

        ServerPlayer driver = null;
        if (truck.seated(0)) {
            Entity occ = truck.getControllingPassenger();
            if (!(occ instanceof ServerPlayer dp)) {
                msg(player, "驾驶位有人，让开一下");
                return false;
            }
            if (!PlayerModes.selfDrive(dp.getUUID())) {
                msg(player, "驾驶位得空着才能复刻（先在聊天框说「我要自己复刻驾驶」才能自己坐进去）");
                return false;
            }
            if (!ClipBinding.gripping(dp)) {
                msg(player, "自己复刻驾驶得先把方向盘握住（坐进去右键那个盘），再开");
                return false;
            }
            driver = dp;
        }

        double dist = horizontal(truck.getX(), truck.getZ(), c.x, c.z);
        int radius = OpConfig.nodeRadius();
        if (radius > 0 && dist > radius) {
            msg(player, "还没到节点：差 " + Math.round(dist) + " 格（要求 " + radius + " 格内，"
                    + bearing(c.x - truck.getX(), c.z - truck.getZ()) + " 方向）");
            return false;
        }
        VehiclePhysics p = truck.devPhysics();
        if (p == null) {
            msg(player, "车辆物理还没就绪，等一下再试");
            return false;
        }

        Session old = BY_VEHICLE.remove(truck.getUUID());
        if (old != null) {
            stopSession(old, null);
        }
        Session s = new Session();
        s.vehicleId = truck.getUUID();
        s.level = level;
        s.clip = c;
        s.loop = loop;
        s.msgX = truck.getX();
        s.msgY = truck.getY();
        s.msgZ = truck.getZ();
        s.lastVehicleTick = level.getGameTime();
        s.lastProgAt = level.getGameTime();
        BY_VEHICLE.put(s.vehicleId, s);
        if (OpConfig.autoAlign()) {
            align(truck, c);
        }
        s.lastX = truck.getX();
        s.lastZ = truck.getZ();

        if (driver != null) {
            beginDriver(s, driver, 0);
            msg(player, "▶ 自己复刻驾驶：" + c.name + " · " + c.clock() + " · " + c.frames + " 帧"
                    + (driver == player ? "" : "（" + driver.getGameProfile().getName() + " 坐进去）"));
        } else {
            msg(player, "▶ 回放整车状态：" + c.name + " · " + c.clock() + " · " + c.frames + " 帧 · "
                    + Math.round(c.distance) + " 格" + (loop ? " · 循环" : ""));
        }
        return true;
    }

    /** 除座位以外的硬条件：维度、报废、轮数、帧数。 */
    private static String checkClip(ServerLevel level, PickupTruckEntity truck, Clip c) {
        if (!c.dim.isEmpty() && !c.dim.equals(level.dimension().location().toString())) {
            return "这段是在 " + c.dim + " 录的，请到那个维度再放";
        }
        if (truck.damage().wrecked()) {
            return "这台车已经报废了，先修一下";
        }
        VehiclePhysics p = truck.devPhysics();
        if (p == null) {
            return "车辆物理还没就绪，等一下再试";
        }
        if (c.wheels != p.travel.length) {
            return "这段是 " + c.wheels + " 轮的车录的，眼前这台是 " + p.travel.length + " 轮，对不上";
        }
        if (c.frames <= 0) {
            return "这段是空的";
        }
        return null;
    }

    /* ------------------------------------------------------------ 自己复刻驾驶 */

    private static void beginDriver(Session s, ServerPlayer driver, int from) {
        s.driver = driver;
        s.playId = RAND.nextLong();
        s.streamed = from;
        s.idx = Math.max(s.idx, from);
        s.lastProgAt = s.level.getGameTime();
        Entity e = s.level.getEntity(s.vehicleId);
        OpNet.toPlayer(driver, new OpNet.PlayMeta(s.playId, e == null ? -1 : e.getId(),
                s.clip.wheels, s.clip.frames, from, s.clip.name));
    }

    private static void endDriver(Session s, boolean tell) {
        if (s.driver != null && tell) {
            OpNet.toPlayer(s.driver, new OpNet.PlayEnd(s.playId));
        }
        if (s.driver != null) {
            PlayerModes.disarm(s.driver.getUUID());
            OpNet.toPlayer(s.driver, new OpNet.ModeState(false));
        }
        s.driver = null;
        s.playId = 0L;
        s.seeded = false;
    }

    public static void onFrameReq(ServerPlayer player, long playId, int from) {
        Session s = find(playId);
        if (s == null || s.driver == null || !s.driver.getUUID().equals(player.getUUID())) {
            return;
        }
        if (from < 0 || from >= s.clip.frames) {
            return;
        }
        int count = Math.min(CHUNK, s.clip.frames - from);
        int fb = Snapshot.bytes(s.clip.wheels);
        byte[] data = new byte[count * fb];
        System.arraycopy(s.clip.data, from * fb, data, 0, data.length);
        OpNet.toPlayer(player, new OpNet.FrameChunk(playId, from, count, data));
        s.streamed = Math.max(s.streamed, from + count);
        s.idx = Math.max(s.idx, from);
        s.lastProgAt = s.level.getGameTime();
    }

    public static void onPlayDone(ServerPlayer player, long playId) {
        Session s = find(playId);
        if (s == null || s.driver == null || !s.driver.getUUID().equals(player.getUUID())) {
            return;
        }
        stopSession(s, "自己复刻驾驶完成");
    }

    private static Session find(long playId) {
        for (Session s : BY_VEHICLE.values()) {
            if (s.playId != 0L && s.playId == playId) {
                return s;
            }
        }
        return null;
    }

    /* ------------------------------------------------------------ 中止 */

    /** 聊天框「我要接管」：把这个玩家正在看/坐的那段停掉。 */
    public static boolean stopForPlayer(ServerPlayer player, String reason) {
        if (player == null) {
            return false;
        }
        Session best = null;
        for (Session s : BY_VEHICLE.values()) {
            if (s.level != player.serverLevel()) {
                continue;
            }
            if (s.driver != null && s.driver.getUUID().equals(player.getUUID())) {
                best = s;
                break;
            }
            Entity e = s.level.getEntity(s.vehicleId);
            if (e != null && player.getVehicle() == e) {
                best = s;
                break;
            }
            if (best == null) {
                double pd = (player.getX() - s.msgX) * (player.getX() - s.msgX)
                        + (player.getZ() - s.msgZ) * (player.getZ() - s.msgZ);
                if (pd <= 64.0 * 64.0) {
                    best = s;
                }
            }
        }
        if (best == null) {
            return false;
        }
        stopSession(best, reason);
        return true;
    }

    public static void stopNear(ServerPlayer player) {
        if (!stopForPlayer(player, "手动中止")) {
            msg(player, "附近没有正在复刻的车");
        }
    }

    /* ------------------------------------------------------------ 物理钩子 */

    public static void beforeVehicleTick(PickupTruckEntity truck) {
        if (BY_VEHICLE.isEmpty()) {
            return;
        }
        Session s = BY_VEHICLE.get(truck.getUUID());
        if (s == null) {
            return;
        }
        VehiclePhysics p = truck.devPhysics();
        if (p == null) {
            return;
        }
        if (s.driver == null && p.asleep) {
            p.wake();
        }
        s.lastVehicleTick = truck.level().getGameTime();
    }

    /** 一步物理算完：把这一帧的整车状态盖回去。 */
    public static void afterStep(PickupTruckEntity truck, VehiclePhysics physics) {
        if (BY_VEHICLE.isEmpty()) {
            return;
        }
        Session s = BY_VEHICLE.get(truck.getUUID());
        if (s == null || s.clip == null || s.driver != null) {
            return;
        }
        if (s.idx >= s.clip.frames) {
            return;
        }
        Snapshot snap = s.clip.snapshot(s.idx);
        if (snap == null) {
            s.idx++;
            s.elapsed++;
            return;
        }
        snap.applyTo(truck, physics, !s.seeded);
        s.seeded = true;
        s.idx++;
        s.elapsed++;
    }

    public static void afterVehicleTick(PickupTruckEntity truck) {
        if (BY_VEHICLE.isEmpty()) {
            return;
        }
        Session s = BY_VEHICLE.get(truck.getUUID());
        if (s == null) {
            return;
        }
        s.msgX = truck.getX();
        s.msgY = truck.getY();
        s.msgZ = truck.getZ();
        double dx = truck.getX() - s.lastX;
        double dz = truck.getZ() - s.lastZ;
        double step = Math.sqrt(dx * dx + dz * dz);
        if (step < 50.0) {
            s.travelled += step;
        }
        s.speed = step * 20.0 * 3.6;
        s.lastX = truck.getX();
        s.lastZ = truck.getZ();

        if (s.driver != null) {
            tickDriver(s, truck);
            if (--s.statusCooldown <= 0) {
                s.statusCooldown = 4;
                broadcast(truck, s);
            }
            return;
        }

        if (truck.seated(0)) {
            Entity occ = truck.getControllingPassenger();
            if (occ instanceof ServerPlayer dp && PlayerModes.selfDrive(dp.getUUID())
                    && ClipBinding.gripping(dp)) {
                beginDriver(s, dp, s.idx);
                msg(dp, "▶ 换成你自己坐进去跑这段（手握方向盘，别乱踩）");
                return;
            }
            stopSession(s, "有人坐进了驾驶位，无人复刻中止");
            return;
        }
        if (s.idx >= s.clip.frames) {
            if (s.loop) {
                align(truck, s.clip);
                s.idx = 0;
                s.tail = -1;
                s.finishing = false;
                s.seeded = false;
                s.elapsed = 0;
                s.travelled = 0.0;
                s.lastX = truck.getX();
                s.lastZ = truck.getZ();
            } else if (!s.finishing) {
                s.finishing = true;
                s.tail = Math.max(1, OpConfig.tailTicks());
            } else if (--s.tail <= 0) {
                stopSession(s, "复刻完成");
                return;
            }
        }
        if (--s.statusCooldown <= 0) {
            s.statusCooldown = 4;
            broadcast(truck, s);
        }
    }

    private static void tickDriver(Session s, PickupTruckEntity truck) {
        ServerPlayer d = s.driver;
        if (d == null) {
            return;
        }
        if (d.isRemoved() || d.getVehicle() != truck) {
            endDriver(s, true);
            if (truck.seated(0)) {
                stopSession(s, "坐回别的座位了，自己复刻驾驶结束");
            }
            return;
        }
        if (!ClipBinding.gripping(d)) {
            stopSession(s, "松开方向盘，自己复刻驾驶中止");
            return;
        }
        if (s.level.getGameTime() - s.lastProgAt > DRIVER_STALL) {
            stopSession(s, "自己复刻驾驶卡住了（客户端没有推进）");
        }
    }

    public static void tickServer(MinecraftServer server) {
        if (BY_VEHICLE.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<UUID, Session>> it = BY_VEHICLE.entrySet().iterator();
        while (it.hasNext()) {
            Session s = it.next().getValue();
            if (s.level.getGameTime() - s.lastVehicleTick > STALL_TICKS) {
                it.remove();
                endDriver(s, true);
                Entity e = s.level.getEntity(s.vehicleId);
                if (e instanceof PickupTruckEntity truck) {
                    VehiclePhysics p = truck.devPhysics();
                    if (p != null) {
                        p.drivetrain.running = false;
                        p.wake();
                    }
                }
                msgNear(s.level, s.msgX, s.msgY, s.msgZ, "■ 回放中断：车所在区块没在加载");
            }
        }
    }

    /* ------------------------------------------------------------ 工具 */

    /** 谁在开这段：坐在驾驶位且被允许的玩家优先，否则找身边空驾驶位的车。 */
    private static PickupTruckEntity targetTruck(ServerPlayer player) {
        Entity ride = player.getVehicle();
        if (ride instanceof PickupTruckEntity t && !t.isRemoved()) {
            return t;
        }
        return nearest(player.serverLevel(), player, OpConfig.pickRadius());
    }

    private static PickupTruckEntity nearest(ServerLevel level, ServerPlayer player, double radius) {
        PickupTruckEntity best = null;
        double bd = Double.MAX_VALUE;
        for (PickupTruckEntity t : level.getEntitiesOfClass(PickupTruckEntity.class,
                player.getBoundingBox().inflate(radius))) {
            if (t.isRemoved() || t.seated(0)) {
                continue;
            }
            double d = t.distanceToSqr(player);
            if (d < bd) {
                bd = d;
                best = t;
            }
        }
        return best;
    }

    /** 把车摆回节点（位置、朝向）。速度不用管，第一帧状态会带过来。 */
    private static void align(PickupTruckEntity truck, Clip c) {
        VehiclePhysics p = truck.devPhysics();
        if (p == null) {
            return;
        }
        truck.setDeltaMovement(0.0, 0.0, 0.0);
        truck.setPos(c.x, c.y, c.z);
        truck.setYRot(c.yaw);
        truck.setYHeadRot(c.yaw);
        p.reset(c.x, c.y, c.z, c.yaw);
        p.wake();
    }

    private static void stopSession(Session s, String reason) {
        BY_VEHICLE.remove(s.vehicleId);
        endDriver(s, true);
        Entity e = s.level.getEntity(s.vehicleId);
        if (e instanceof PickupTruckEntity truck) {
            VehiclePhysics p = truck.devPhysics();
            if (p != null) {
                p.drivetrain.running = false;
                p.wake();
            }
        }
        if (reason != null && s.clip != null) {
            msgNear(s.level, s.msgX, s.msgY, s.msgZ, "■ " + reason + " · " + s.clip.name
                    + " · 行驶 " + Math.round(s.travelled) + " 格 / " + Clip.clockOf(s.elapsed == 0
                    ? s.idx : s.elapsed));
        }
    }

    private static double horizontal(double x1, double z1, double x2, double z2) {
        double dx = x2 - x1;
        double dz = z2 - z1;
        return Math.sqrt(dx * dx + dz * dz);
    }

    private static String bearing(double dx, double dz) {
        double a = Math.toDegrees(Math.atan2(dz, dx));
        String[] names = {"东", "东南", "南", "西南", "西", "西北", "北", "东北"};
        int i = (int) Math.round(a / 45.0);
        return names[((i % 8) + 8) % 8];
    }

    private static double drift(PickupTruckEntity truck, Session s) {
        if (s.clip == null) {
            return 0.0;
        }
        Snapshot snap = s.clip.snapshot(Math.min(s.idx, s.clip.frames - 1));
        if (snap == null) {
            return 0.0;
        }
        return horizontal(truck.getX(), truck.getZ(), snap.state.x(), snap.state.z());
    }

    private static void broadcast(PickupTruckEntity truck, Session s) {
        OpNet.Status st = new OpNet.Status(truck.getId(), OpNet.Status.PHASE_PLAY, s.clip.name, s.idx,
                s.clip.frames, s.loop, (float) s.speed, (float) drift(truck, s), (float) s.travelled, 0);
        for (ServerPlayer p : s.level.players()) {
            if (p.distanceToSqr(truck) < NOTIFY_RADIUS * NOTIFY_RADIUS) {
                OpNet.toPlayer(p, st);
            }
        }
    }

    private static void msgNear(ServerLevel level, double x, double y, double z, String text) {
        for (ServerPlayer p : level.players()) {
            double dx = p.getX() - x;
            double dy = p.getY() - y;
            double dz = p.getZ() - z;
            if (dx * dx + dy * dy + dz * dz < NOTIFY_RADIUS * NOTIFY_RADIUS) {
                p.sendSystemMessage(Component.literal("[复刻] " + text));
            }
        }
    }

    static void msg(ServerPlayer player, String text) {
        if (player != null && !text.isEmpty()) {
            RecSessions.msg(player, text);
        }
    }
}
