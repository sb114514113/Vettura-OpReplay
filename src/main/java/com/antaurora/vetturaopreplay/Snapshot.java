package com.antaurora.vetturaopreplay;

import com.antaurora.vettura.vehicle.PickupTruckEntity;
import com.antaurora.vettura.vehicle.physics.Drivetrain;
import com.antaurora.vettura.vehicle.physics.VehiclePhysics;
import com.antaurora.vettura.vehicle.physics.VehicleState;
import java.nio.ByteBuffer;

/**
 * 整车状态快照：一刻一份，录的是车，不是按键。
 *
 * <p>内容：
 * <ul>
 *   <li>物理：位置、四元数朝向、线速度、角速度、转向角、每只轮的悬挂行程 / 轮速 / 转角；</li>
 *   <li>动力总成：转速、挡位、离合、踏板、换挡剩余、四驱、低速挡、点火、水温、油耗、功率、电机；</li>
 *   <li>车体：油箱余量、灯光位。</li>
 * </ul>
 */
public final class Snapshot {

    public static final int HEAD = 57;
    public static final int DRIVE = 49;
    public static final int TAIL = 5;

    public final VehicleState state;
    public final float[] spin;
    public final int fuel;
    public final int lamps;

    public Snapshot(VehicleState state, float[] spin, int fuel, int lamps) {
        this.state = state;
        this.spin = spin;
        this.fuel = fuel;
        this.lamps = lamps;
    }

    /** 每帧字节数：头部 + 轮子 12 字节 + 动力总成 + 车体。 */
    public static int bytes(int wheels) {
        return HEAD + DRIVE + TAIL + 12 * wheels;
    }

    /** 从车上抄一份。 */
    public static Snapshot of(PickupTruckEntity truck, VehiclePhysics physics) {
        VehicleState state = physics.capture();
        float[] spin = new float[physics.spin.length];
        for (int i = 0; i < spin.length; i++) {
            spin[i] = (float) physics.spin[i];
        }
        return new Snapshot(state, spin, truck.fuel(), truck.lamps());
    }

    /**
     * 把快照盖回车上。
     *
     * @param seed true 时连油箱和灯光一起还原（只在第一帧做，之后让油自己烧、灯自己算）
     */
    public void applyTo(PickupTruckEntity truck, VehiclePhysics physics, boolean seed) {
        if (state == null || !state.finite()) {
            return;
        }
        physics.apply(state);
        physics.asleep = false;
        if (spin.length > 0 && spin.length == physics.spin.length) {
            for (int i = 0; i < spin.length; i++) {
                physics.spin[i] = spin[i];
            }
        }
        if (seed) {
            if (truck.fuel() != fuel) {
                truck.setFuel(fuel);
            }
            if (truck.lamps() != lamps) {
                truck.devLamps(lamps);
            }
        }
    }

    /* ------------------------------------------------------------ 编解码 */

    public static byte[] encode(Snapshot s, int wheels) {
        ByteBuffer b = ByteBuffer.allocate(bytes(wheels));
        VehicleState st = s.state;
        b.put((byte) (st.asleep() ? 1 : 0));
        b.putFloat((float) st.x());
        b.putFloat((float) st.y());
        b.putFloat((float) st.z());
        b.putFloat(st.qx());
        b.putFloat(st.qy());
        b.putFloat(st.qz());
        b.putFloat(st.qw());
        b.putFloat(st.vx());
        b.putFloat(st.vy());
        b.putFloat(st.vz());
        b.putFloat(st.wx());
        b.putFloat(st.wy());
        b.putFloat(st.wz());
        b.putFloat(st.steer());
        float[] travel = st.travel();
        for (int i = 0; i < wheels; i++) {
            b.putFloat(i < travel.length ? travel[i] : 0.0f);
        }
        float[] rate = st.spinRate();
        for (int i = 0; i < wheels; i++) {
            b.putFloat(i < rate.length ? rate[i] : 0.0f);
        }
        for (int i = 0; i < wheels; i++) {
            b.putFloat(i < s.spin.length ? s.spin[i] : 0.0f);
        }
        Drivetrain.State d = st.drive();
        int flags = 0;
        if (d.running()) {
            flags |= 1;
        }
        if (d.locked()) {
            flags |= 2;
        }
        if (d.fourWheel()) {
            flags |= 4;
        }
        if (d.low()) {
            flags |= 8;
        }
        if (d.autoShift()) {
            flags |= 16;
        }
        if (d.engineOn()) {
            flags |= 32;
        }
        b.put((byte) flags);
        b.putFloat(d.omega());
        b.put(d.gear());
        b.putFloat(d.clutch());
        b.putFloat(d.pedal());
        b.put(d.shiftTarget());
        b.putFloat(d.shiftLeft());
        b.putFloat(d.shiftTotal());
        b.put(d.ignition());
        b.putFloat(d.ignitionTime());
        b.putFloat(d.coolant());
        b.putFloat(d.fuelFlow());
        b.putFloat(d.manualHold());
        b.putFloat(d.power());
        b.put(d.mode());
        b.putFloat(d.motorKw());
        b.putInt(s.fuel);
        b.put((byte) s.lamps);
        return b.array();
    }

    public static Snapshot decode(byte[] data, int off, int wheels) {
        int need = bytes(wheels);
        if (off < 0 || off + need > data.length) {
            return null;
        }
        ByteBuffer b = ByteBuffer.wrap(data, off, need);
        boolean asleep = b.get() != 0;
        double x = b.getFloat();
        double y = b.getFloat();
        double z = b.getFloat();
        float qx = b.getFloat();
        float qy = b.getFloat();
        float qz = b.getFloat();
        float qw = b.getFloat();
        float vx = b.getFloat();
        float vy = b.getFloat();
        float vz = b.getFloat();
        float wx = b.getFloat();
        float wy = b.getFloat();
        float wz = b.getFloat();
        float steer = b.getFloat();
        float[] travel = new float[wheels];
        for (int i = 0; i < wheels; i++) {
            travel[i] = b.getFloat();
        }
        float[] rate = new float[wheels];
        for (int i = 0; i < wheels; i++) {
            rate[i] = b.getFloat();
        }
        float[] spin = new float[wheels];
        for (int i = 0; i < wheels; i++) {
            spin[i] = b.getFloat();
        }
        int flags = b.get() & 0xFF;
        float omega = b.getFloat();
        byte gear = b.get();
        float clutch = b.getFloat();
        float pedal = b.getFloat();
        byte shiftTarget = b.get();
        float shiftLeft = b.getFloat();
        float shiftTotal = b.getFloat();
        byte ignition = b.get();
        float ignitionTime = b.getFloat();
        float coolant = b.getFloat();
        float fuelFlow = b.getFloat();
        float manualHold = b.getFloat();
        float power = b.getFloat();
        byte mode = b.get();
        float motorKw = b.getFloat();
        int fuel = b.getInt();
        int lamps = b.get() & 0xFF;
        Drivetrain.State drive = new Drivetrain.State(
                (flags & 1) != 0, omega, gear, clutch, (flags & 2) != 0, pedal, shiftTarget,
                shiftLeft, shiftTotal, (flags & 4) != 0, (flags & 8) != 0, ignition,
                ignitionTime, coolant, fuelFlow, manualHold, (flags & 16) != 0, power,
                (flags & 32) != 0, mode, motorKw);
        VehicleState state = new VehicleState(x, y, z, qx, qy, qz, qw, vx, vy, vz, wx, wy, wz,
                steer, travel, rate, asleep, drive);
        return new Snapshot(state, spin, fuel, lamps);
    }
}
