package com.antaurora.vetturaopreplay;

import com.antaurora.vettura.vehicle.PickupTruckEntity;
import com.antaurora.vettura.vehicle.physics.VehiclePhysics;
import java.util.function.BiConsumer;

/**
 * 载具 tick 期间把「当前是哪台车」放进线程变量，好让物理钩子知道在给谁干活。
 *
 * <p>客户端在这里抄快照，服务端在这里把快照盖回去。
 */
public final class Hooks {

    private static final ThreadLocal<PickupTruckEntity> CURRENT = new ThreadLocal<>();

    /** 客户端装进来的录制探针，服务端为 null。 */
    public static volatile BiConsumer<PickupTruckEntity, Snapshot> capture;

    /** 客户端装进来的「自己复刻驾驶」本地回放：盖上了就返回 true。 */
    public static volatile PlayApply playApply;

    public interface PlayApply {
        boolean apply(PickupTruckEntity truck, VehiclePhysics physics);
    }

    private Hooks() {
    }

    public static void head(PickupTruckEntity truck) {
        CURRENT.set(truck);
        if (!truck.level().isClientSide()) {
            PlaySessions.beforeVehicleTick(truck);
        }
    }

    public static void tail(PickupTruckEntity truck) {
        try {
            if (!truck.level().isClientSide()) {
                PlaySessions.afterVehicleTick(truck);
            }
        } finally {
            CURRENT.remove();
        }
    }

    /** 一步物理算完之后。 */
    public static void afterStep(VehiclePhysics physics) {
        PickupTruckEntity truck = CURRENT.get();
        if (truck == null) {
            return;
        }
        if (truck.level().isClientSide()) {
            PlayApply a = playApply;
            if (a != null && a.apply(truck, physics)) {
                return;
            }
            BiConsumer<PickupTruckEntity, Snapshot> c = capture;
            if (c != null) {
                c.accept(truck, Snapshot.of(truck, physics));
            }
            return;
        }
        PlaySessions.afterStep(truck, physics);
    }
}
