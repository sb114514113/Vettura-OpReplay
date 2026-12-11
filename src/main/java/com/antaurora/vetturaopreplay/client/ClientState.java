package com.antaurora.vetturaopreplay.client;

import com.antaurora.vetturaopreplay.net.OpNet;
import java.util.ArrayList;
import java.util.List;

/** 客户端这份状态只用于显示，真正的判定都在服务端。 */
public final class ClientState {

    public static volatile OpNet.Status status;
    public static volatile long statusAt;
    public static volatile List<OpNet.ClipList.Entry> clips = new ArrayList<>();
    public static volatile boolean selfDrive;
    public static volatile java.util.UUID targetVehicle;
    public static volatile String targetName = "";

    private ClientState() {
    }

    public static void onStatus(OpNet.Status s) {
        status = s;
        statusAt = System.currentTimeMillis();
    }

    public static void onOpenGui(java.util.UUID vehicle, String name) {
        targetVehicle = vehicle;
        targetName = name == null ? "" : name;
        clips = new ArrayList<>();
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.screen == null || mc.screen instanceof ClipScreen) {
            mc.setScreen(new ClipScreen());
        }
    }

    public static void onMode(boolean self) {
        selfDrive = self;
        ClipScreen s = ClipScreen.current();
        if (s != null) {
            s.refresh();
        }
    }

    public static void onList(List<OpNet.ClipList.Entry> entries) {
        clips = entries == null ? new ArrayList<>() : new ArrayList<>(entries);
        ClipScreen s = ClipScreen.current();
        if (s != null) {
            s.refresh();
        }
    }

    /** 两秒内没有新状态就当回放已经结束，HUD 自动收掉。 */
    public static OpNet.Status live() {
        OpNet.Status s = status;
        if (s == null || System.currentTimeMillis() - statusAt > 2000L) {
            return null;
        }
        return s;
    }
}