package src.toi_et_moi.mgdp.compat.goety_revelation;

import dev.xkmc.mob_weapon_api.api.projectile.ProjectileWeaponUser;
import dev.xkmc.mob_weapon_api.example.behavior.ThrowableBehavior;
import dev.xkmc.mob_weapon_api.registry.WeaponRegistry;
import dev.xkmc.mob_weapon_api.registry.WeaponStatus;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.registries.ForgeRegistries;
import src.toi_et_moi.mgdp.Mgdp;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Lets Modular Golems use goety_revelation:gungnir through the HOLD weapon path.
 * The RevelationFix spear entity is loaded reflectively so MGDP has no hard
 * dependency on the nested RevelationFix jar.
 */
@Mod.EventBusSubscriber(modid = Mgdp.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class GungnirCompat {

    private static final ResourceLocation GUNGNIR_ID = new ResourceLocation("goety_revelation", "gungnir");
    private static final String SPEAR_CLASS =
            "com.mega.revelationfix.common.entity.projectile.GungnirSpearEntity";

    /** Spears thrown by golems, watched so returned ones can be discarded. */
    private static final List<WeakReference<AbstractArrow>> THROWN = new ArrayList<>();

    @SubscribeEvent
    public static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            MinecraftForge.EVENT_BUS.addListener(GungnirCompat::onServerTick);
            if (!ModList.get().isLoaded("goety_revelation")) return;

            Item gungnir = ForgeRegistries.ITEMS.getValue(GUNGNIR_ID);
            if (gungnir == null) return;

            WeaponRegistry.HOLD.register(
                    new ResourceLocation(Mgdp.MODID, "gungnir"),
                    stack -> stack.is(gungnir) ? Optional.of(WeaponStatus.OFFENSIVE) : Optional.empty(),
                    (user, stack) -> new GungnirThrowBehavior(),
                    20);
        });
    }

    /**
     * A spear thrown by a golem returns to the golem (loyalty) but can never be picked up
     * by it, so the spear entity would circle the golem forever. Discard it once it is
     * returning and reaches the thrower.
     */
    private static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || THROWN.isEmpty()) return;

        Iterator<WeakReference<AbstractArrow>> it = THROWN.iterator();
        while (it.hasNext()) {
            AbstractArrow spear = it.next().get();
            if (spear == null || spear.isRemoved()) {
                it.remove();
                continue;
            }
            Entity owner = spear.getOwner();
            // The spear homes to the owner's eye, so measure from there: tall golems
            // never get within reach of the owner's feet.
            boolean reachedOwner = owner == null
                    || spear.distanceToSqr(owner.getX(), owner.getEyeY(), owner.getZ()) < 9.0D;
            if (spear.isNoPhysics() && (reachedOwner || spear.tickCount > 600)) {
                spear.discard();
                it.remove();
            }
        }
    }

    public static class GungnirThrowBehavior extends ThrowableBehavior {

        private static final double RANGE = 35.0D;
        private static final int HOLD_TIME = 7;
        private static final float SPEED = 2.5F;

        private static Constructor<?> spearConstructor;
        private static Method setTarget;
        private static boolean resolved;

        @Override
        public double range(LivingEntity user, ItemStack stack) {
            return RANGE;
        }

        @Override
        public int holdTime(LivingEntity user, ItemStack stack) {
            return HOLD_TIME;
        }

        @Override
        public float getSpeed(ItemStack stack, Projectile projectile) {
            return SPEED;
        }

        @Override
        protected Projectile getProjectile(ProjectileWeaponUser user, ItemStack stack,
                                           LivingEntity target, int time) {
            LivingEntity shooter = user.user();
            if (!resolve()) return null;

            try {
                ItemStack spearStack = stack.copy();
                ensureChanneling(spearStack);
                Projectile spear = (Projectile) spearConstructor.newInstance(
                        shooter.level(), shooter, spearStack);
                if (spear instanceof AbstractArrow arrow) {
                    arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
                    THROWN.add(new WeakReference<>(arrow));
                }
                if (target != null) {
                    // setTarget(Entity) only stores the id for player owners, so use the int overload.
                    setTarget.invoke(spear, target.getId());
                }
                return spear;
            } catch (Exception e) {
                Mgdp.LOGGER.warn("Gungnir compat: failed to create GungnirSpearEntity", e);
                return null;
            }
        }

        /**
         * The spear entity branches on Channeling of its spear item: with Channeling it only
         * afflicts the direct target (plus lightning), without it every living entity within
         * six blocks gets the stun / burn hex effects. Golem friendly-fire protection does not
         * cover those effects, so always force Channeling to keep the single-target branch.
         */
        private static void ensureChanneling(ItemStack spearStack) {
            if (EnchantmentHelper.hasChanneling(spearStack)) return;

            Map<Enchantment, Integer> enchantments = spearStack.getAllEnchantments();
            enchantments.put(Enchantments.CHANNELING, 1);
            EnchantmentHelper.setEnchantments(enchantments, spearStack);
        }

        private static boolean resolve() {
            if (resolved) return spearConstructor != null;
            resolved = true;

            try {
                Class<?> cls = Class.forName(SPEAR_CLASS);
                spearConstructor = cls.getConstructor(Level.class, LivingEntity.class, ItemStack.class);
                setTarget = cls.getMethod("setTarget", int.class);
            } catch (Exception e) {
                Mgdp.LOGGER.warn("Gungnir compat: GungnirSpearEntity is unavailable", e);
            }
            return spearConstructor != null;
        }
    }
}
