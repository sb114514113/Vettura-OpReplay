package com.antaurora.vetturaopreplay.client;

import com.antaurora.vetturaopreplay.Clip;
import com.antaurora.vetturaopreplay.net.OpNet;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * F9 打开：服务端存着的所有复刻。
 * ▶ 放一次，↻ 循环放，✕ 删掉。片段在存档里，所以换个客户端也还在。
 */
public class ClipScreen extends Screen {

    private static final int PER_PAGE = 6;

    private int page;

    public ClipScreen() {
        super(Component.literal("操作复刻"));
    }

    public static ClipScreen current() {
        Minecraft mc = Minecraft.getInstance();
        return mc.screen instanceof ClipScreen s ? s : null;
    }

    @Override
    protected void init() {
        refresh();
    }

    public void refresh() {
        clearWidgets();
        List<OpNet.ClipList.Entry> clips = ClientState.clips;
        int pages = Math.max(1, (clips.size() + PER_PAGE - 1) / PER_PAGE);
        if (page >= pages) {
            page = pages - 1;
        }
        int left = this.width / 2 - 190;
        int top = 52;
        for (int i = 0; i < PER_PAGE; i++) {
            int idx = page * PER_PAGE + i;
            if (idx >= clips.size()) {
                break;
            }
            OpNet.ClipList.Entry e = clips.get(idx);
            int y = top + i * 24;
            addRenderableWidget(Button.builder(Component.literal("▶"),
                    b -> play(e.id(), false)).bounds(left + 268, y, 22, 18).build());
            addRenderableWidget(Button.builder(Component.literal("↻"),
                    b -> play(e.id(), true)).bounds(left + 294, y, 22, 18).build());
            addRenderableWidget(Button.builder(Component.literal("✕"),
                    b -> OpNet.toServer(new OpNet.Delete(ClientState.targetVehicle, e.id())))
                    .bounds(left + 320, y, 22, 18).build());
        }
        int bottom = this.height - 34;
        addRenderableWidget(Button.builder(Component.literal("◀"),
                b -> {
                    if (page > 0) {
                        page--;
                        refresh();
                    }
                }).bounds(left, bottom, 22, 20).build());
        addRenderableWidget(Button.builder(Component.literal("▶"),
                b -> {
                    if ((page + 1) * PER_PAGE < clips.size()) {
                        page++;
                        refresh();
                    }
                }).bounds(left + 28, bottom, 22, 20).build());
        addRenderableWidget(Button.builder(Component.literal(ClientState.selfDrive ? "自己开：开" : "自己开：关"),
                b -> OpNet.toServer(new OpNet.SelfDrive(!ClientState.selfDrive)))
                .bounds(left + 120, bottom, 84, 20).build());
        addRenderableWidget(Button.builder(Component.literal("接管"),
                b -> {
                    OpNet.toServer(new OpNet.StopPlay(ClientState.targetVehicle));
                    onClose();
                }).bounds(left + 208, bottom, 44, 20).build());
        addRenderableWidget(Button.builder(Component.literal("刷新"),
                b -> OpNet.toServer(new OpNet.ListReq(ClientState.targetVehicle)))
                .bounds(left + 90, bottom, 26, 20).build());
        addRenderableWidget(Button.builder(Component.literal("关闭"),
                b -> onClose()).bounds(left + 300, bottom, 44, 20).build());
    }

    private void play(String id, boolean loop) {
        OpNet.toServer(new OpNet.Play(ClientState.targetVehicle, id, loop));
        onClose();
        if (this.minecraft != null && this.minecraft.player != null) {
            this.minecraft.player.displayClientMessage(Component.literal(ClientState.selfDrive
                    ? "[复刻] 自己复刻驾驶：坐在驾驶位握着盘就行，松手会停"
                    : "[复刻] 开始复刻…驾驶位要空着，别的座位随意"), true);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, partialTick);
        boolean riding = this.minecraft != null && this.minecraft.player != null
                && ClientState.targetVehicle != null && this.minecraft.player.getVehicle() != null
                && this.minecraft.player.getVehicle().getUUID().equals(ClientState.targetVehicle);
        String title = (ClientState.targetName.isEmpty() ? "复刻驾驶" : "复刻驾驶 · " + ClientState.targetName)
                + (riding ? "（你正坐在车里）" : "");
        g.drawCenteredString(this.font, Component.literal(title), this.width / 2, 20, 0xFFFFFF);
        g.drawCenteredString(this.font, Component.literal("▶ 放一次   ↻ 循环   ✕ 删除   接管＝停下    自己开＝可坐驾驶位（松手就停）"),
                this.width / 2, 34, 0xA0A0A0);
        List<OpNet.ClipList.Entry> clips = ClientState.clips;
        if (clips.isEmpty()) {
            g.drawCenteredString(this.font, Component.literal("这台车还没有片段。坐进驾驶位按 F8 录一段。"),
                    this.width / 2, this.height / 2, 0xCCCCCC);
            return;
        }
        int left = this.width / 2 - 190;
        int top = 52;
        for (int i = 0; i < PER_PAGE; i++) {
            int idx = page * PER_PAGE + i;
            if (idx >= clips.size()) {
                break;
            }
            OpNet.ClipList.Entry e = clips.get(idx);
            int y = top + i * 24;
            g.drawString(this.font, e.name(), left, y + 5, 0xFFFFFF, false);
            String sub = Clip.clockOf(e.frames()) + " · " + Math.round(e.distance()) + " 格";
            g.drawString(this.font, sub, left + 130, y + 5, 0x9E9E9E, false);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}