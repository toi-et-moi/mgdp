package src.toi_et_moi.mgdp.compat.ywzj;

import dev.xkmc.modulargolems.content.entity.common.AbstractGolemEntity;
import dev.xkmc.modulargolems.content.entity.mode.GolemModes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;
import src.toi_et_moi.mgdp.network.FumoPatPacket;
import src.toi_et_moi.mgdp.network.MGDPNetwork;

import java.util.EnumSet;

/**
 * Easter egg: an idle golem sometimes walks up to a nearby FUMO decoration
 * block and pats it, making it squeak.
 */
public class FumoPetGoal extends Goal {

    private static final ResourceLocation DECORATION_BLOCK =
            new ResourceLocation("ywzj_decoration", "decoration_block");
    private static final ResourceLocation SQUEAK =
            new ResourceLocation("ywzj_decoration", "fumo_squeaky");

    private static final int SEARCH_RADIUS = 12;
    private static final int SEARCH_VERTICAL = 3;
    private static final int PAT_TIME = 12;
    private static final int WALK_TIMEOUT = 240;
    private static final int RETRY_COOLDOWN = 400;
    private static final int CHANCE_ONE_IN = 300;

    private final AbstractGolemEntity<?, ?> golem;

    private BlockPos fumoPos;
    private int walkTime;
    private int patTime = -1;
    private int cooldown;

    public FumoPetGoal(AbstractGolemEntity<?, ?> golem) {
        this.golem = golem;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (cooldown > 0) {
            cooldown--;
            return false;
        }
        if (golem.getMode() == GolemModes.STAND) return false;
        if (golem.getTarget() != null || golem.isAggressive() || golem.isPassenger()) return false;
        if (!ModList.get().isLoaded("ywzj_decoration")) return false;
        if (golem.getRandom().nextInt(CHANCE_ONE_IN) != 0) return false;

        Block block = decorationBlock();
        if (block == null) return false;
        fumoPos = findFumo(block);
        return fumoPos != null;
    }

    private BlockPos findFumo(Block block) {
        Level level = golem.level();
        BlockPos origin = golem.blockPosition();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        // Horizontal rings by increasing distance; stop at the first match.
        for (int r = 0; r <= SEARCH_RADIUS; r++) {
            for (int x = -r; x <= r; x++) {
                for (int z = -r; z <= r; z++) {
                    if (Math.max(Math.abs(x), Math.abs(z)) != r) continue;
                    for (int y = -SEARCH_VERTICAL; y <= SEARCH_VERTICAL; y++) {
                        cursor.setWithOffset(origin, x, y, z);
                        if (level.getBlockState(cursor).is(block) && level.getBlockEntity(cursor) != null) {
                            return cursor.immutable();
                        }
                    }
                }
            }
        }
        return null;
    }

    @Override
    public void start() {
        walkTime = 0;
        patTime = -1;
        moveToFumo();
    }

    private void moveToFumo() {
        golem.getNavigation().moveTo(
                fumoPos.getX() + 0.5D, fumoPos.getY(), fumoPos.getZ() + 0.5D, 1.0D);
    }

    @Override
    public boolean canContinueToUse() {
        Block block = decorationBlock();
        if (fumoPos == null || block == null || golem.getTarget() != null) return false;
        if (patTime > PAT_TIME) return false;
        return golem.level().getBlockState(fumoPos).is(block);
    }

    @Override
    public void tick() {
        golem.getLookControl().setLookAt(
                fumoPos.getX() + 0.5D, fumoPos.getY() + 0.5D, fumoPos.getZ() + 0.5D);

        if (patTime >= 0) {
            patTime++;
            if (patTime == 1) pat();
            return;
        }

        walkTime++;
        double reach = 1.5D + golem.getBbWidth();
        if (golem.distanceToSqr(fumoPos.getX() + 0.5D, fumoPos.getY() + 0.5D, fumoPos.getZ() + 0.5D)
                <= reach * reach) {
            patTime = 0;
            golem.getNavigation().stop();
        } else if (walkTime > WALK_TIMEOUT) {
            patTime = PAT_TIME + 1; // give up
        } else if (golem.getNavigation().isDone()) {
            moveToFumo();
        }
    }

    private void pat() {
        golem.swing(InteractionHand.MAIN_HAND);
        Level level = golem.level();

        SoundEvent sound = ForgeRegistries.SOUND_EVENTS.getValue(SQUEAK);
        if (sound != null) {
            level.playSound(null, fumoPos.getX() + 0.5D, fumoPos.getY() + 0.5D, fumoPos.getZ() + 0.5D,
                    sound, SoundSource.NEUTRAL, 0.8F, 0.95F + level.random.nextFloat() * 0.15F);
        }
        if (level instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.HEART,
                    fumoPos.getX() + 0.5D, fumoPos.getY() + 1.0D, fumoPos.getZ() + 0.5D,
                    3, 0.3D, 0.3D, 0.3D, 0.0D);
            // The decoration mod only animates on client-side right-click, so tell clients manually.
            MGDPNetwork.CHANNEL.send(
                    PacketDistributor.TRACKING_CHUNK.with(() -> server.getChunkAt(fumoPos)),
                    new FumoPatPacket(fumoPos));
        }
    }

    @Override
    public void stop() {
        fumoPos = null;
        patTime = -1;
        walkTime = 0;
        cooldown = RETRY_COOLDOWN;
        golem.getNavigation().stop();
    }

    private static Block decorationBlock() {
        return ForgeRegistries.BLOCKS.getValue(DECORATION_BLOCK);
    }
}
