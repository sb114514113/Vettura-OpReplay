package com.antaurora.vetturaopreplay.mixin;

import com.antaurora.vettura.vehicle.PickupTruckEntity;
import com.antaurora.vetturaopreplay.Hooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 车辆 tick 前后各挂一次：把当前车放进线程变量，并让物理 tick 的入参替换能找到它。
 * Vettura 会把停着的车设为 asleep 并跳过物理，所以回放期间还要顺手叫醒。
 */
@Mixin(value = PickupTruckEntity.class, remap = false)
public abstract class PickupTruckEntityMixin {

    @Inject(method = "m_8119_", at = @At("HEAD"))
    private void vetturaOpReplay$head(CallbackInfo ci) {
        Hooks.head((PickupTruckEntity) (Object) this);
    }

    @Inject(method = "m_8119_", at = @At("RETURN"))
    private void vetturaOpReplay$tail(CallbackInfo ci) {
        Hooks.tail((PickupTruckEntity) (Object) this);
    }
}