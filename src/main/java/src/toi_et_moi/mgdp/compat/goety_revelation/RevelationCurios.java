package src.toi_et_moi.mgdp.compat.goety_revelation;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;
import src.toi_et_moi.mgdp.Mgdp;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.Optional;

/**
 * Reflection-only Curios access so MGDP keeps Curios optional at compile time.
 */
public final class RevelationCurios {

    private static boolean warned;

    private RevelationCurios() {
    }

    public static boolean hasCurio(LivingEntity entity, ResourceLocation itemId) {
        Item item = ForgeRegistries.ITEMS.getValue(itemId);
        return item != null && hasCurio(entity, item);
    }

    public static boolean hasCurio(LivingEntity entity, Item item) {
        return find(entity, item) != null;
    }

    private static String find(LivingEntity entity, Item item) {
        if (item == null || !ModList.get().isLoaded("curios")) return null;

        try {
            Object handler = getHandler(entity);
            if (handler == null) return null;

            @SuppressWarnings("unchecked")
            Map<String, Object> curios = (Map<String, Object>) handler.getClass()
                    .getMethod("getCurios").invoke(handler);

            for (Map.Entry<String, Object> entry : curios.entrySet()) {
                Object stacksHandler = entry.getValue();
                Object stacks = stacksHandler.getClass().getMethod("getStacks").invoke(stacksHandler);
                int slots = (int) stacks.getClass().getMethod("getSlots").invoke(stacks);
                Method getStack = stacks.getClass().getMethod("getStackInSlot", int.class);
                getStack.setAccessible(true);

                for (int slot = 0; slot < slots; slot++) {
                    ItemStack stack = (ItemStack) getStack.invoke(stacks, slot);
                    if (!stack.isEmpty() && stack.is(item)) {
                        return entry.getKey();
                    }
                }
            }
        } catch (Exception e) {
            warnOnce("RevelationCurios: failed to inspect curios", e);
        }
        return null;
    }

    private static Object getHandler(LivingEntity entity) throws Exception {
        if (!ModList.get().isLoaded("curios")) return null;

        Class<?> api = Class.forName("top.theillusivec4.curios.api.CuriosApi");

        // Curios 5.x: CuriosApi#getCuriosInventory returns a LazyOptional.
        try {
            Object lazy = api.getMethod("getCuriosInventory", LivingEntity.class).invoke(null, entity);
            Object resolved = lazy.getClass().getMethod("resolve").invoke(lazy);
            if (resolved instanceof Optional<?> optional) {
                return optional.orElse(null);
            }
        } catch (Exception ignored) {
            // Fall through to the legacy helper API.
        }

        Object helper = api.getMethod("getCuriosHelper").invoke(null);
        Object lazy = helper.getClass().getMethod("getCuriosHandler", LivingEntity.class)
                .invoke(helper, entity);
        return lazy.getClass().getMethod("orElse", Object.class).invoke(lazy, (Object) null);
    }

    private static void warnOnce(String message, Exception e) {
        if (warned) return;
        warned = true;
        Mgdp.LOGGER.warn(message, e);
    }
}
