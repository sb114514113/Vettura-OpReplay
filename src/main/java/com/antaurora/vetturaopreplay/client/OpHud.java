package com.antaurora.vetturaopreplay.client;

import com.antaurora.vetturaopreplay.Clip;
import com.antaurora.vetturaopreplay.OpConfig;
import com.antaurora.vetturaopreplay.net.OpNet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** 左上角一行状态：录制时数时长，回放时显示进度、速度、偏离。 */
public final class OpHud {

    private OpHud() {
    }

    public static void render(GuiGraphics g) {
        if (!OpConfig.showHud()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null) {
            return;
        }
        OpNet.Status s = ClientState.live();
        if (s == null) {
            return;
        }
        int x = 6;
        int y = 6;
        if (s.phase() == OpNet.Status.PHASE_REC) {
            String line = "● 录制中  " + Clip.clockOf(s.recTicks()) + "   " + Math.round(s.distance()) + " 格";
            g.drawString(mc.font, line, x, y, 0xFF5555, true);
            return;
        }
        if (s.phase() == OpNet.Status.PHASE_PLAY) {
            String head = (s.loop() ? "↻ " : "▶ ") + s.name();
            g.drawString(mc.font, head, x, y, 0xFFE082, true);
            String line = Clip.clockOf(s.idx()) + " / " + Clip.clockOf(s.frames())
                    + "    " + Math.round(s.speed()) + " km/h"
                    + "    偏离 " + String.format("%.1f", s.drift()) + " 格";
            g.drawString(mc.font, line, x, y + 10, 0xEEEEEE, true);
        }
    }
}