package com.antaurora.vetturaopreplay.client;

import com.antaurora.vetturaopreplay.Hooks;
import com.antaurora.vetturaopreplay.VetturaOpReplay;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = VetturaOpReplay.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ClientSetup {

    private ClientSetup() {
    }

    @SubscribeEvent
    public static void clientSetup(FMLClientSetupEvent event) {
        Hooks.capture = ClientRec::capture;
        Hooks.playApply = ClientPlay::apply;
    }

    @SubscribeEvent
    public static void keyMappings(RegisterKeyMappingsEvent event) {
        for (KeyMapping k : OpKeys.ALL) {
            event.register(k);
        }
    }
}