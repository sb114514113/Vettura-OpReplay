package com.antaurora.vetturaopreplay;

import com.antaurora.vettura.vehicle.PickupTruckEntity;
import com.antaurora.vetturaopreplay.item.ReplayDriveItem;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 复刻器与车的绑定：一个复刻器只认它绑定的那一台车。
 *
 * <p>绑定信息写在物品 NBT 上（{@code Vehicle} 存车实体 UUID，{@code VehicleName} 存个名字好显示），
 * 所以两个复刻器互不干扰，换车就得换复刻器。
 */
public final class ClipBinding {

    private static final String KEY_ID = "Vehicle";
    private static final String KEY_NAME = "VehicleName";

    private ClipBinding() {
    }

    public static UUID bound(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag()) {
            return null;
        }
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.hasUUID(KEY_ID)) {
            return null;
        }
        return tag.getUUID(KEY_ID);
    }

    public static void bind(ItemStack stack, PickupTruckEntity truck) {
        CompoundTag tag = stack.getOrCreateTag();
        tag.putUUID(KEY_ID, truck.getUUID());
        tag.putString(KEY_NAME, truck.getName().getString());
    }

    public static void unbind(ItemStack stack) {
        if (stack.hasTag()) {
            CompoundTag tag = stack.getTag();
            if (tag != null) {
                tag.remove(KEY_ID);
                tag.remove(KEY_NAME);
            }
        }
    }

    public static String boundName(ItemStack stack) {
        if (stack == null || !stack.hasTag()) {
            return "";
        }
        CompoundTag tag = stack.getTag();
        return tag != null && tag.contains(KEY_NAME) ? tag.getString(KEY_NAME) : "";
    }

    /** 玩家手上的复刻器（主手优先，再看副手）。 */
    public static ItemStack heldReplayItem(Player player) {
        if (player == null) {
            return null;
        }
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack s = player.getItemInHand(hand);
            if (s.getItem() instanceof ReplayDriveItem) {
                return s;
            }
        }
        return null;
    }

    /**
     * 是不是真的握着方向盘：Vettura 里坐进驾驶位后右键那个方向盘，
     * 车的 {@code wheelHeld} 同步位为真，HUD 会显示「松开方向盘」。按住不按都不算，看的是车的状态。
     */
    public static boolean gripping(Player player) {
        if (player == null) {
            return false;
        }
        if (!(player.getVehicle() instanceof PickupTruckEntity truck)) {
            return false;
        }
        return truck.seatOf(player) == 0 && truck.wheelHeld();
    }
}
