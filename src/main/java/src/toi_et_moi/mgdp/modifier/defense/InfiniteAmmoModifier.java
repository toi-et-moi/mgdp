package src.toi_et_moi.mgdp.modifier.defense;

import dev.xkmc.modulargolems.content.core.StatFilterType;
import dev.xkmc.modulargolems.content.modifier.base.GolemModifier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.List;

/**
 * Marker upgrade. The actual TaCZ no-consumption behavior is implemented in
 * {@code src.toi_et_moi.mgdp.mixin.TaczAmmoCheckMixin}, which checks for this
 * modifier on the shooter.
 */
public class InfiniteAmmoModifier extends GolemModifier {

	public InfiniteAmmoModifier() {
		super(StatFilterType.MASS, 1);
	}

	@Override
	public List<MutableComponent> getDetail(int v) {
		return List.of(Component.translatable(getDescriptionId() + ".desc").withStyle(ChatFormatting.GREEN));
	}
}
