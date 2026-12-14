package src.toi_et_moi.mgdp.compat.goety_revelation;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;
import src.toi_et_moi.mgdp.Mgdp;

import java.util.ArrayList;
import java.util.List;

@Mod.EventBusSubscriber(modid = Mgdp.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class RevelationArrowHandler {

    private static final String TAG_HAT = "mgdp_revelation_hat";
    private static final String TAG_ROBE = "mgdp_revelation_robe";
    private static final float ROBE_DAMAGE_MULTIPLIER = 1.5F;
    private static final int ROBE_EFFECT_DURATION = 120;
    private static final int ROBE_EFFECT_AMPLIFIER = 2;
    private static final int ROBE_EFFECT_COUNT = 2;

    private static final List<ResourceLocation> NEGATIVE_EFFECTS = new ArrayList<>();
    private static boolean effectsLoaded = false;

    private static void loadEffects() {
        if (effectsLoaded) return;
        effectsLoaded = true;

        // Vanilla negative effects
        addEffect("minecraft", "slowness");
        addEffect("minecraft", "weakness");
        addEffect("minecraft", "poison");
        addEffect("minecraft", "wither");
        addEffect("minecraft", "hunger");
        addEffect("minecraft", "blindness");
        addEffect("minecraft", "levitation");
        addEffect("minecraft", "mining_fatigue");
        addEffect("minecraft", "unluck");
        addEffect("minecraft", "darkness");

        // Goety negative effects
        if (ModList.get().isLoaded("goety")) {
            addEffect("goety", "illague");
            addEffect("goety", "summon_down");
            addEffect("goety", "gold_touched");
            addEffect("goety", "busted");
            addEffect("goety", "burn_hex");
            addEffect("goety", "sapped");
            addEffect("goety", "wane");
            addEffect("goety", "cursed");
            addEffect("goety", "freezing");
            addEffect("goety", "doom");
            addEffect("goety", "acid_venom");
            addEffect("goety", "spasms");
            addEffect("goety", "wild_rage");
            addEffect("goety", "tangled");
            addEffect("goety", "void_touched");
            addEffect("goety", "impaired");
            addEffect("goety", "hysteria");
            addEffect("goety", "wounded");
            addEffect("goety", "crippled");
            addEffect("goety", "stunned");
            addEffect("goety", "soul_hunger");
            addEffect("goety", "ender_ground");
            addEffect("goety", "flammable");
            addEffect("goety", "nyctophobia");
            addEffect("goety", "arrowmantic");
            addEffect("goety", "plunge");
            addEffect("goety", "flimsy");
            addEffect("goety", "sense_loss");
        }
    }

    private static void addEffect(String namespace, String path) {
        var effect = ForgeRegistries.MOB_EFFECTS.getValue(new ResourceLocation(namespace, path));
        if (effect != null) {
            NEGATIVE_EFFECTS.add(new ResourceLocation(namespace, path));
        }
    }

    @SubscribeEvent
    public static void onArrowHit(ProjectileImpactEvent event) {
        if (!ModList.get().isLoaded("goety_revelation")) return;

        var projectile = event.getProjectile();
        if (!(projectile.getOwner() instanceof dev.xkmc.modulargolems.content.entity.common.AbstractGolemEntity)) return;
        if (!(event.getRayTraceResult() instanceof net.minecraft.world.phys.EntityHitResult hit)) return;
        if (!(hit.getEntity() instanceof LivingEntity living)) return;
        if (projectile.getOwner() == hit.getEntity()) return;

        // Check if this is a DeathArrow shot by a golem using the Revelation Bow
        var type = ForgeRegistries.ENTITY_TYPES.getKey(projectile.getType());
        if (type == null || !type.getNamespace().equals("goety") || !type.getPath().equals("death_arrow"))
            return;

        // Cancel vanilla arrow hit (uses IS_PROJECTILE damage type)
        event.setCanceled(true);

        var data = projectile.getPersistentData();
        boolean hat = data.getBoolean(TAG_HAT);
        boolean robe = data.getBoolean(TAG_ROBE);

        // Velocity-scaled like a vanilla arrow hit, then the blessing multipliers.
        double mult = 2.0 * (hat ? 2.0 : 1.0) * (robe ? ROBE_DAMAGE_MULTIPLIER : 1.0);
        double dmg = 0;
        if (projectile instanceof AbstractArrow aa) {
            double speed = projectile.getDeltaMovement().length();
            dmg = Math.ceil(speed * aa.getBaseDamage() * mult);
        }

        // Apply damage with golem as direct source (bypasses projectile immunity)
        if (dmg > 0) {
            var owner = projectile.getOwner();
            if (owner != null) {
                var source = new DamageSource(living.level().registryAccess()
                        .lookupOrThrow(Registries.DAMAGE_TYPE)
                        .getOrThrow(net.minecraft.world.damagesource.DamageTypes.MOB_ATTACK), owner, owner);
                living.hurt(source, (float) dmg);
            }
        }

        // Ignore projectile invulnerability frames
        living.invulnerableTime = 0;

        // Random negative effect (always applies)
        loadEffects();
        if (!NEGATIVE_EFFECTS.isEmpty()) {
            var rng = living.level().random;
            int first = rng.nextInt(NEGATIVE_EFFECTS.size());
            if (hat) {
                applyEffect(living, first, 240, 4); // 5级12秒
            } else {
                applyEffect(living, first, 80, rng.nextInt(4)); // 1-4级4秒
            }

            // The robe adds two further debuffs, distinct from each other and from the base one.
            if (robe) {
                List<Integer> pool = new ArrayList<>();
                for (int i = 0; i < NEGATIVE_EFFECTS.size(); i++) {
                    if (i != first) pool.add(i);
                }
                for (int k = 0; k < ROBE_EFFECT_COUNT && !pool.isEmpty(); k++) {
                    applyEffect(living, pool.remove(rng.nextInt(pool.size())),
                            ROBE_EFFECT_DURATION, ROBE_EFFECT_AMPLIFIER);
                }
            }
        }
    }

    private static void applyEffect(LivingEntity target, int index, int duration, int amplifier) {
        var effect = ForgeRegistries.MOB_EFFECTS.getValue(NEGATIVE_EFFECTS.get(index));
        if (effect != null) {
            target.addEffect(new MobEffectInstance(effect, duration, amplifier));
        }
    }
}
