package com.antaurora.vetturaopreplay.client;

import com.antaurora.vetturaopreplay.VetturaOpReplay;
import com.antaurora.vetturaopreplay.net.OpNet;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = VetturaOpReplay.MODID, value = Dist.CLIENT)
public final class ClientHandler {

    private ClientHandler() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        if (OpKeys.LIST.consumeClick()) {
            OpNet.toServer(new OpNet.GuiReq());
        }
        if (OpKeys.RECORD.consumeClick()) {
            ClientRec.toggle();
        }
        if (OpKeys.ABORT.consumeClick()) {
            if (ClientRec.active()) {
                ClientRec.stop();
            } else {
                java.util.UUID abort = ClientState.targetVehicle;
                if (mc.player.getVehicle() instanceof com.antaurora.vettura.vehicle.PickupTruckEntity t) {
                    abort = t.getUUID();
                }
                if (abort != null) {
                    OpNet.toServer(new OpNet.StopPlay(abort));
                }
            }
        }
        ClientRec.tick();
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        OpHud.render(event.getGuiGraphics());
    }
}