package src.toi_et_moi.mgdp.mixin;

import dev.xkmc.modulargolems.content.entity.common.AbstractGolemEntity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import src.toi_et_moi.mgdp.init.MGDPModifiers;

/**
 * Lets golems with the Infinite Ammo upgrade use TaCZ firearms without
 * consuming ammunition.
 *
 * <p>TaCZ funnels all ammo rules through two methods on
 * {@code LivingEntityAmmoCheck}:</p>
 * <ul>
 *   <li>{@code needCheckAmmo()} controls reload ammo checks and whether
 *       reloading consumes reserve ammo.</li>
 *   <li>{@code consumesAmmoOrNot()} is exposed to gun scripts as
 *       {@code isShootingNeedConsumeAmmo()} and decides whether firing
 *       removes a round (this includes inventory-fed guns such as the
 *       M134).</li>
 * </ul>
 *
 * <p>Both methods are stable across TaCZ 1.1.6 to 1.2.0. The mixin is
 * {@link Pseudo} and targets the class by name, so the mod still loads
 * when TaCZ is not installed and no TaCZ classes are needed at compile
 * time.</p>
 */
@Pseudo
@Mixin(targets = "com.tacz.guns.entity.shooter.LivingEntityAmmoCheck", remap = false)
public abstract class TaczAmmoCheckMixin {

    @Shadow(remap = false)
    @Final
    private LivingEntity shooter;

    @Inject(method = {"needCheckAmmo", "consumesAmmoOrNot"}, at = @At("HEAD"), cancellable = true, remap = false)
    private void mgdp$infiniteAmmo(CallbackInfoReturnable<Boolean> cir) {
        if (shooter instanceof AbstractGolemEntity<?, ?> golem
                && golem.getModifiers().containsKey(MGDPModifiers.INFINITE_AMMO.get())) {
            cir.setReturnValue(false);
        }
    }
}
