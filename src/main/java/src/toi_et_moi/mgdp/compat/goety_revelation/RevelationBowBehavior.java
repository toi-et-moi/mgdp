package src.toi_et_moi.mgdp.compat.goety_revelation;
import net.minecraft.core.registries.BuiltInRegistries;

import dev.xkmc.mob_weapon_api.api.projectile.BowUseContext;
import dev.xkmc.mob_weapon_api.example.behavior.SimpleBowBehavior;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.ItemStack;
import src.toi_et_moi.mgdp.compat.SMCBowBehavior;

public class RevelationBowBehavior extends SimpleBowBehavior {

    private static final ResourceLocation APOLLYON_HAT = new ResourceLocation("goety_revelation", "apollyon_hat");
    private static final ResourceLocation APOLLYON_ROBE = new ResourceLocation("goety_revelation", "apollyon_robe");

    @Override
    public int getStandardPullTime(BowUseContext ctx, ItemStack stack) {
        if (ctx.user() instanceof dev.xkmc.modulargolems.content.entity.common.AbstractGolemEntity golem
                && golem.getModifiers().containsKey(src.toi_et_moi.mgdp.init.MGDPModifiers.QUICK_STRIKE.get()))
            return 1;
        return 6;
    }

    @Override
    public int shootArrow(BowUseContext ctx, float power, ItemStack bowStack, InteractionHand hand) {
        var user = ctx.user();
        var level = user.level();

        // Create DeathArrow from Goety
        var type = BuiltInRegistries.ENTITY_TYPE.get(new ResourceLocation("goety", "death_arrow"));
        if (type == null) return super.shootArrow(ctx, power, bowStack, hand);

        // Apocalypse modifier => volley of 3 death arrows (otherwise 1)
        int arrowCount = 1;
        boolean apocalypse = user instanceof dev.xkmc.modulargolems.content.entity.common.AbstractGolemEntity golemApoc
                && golemApoc.getModifiers().containsKey(src.toi_et_moi.mgdp.init.MGDPModifiers.THE_APOCALYPSE.get());
        if (apocalypse) arrowCount = 3;

        try {
            var ctor = Class.forName("com.Polarice3.Goety.common.entities.projectiles.DeathArrow")
                    .getConstructor(net.minecraft.world.entity.EntityType.class, net.minecraft.world.level.Level.class);

            // Apollyon Hat is the head Curios item that empowers the Apocalypse Bow.
            boolean hasHat = RevelationCurios.hasCurio(user, APOLLYON_HAT);
            boolean hasRobe = RevelationCurios.hasCurio(user, APOLLYON_ROBE);

            // Resolve target + base aim once
            net.minecraft.world.entity.Mob mob = user instanceof net.minecraft.world.entity.Mob m ? m : null;
            LivingEntity tgt = mob != null ? mob.getTarget() : null;
            Vec3 baseAim;
            boolean hasAim;
            if (tgt != null) {
                baseAim = SMCBowBehavior.predictPos(user, tgt, power * 12.0).subtract(user.getEyePosition(1.0F));
                hasAim = baseAim.lengthSqr() > 1e-4;
            } else {
                float xr = user.getXRot();
                float yr = user.getYRot();
                double radY = Math.toRadians(yr);
                double radX = Math.toRadians(xr);
                baseAim = new Vec3(
                        -Math.sin(radY) * Math.cos(radX),
                        -Math.sin(radX),
                         Math.cos(radY) * Math.cos(radX)
                );
                hasAim = true;
            }

            // Power enchantment read once
            int powerLv = net.minecraft.world.item.enchantment.EnchantmentHelper
                    .getItemEnchantmentLevel(net.minecraft.world.item.enchantment.Enchantments.POWER_ARROWS, bowStack);

            // Play apostle shoot sound once
            try {
                var sound = net.minecraftforge.registries.ForgeRegistries.SOUND_EVENTS.getValue(
                        new ResourceLocation("goety", "apostle_shoot"));
                if (sound != null) {
                    level.playSound(null, user.getX(), user.getY(), user.getZ(),
                            sound, SoundSource.NEUTRAL, 1.0F, 1.0F);
                }
            } catch (Exception ignored) {}

            // Volley: fan arrows across the horizontal plane around the base aim direction
            // 3 arrows => -10°, 0°, +10° (in radians at the user); wider spread for more arrows if ever added
            float fanHalf = arrowCount > 1 ? 10.0F : 0.0F;
            for (int i = 0; i < arrowCount; i++) {
                AbstractArrow arrow = (AbstractArrow) ctor.newInstance(type, level);
                arrow.setPos(user.getX(), user.getEyeY() - 0.3, user.getZ());
                arrow.setOwner(user);
                // Despawn quickly once stuck (L2Library reads DespawnFactor on arrows).
                arrow.getPersistentData().putInt("DespawnFactor", 20);
                // 2.5x base damage
                arrow.setBaseDamage(arrow.getBaseDamage() * 2.5);
                // Apply Power enchantment
                if (powerLv > 0) {
                    arrow.setBaseDamage(arrow.getBaseDamage() + powerLv * 0.5 + 0.5);
                }
                if (hasHat) {
                    arrow.getPersistentData().putBoolean("mgdp_revelation_hat", true);
                }
                if (hasRobe) {
                    arrow.getPersistentData().putBoolean("mgdp_revelation_robe", true);
                }

                // Compute spread: i in [0, n) maps to a symmetric fan
                float spreadDeg = arrowCount > 1
                        ? -fanHalf + (2.0F * fanHalf) * i / (arrowCount - 1)
                        : 0.0F;
                double rad = Math.toRadians(spreadDeg);
                double cos = Math.cos(rad);
                double sin = Math.sin(rad);

                if (hasAim) {
                    // Rotate base aim around the vertical axis (yaw)
                    Vec3 aim = new Vec3(
                            baseAim.x * cos - baseAim.z * sin,
                            baseAim.y,
                            baseAim.x * sin + baseAim.z * cos
                    );
                    double d = aim.length();
                    if (d > 0.01) {
                        arrow.setDeltaMovement(aim.scale(power * 12.0F / d));
                        arrow.hasImpulse = true;
                    }
                } else {
                    arrow.shootFromRotation(user, user.getXRot(), user.getYRot(), 0.0F, power * 12.0F, 1.0F);
                }
                level.addFreshEntity(arrow);
            }

            return user instanceof dev.xkmc.modulargolems.content.entity.common.AbstractGolemEntity g
                    && g.getModifiers().containsKey(src.toi_et_moi.mgdp.init.MGDPModifiers.QUICK_STRIKE.get()) ? 4 : 20;
        } catch (Exception e) {
            src.toi_et_moi.mgdp.Mgdp.LOGGER.warn("RevelationBow: death_arrow failed", e);
            return super.shootArrow(ctx, power, bowStack, hand);
        }
    }
}
