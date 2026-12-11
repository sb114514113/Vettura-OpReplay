package com.antaurora.vetturaopreplay;

import com.antaurora.vetturaopreplay.net.OpNet;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.ServerChatEvent;

/**
 * 聊天框里的两句口令：
 *
 * <ul>
 *   <li>「我要接管」——结束当前这段自动复刻，车交回你自己开；</li>
 *   <li>「我要自己复刻驾驶」——下指令后，复刻时你可以坐在驾驶位（手里得握着方向盘），
 *       这段跑完自动退出这个模式。</li>
 * </ul>
 *
 * <p>口令本身不会进公共聊天，只在本地回一句确认。
 */
public final class PlayerModes {

    public static final String TAKE_OVER = "我要接管";
    public static final String SELF_DRIVE = "我要自己复刻驾驶";

    private static final Set<UUID> SELF = new HashSet<>();

    private PlayerModes() {
    }

    public static boolean selfDrive(UUID id) {
        return SELF.contains(id);
    }

    public static void disarm(UUID id) {
        SELF.remove(id);
    }

    public static void takeOver(ServerPlayer player) {
        if (player == null) {
            return;
        }
        boolean stopped = PlaySessions.stopForPlayer(player, "你接管了，复刻结束");
        if (SELF.remove(player.getUUID())) {
            note(player, "已退出自己复刻驾驶模式", ChatFormatting.GRAY);
            OpNet.toPlayer(player, new OpNet.ModeState(false));
        }
        if (!stopped) {
            note(player, "现在没有在复刻的车要接管", ChatFormatting.GRAY);
        }
    }

    public static void toggleSelf(ServerPlayer player) {
        if (player != null) {
            setSelf(player, !selfDrive(player.getUUID()));
        }
    }

    /** GUI 里那个开关：开之前同样要握着车上的方向盘。 */
    public static void setSelf(ServerPlayer player, boolean on) {
        if (player == null) {
            return;
        }
        if (on) {
            if (!ClipBinding.gripping(player)) {
                note(player, "先坐进驾驶位，右键握住方向盘（HUD 显示「松开方向盘」），再开这个", ChatFormatting.RED);
                OpNet.toPlayer(player, new OpNet.ModeState(selfDrive(player.getUUID())));
                return;
            }
            SELF.add(player.getUUID());
            note(player, "已进入自己复刻驾驶模式：可以坐在驾驶位放，松手就停", ChatFormatting.GOLD);
        } else {
            SELF.remove(player.getUUID());
            note(player, "已退出自己复刻驾驶模式", ChatFormatting.GRAY);
        }
        OpNet.toPlayer(player, new OpNet.ModeState(selfDrive(player.getUUID())));
    }

    /** @return true 表示这句话被当成口令吃掉了 */
    public static boolean onChat(ServerChatEvent event) {
        ServerPlayer player = event.getPlayer();
        if (player == null) {
            return false;
        }
        String raw = event.getRawText() == null ? "" : event.getRawText();
        String text = raw.replaceAll("\\s+", "");
        if (text.equals(TAKE_OVER)) {
            event.setCanceled(true);
            takeOver(player);
            return true;
        }
        if (text.equals(SELF_DRIVE)) {
            event.setCanceled(true);
            if (!ClipBinding.gripping(player)) {
                note(player, "先坐进驾驶位，右键那个方向盘把车握住（HUD 会显示「松开方向盘」），再下这句",
                        ChatFormatting.RED);
                return true;
            }
            SELF.add(player.getUUID());
            note(player, "已进入自己复刻驾驶模式：复刻时你可以坐进驾驶位，松手就停，这段跑完自动退出",
                    ChatFormatting.GOLD);
            OpNet.toPlayer(player, new OpNet.ModeState(true));
            return true;
        }
        return false;
    }

    private static void note(ServerPlayer player, String text, ChatFormatting color) {
        player.sendSystemMessage(Component.literal("[复刻] " + text).withStyle(color));
    }
}
