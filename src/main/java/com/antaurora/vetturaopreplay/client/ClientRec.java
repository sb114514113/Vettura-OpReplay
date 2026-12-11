package com.antaurora.vetturaopreplay.client;

import com.antaurora.vettura.vehicle.PickupTruckEntity;
import com.antaurora.vettura.vehicle.physics.VehiclePhysics;
import com.antaurora.vetturaopreplay.Snapshot;
import com.antaurora.vetturaopreplay.net.OpNet;
import java.util.ArrayDeque;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

/**
 * 录制端：每一刻把整台车的状态打包发上去。
 *
 * <p>录的是「车现在是什么样」——位置、朝向、速度、角速度、转向、轮速/轮角、动力总成、油量、灯光，
 * 回放时原样盖回车上，所以速度这些东西是对得上的。
 */
public final class ClientRec {

    private static final ArrayDeque<byte[]> PENDING = new ArrayDeque<>();

    private static UUID vehicle;
    private static int wheels;
    private static int sent;
    private static long startedAt;

    private ClientRec() {
    }

    public static boolean active() {
        return vehicle != null;
    }

    /** 物理每跑完一步调一次（只收自己开的那台车）。 */
    public static void capture(PickupTruckEntity truck, Snapshot snapshot) {
        UUID v = vehicle;
        if (v == null || !v.equals(truck.getUUID()) || wheels <= 0 || snapshot == null) {
            return;
        }
        if (PENDING.size() >= 8) {
            return;
        }
        PENDING.addLast(Snapshot.encode(snapshot, wheels));
    }

    public static void toggle() {
        if (active()) {
            stop();
        } else {
            start();
        }
    }

    private static void start() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) {
            return;
        }
        if (!(player.getVehicle() instanceof PickupTruckEntity truck)) {
            hint("先坐到驾驶位，再按 F8 开始录制");
            return;
        }
        if (truck.seatOf(player) != 0) {
            hint("要坐在 0 号驾驶位才能录制");
            return;
        }
        VehiclePhysics p = truck.devPhysics();
        if (p == null) {
            hint("车辆物理还没就绪，过一秒再按");
            return;
        }
        if (mc.getConnection() == null) {
            return;
        }
        PENDING.clear();
        sent = 0;
        startedAt = System.currentTimeMillis();
        vehicle = truck.getUUID();
        wheels = p.travel.length;
        OpNet.toServer(new OpNet.RecStart(truck.getUUID(), truck.getX(), truck.getY(), truck.getZ(),
                truck.getYRot(), wheels));
        hint("● 正在录制整车状态，再按 F8 结束");
    }

    public static void stop() {
        if (vehicle == null) {
            return;
        }
        flush();
        vehicle = null;
        PENDING.clear();
        OpNet.toServer(new OpNet.RecStop());
    }

    public static void tick() {
        if (vehicle == null) {
            return;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || !(player.getVehicle() instanceof PickupTruckEntity truck)
                || !vehicle.equals(truck.getUUID()) || truck.seatOf(player) != 0) {
            stop();
            return;
        }
        flush();
    }

    private static void flush() {
        while (!PENDING.isEmpty()) {
            OpNet.toServer(new OpNet.RecSample(PENDING.pollFirst()));
            sent++;
        }
    }

    public static int ticks() {
        return sent;
    }

    private static void hint(String text) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            player.displayClientMessage(Component.literal("[复刻] " + text), true);
        }
    }
}
