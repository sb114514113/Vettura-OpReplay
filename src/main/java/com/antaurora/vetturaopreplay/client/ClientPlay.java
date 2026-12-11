package com.antaurora.vetturaopreplay.client;

import com.antaurora.vettura.vehicle.PickupTruckEntity;
import com.antaurora.vettura.vehicle.physics.VehiclePhysics;
import com.antaurora.vetturaopreplay.Snapshot;
import com.antaurora.vetturaopreplay.net.OpNet;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * 自己复刻驾驶时，回放跑在玩家自己的客户端上。
 *
 * <p>因为车里一坐人，物理就归本地客户端算了，服务端那套注入不会执行；所以服务端只把帧按需流过来，
 * 这边每跑完一步物理就把对应那一帧盖上，车照样按录像走，人坐在里面。
 */
public final class ClientPlay {

    private static final int CHUNK = 100;
    private static final int AHEAD = 60;

    private static long playId;
    private static int entityId = -1;
    private static int wheels;
    private static int frames;
    private static int next;
    private static int requestedTo;
    private static TreeMap<Integer, byte[]> chunks = new TreeMap<>();
    private static Snapshot lastSnap;

    private ClientPlay() {
    }

    public static boolean active() {
        return playId != 0L;
    }

    public static void onMeta(OpNet.PlayMeta m) {
        playId = m.playId();
        entityId = m.entityId();
        wheels = m.wheels();
        frames = m.frames();
        next = Math.max(0, m.from());
        requestedTo = next;
        chunks = new TreeMap<>();
        lastSnap = null;
        request(next);
    }

    public static void onChunk(OpNet.FrameChunk m) {
        if (m.playId() != playId || wheels <= 0) {
            return;
        }
        chunks.put(m.from(), m.data());
        requestedTo = Math.max(requestedTo, m.from() + m.count());
        prune();
    }

    public static void onEnd(long id) {
        if (id != playId) {
            return;
        }
        clear();
    }

    public static void clear() {
        playId = 0L;
        entityId = -1;
        frames = 0;
        next = 0;
        requestedTo = 0;
        chunks = new TreeMap<>();
        lastSnap = null;
    }

    /** 每跑完一步物理调一次；盖上了就返回 true，不让它再当录制样本。 */
    public static boolean apply(PickupTruckEntity truck, VehiclePhysics physics) {
        if (playId == 0L || truck.getId() != entityId) {
            return false;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || player.getVehicle() != truck) {
            return false;
        }
        int fb = Snapshot.bytes(wheels);
        Snapshot snap = decodeAt(next, fb);
        if (snap == null) {
            if (lastSnap != null) {
                lastSnap.applyTo(truck, physics, false);
            }
            request(next);
            return true;
        }
        snap.applyTo(truck, physics, false);
        lastSnap = snap;
        next++;
        if (next >= frames) {
            OpNet.toServer(new OpNet.PlayDone(playId));
        } else if (next + AHEAD > availableEnd()) {
            request(availableEnd());
        }
        prune();
        return true;
    }

    private static Snapshot decodeAt(int index, int fb) {
        Map.Entry<Integer, byte[]> e = chunks.floorEntry(index);
        if (e == null) {
            return null;
        }
        int off = (index - e.getKey()) * fb;
        if (off < 0 || off + fb > e.getValue().length) {
            return null;
        }
        return Snapshot.decode(e.getValue(), off, wheels);
    }

    private static int availableEnd() {
        if (chunks.isEmpty()) {
            return requestedTo;
        }
        Map.Entry<Integer, byte[]> last = chunks.lastEntry();
        return last.getKey() + last.getValue().length / Snapshot.bytes(wheels);
    }

    private static void request(int from) {
        if (playId == 0L || from >= frames || from < requestedTo) {
            return;
        }
        requestedTo = from + CHUNK;
        OpNet.toServer(new OpNet.FrameReq(playId, from));
    }

    private static void prune() {
        while (!chunks.isEmpty()) {
            Map.Entry<Integer, byte[]> first = chunks.firstEntry();
            int end = first.getKey() + first.getValue().length / Snapshot.bytes(wheels);
            if (end <= next) {
                chunks.pollFirstEntry();
            } else {
                break;
            }
        }
    }
}
