package src.toi_et_moi.mgdp.compat.ywzj;

import dev.xkmc.modulargolems.content.entity.common.AbstractGolemEntity;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import src.toi_et_moi.mgdp.Mgdp;

/**
 * Adds the FUMO petting easter egg goal to every modular golem.
 */
@Mod.EventBusSubscriber(modid = Mgdp.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class FumoCompat {

    private static final int GOAL_PRIORITY = 5;

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (!ModList.get().isLoaded("ywzj_decoration")) return;
        if (!(event.getEntity() instanceof AbstractGolemEntity<?, ?> golem)) return;

        boolean present = golem.goalSelector.getAvailableGoals().stream()
                .anyMatch(wrapped -> wrapped.getGoal() instanceof FumoPetGoal);
        if (!present) {
            golem.goalSelector.addGoal(GOAL_PRIORITY, new FumoPetGoal(golem));
        }
    }
}
