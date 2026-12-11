package com.antaurora.vetturaopreplay;

import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.Base64;
import java.util.Date;

/**
 * 一段复刻：整段就是「整车状态帧」的序列，一帧一刻。
 *
 * <p>元数据里的 x/y/z/yaw 是这段的<Node>节点</Node>（录制起点），回放前车要开回它附近。
 */
public final class Clip {

    public static final int VERSION = 5;

    public int version = VERSION;
    public String id = "";
    public String name = "";
    public String vehicle = "";
    /** 录这段的那台车（实体 UUID）：复刻器按它认车。 */
    public String uid = "";
    public String dim = "";
    public int wheels;
    public double x;
    public double y;
    public double z;
    public float yaw;
    public double distance;
    public int frames;
    public long created;
    public byte[] data = new byte[0];

    public transient Path file;

    public static Clip fromJson(JsonObject o) {
        Clip c = new Clip();
        c.version = o.has("version") ? o.get("version").getAsInt() : VERSION;
        c.id = o.has("id") ? o.get("id").getAsString() : "";
        c.name = o.has("name") ? o.get("name").getAsString() : "未命名";
        c.vehicle = o.has("vehicle") ? o.get("vehicle").getAsString() : "";
        c.uid = o.has("uid") ? o.get("uid").getAsString() : "";
        c.dim = o.has("dim") ? o.get("dim").getAsString() : "";
        c.wheels = o.has("wheels") ? o.get("wheels").getAsInt() : 0;
        c.x = o.has("x") ? o.get("x").getAsDouble() : 0.0;
        c.y = o.has("y") ? o.get("y").getAsDouble() : 0.0;
        c.z = o.has("z") ? o.get("z").getAsDouble() : 0.0;
        c.yaw = o.has("yaw") ? o.get("yaw").getAsFloat() : 0.0f;
        c.distance = o.has("distance") ? o.get("distance").getAsDouble() : 0.0;
        c.frames = o.has("frames") ? o.get("frames").getAsInt() : 0;
        c.created = o.has("created") ? o.get("created").getAsLong() : 0L;
        c.data = o.has("data") && !o.get("data").getAsString().isEmpty()
                ? Base64.getDecoder().decode(o.get("data").getAsString()) : new byte[0];
        if (c.id.isEmpty()) {
            c.id = "clip-" + c.created;
        }
        if (c.wheels > 0) {
            int fit = c.data.length / Snapshot.bytes(c.wheels);
            if (c.frames > fit) {
                c.frames = fit;
            }
        } else {
            c.frames = 0;
        }
        return c;
    }

    public JsonObject toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("version", VERSION);
        o.addProperty("id", id);
        o.addProperty("name", name);
        o.addProperty("vehicle", vehicle);
        o.addProperty("uid", uid);
        o.addProperty("dim", dim);
        o.addProperty("wheels", wheels);
        o.addProperty("x", x);
        o.addProperty("y", y);
        o.addProperty("z", z);
        o.addProperty("yaw", yaw);
        o.addProperty("distance", distance);
        o.addProperty("frames", frames);
        o.addProperty("created", created);
        o.addProperty("data", Base64.getEncoder().encodeToString(data));
        return o;
    }

    public Snapshot snapshot(int i) {
        if (wheels <= 0 || i < 0 || i >= frames) {
            return null;
        }
        return Snapshot.decode(data, i * Snapshot.bytes(wheels), wheels);
    }

    public double seconds() {
        return frames / 20.0;
    }

    public String vehicleShort() {
        int i = vehicle.indexOf(':');
        return i >= 0 ? vehicle.substring(i + 1) : vehicle;
    }

    public String clock() {
        return clockOf(frames);
    }

    public static String defaultName(long millis) {
        return new SimpleDateFormat("MM-dd HH:mm").format(new Date(millis)) + " 驾驶";
    }

    public static String clockOf(int ticks) {
        int total = ticks / 20;
        return String.format("%d:%02d", total / 60, total % 60);
    }
}
