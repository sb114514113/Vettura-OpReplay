package com.antaurora.vetturaopreplay.item;

import com.antaurora.vetturaopreplay.ClipBinding;
import com.antaurora.vetturaopreplay.PlaySessions;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * 复刻驾驶：手上拿着它就能让身边的车自己跑一遍录好的操作。
 *
 * <p>右键 = 找离这台车最近的节点开跑；潜行右键 = 打开片段列表。
 */
public class ReplayDriveItem extends Item {

    public ReplayDriveItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            if (player.isShiftKeyDown()) {
                PlaySessions.quickPlay(sp, stack);
            } else {
                PlaySessions.openGui(sp, stack);
            }
            return InteractionResultHolder.success(stack);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        java.util.UUID bound = ClipBinding.bound(stack);
        if (bound == null) {
            tooltip.add(Component.literal("未绑定 · 右键一台车就归它").withStyle(ChatFormatting.YELLOW));
        } else {
            tooltip.add(Component.literal("已绑定：" + ClipBinding.boundName(stack)).withStyle(ChatFormatting.GOLD));
            tooltip.add(Component.literal("只放这一台车录的片段").withStyle(ChatFormatting.DARK_GRAY));
        }
        tooltip.add(Component.literal("右键车辆：打开这台车的复刻界面").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("潜行右键：直接放离它最近的节点").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("车要先开回节点附近，驾驶位留空").withStyle(ChatFormatting.DARK_GRAY));
    }
}
