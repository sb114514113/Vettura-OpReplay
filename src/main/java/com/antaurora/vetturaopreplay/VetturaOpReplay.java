package com.antaurora.vetturaopreplay;

import com.antaurora.vetturaopreplay.item.ReplayDriveItem;
import com.antaurora.vetturaopreplay.net.OpNet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.server.ServerLifecycleHooks;

/**
 * Vettura 操作复刻（无人回放）。
 *
 * <p>录制时客户端把真正喂给物理的那一帧发到服务端，存成片段；
 * 回放时服务端把片段逐帧塞回物理，驾驶位空着也能自己开走（其它座位可以坐人）。
 *
 * <p>必须客户端与服务端都装。单人游戏里两边都在，直接可用。
 */
@Mod(VetturaOpReplay.MODID)
public class VetturaOpReplay {

    public static final String MODID = "vettura_opreplay";

    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MODID);

    public static final RegistryObject<Item> REPLAY_DRIVE = ITEMS.register("replay_drive",
            () -> new ReplayDriveItem(new Item.Properties().stacksTo(1)));

    public VetturaOpReplay() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, OpConfig.SPEC);
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(bus);
        bus.addListener(VetturaOpReplay::commonSetup);
        bus.addListener(VetturaOpReplay::buildTabs);
    }

    private static void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(OpNet::register);
    }

    private static void buildTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(REPLAY_DRIVE);
        }
    }

    @Mod.EventBusSubscriber(modid = MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class ServerTicks {

        private ServerTicks() {
        }

        /** 车内那行可点文字的落点：/opreplay take、/opreplay self。 */
        @SubscribeEvent
        public static void onRegisterCommands(RegisterCommandsEvent event) {
            event.getDispatcher().register(com.mojang.brigadier.builder.LiteralArgumentBuilder
                    .<net.minecraft.commands.CommandSourceStack>literal("opreplay")
                    .then(com.mojang.brigadier.builder.LiteralArgumentBuilder
                            .<net.minecraft.commands.CommandSourceStack>literal("take")
                            .executes(c -> {
                                PlayerModes.takeOver(c.getSource().getPlayerOrException());
                                return 1;
                            }))
                    .then(com.mojang.brigadier.builder.LiteralArgumentBuilder
                            .<net.minecraft.commands.CommandSourceStack>literal("self")
                            .executes(c -> {
                                PlayerModes.toggleSelf(c.getSource().getPlayerOrException());
                                return 1;
                            })));
        }

        /** 聊天框口令：「我要接管」「我要自己复刻驾驶」。 */
        @SubscribeEvent
        public static void onChat(ServerChatEvent event) {
            PlayerModes.onChat(event);
        }

        @SubscribeEvent
        public static void onServerTick(TickEvent.ServerTickEvent event) {
            if (event.phase != TickEvent.Phase.END) {
                return;
            }
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            if (server == null) {
                return;
            }
            PlaySessions.tickServer(server);
            RecSessions.tickServer(server);
        }
    }
}
