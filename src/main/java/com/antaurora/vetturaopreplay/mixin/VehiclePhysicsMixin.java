package com.antaurora.vetturaopreplay.mixin;

import com.antaurora.vettura.vehicle.physics.VehicleInput;
import com.antaurora.vettura.vehicle.physics.VehiclePhysics;
import com.antaurora.vettura.vehicle.physics.VehicleWorld;
import com.antaurora.vetturaopreplay.Hooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 物理一步算完的瞬间（RETURN）：客户端抄整车快照，服务端把录好的快照盖回去。
 *
 * <p>挑这个点是因为它之后 drive() 才 place() 并给周围玩家发 Sync——
 * 盖上来的位置和速度就是别人看到的那一份。
 */
@Mixin(value = VehiclePhysics.class, remap = false)
public abstract class VehiclePhysicsMixin {

    @Inject(method = "tick", at = @At("RETURN"))
    private void vetturaOpReplay$afterStep(VehicleInput input, VehicleWorld world, CallbackInfo ci) {
        Hooks.afterStep((VehiclePhysics) (Object) this);
    }
}
