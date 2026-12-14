package src.toi_et_moi.mgdp.network;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 服务端 -> 客户端：傀儡摸过 fumo 方块后，让客户端方块实体播放伸缩动画。
 * 原模组的 triggerAnimation 只在客户端右键时调用且不同步，所以这里手动通知。
 */
public class FumoPatPacket {

	public BlockPos pos;

	public FumoPatPacket() {
	}

	public FumoPatPacket(BlockPos pos) {
		this.pos = pos;
	}

	public static void encode(FumoPatPacket packet, FriendlyByteBuf buf) {
		buf.writeBlockPos(packet.pos);
	}

	public static FumoPatPacket decode(FriendlyByteBuf buf) {
		return new FumoPatPacket(buf.readBlockPos());
	}

	public static void handle(FumoPatPacket packet, Supplier<NetworkEvent.Context> ctx) {
		ctx.get().enqueueWork(() -> {
			if (!ctx.get().getDirection().getReceptionSide().isClient()) return;
			var level = Minecraft.getInstance().level;
			if (level == null) return;
			var be = level.getBlockEntity(packet.pos);
			if (be == null) return;
			try {
				be.getClass().getMethod("triggerAnimation").invoke(be);
			} catch (Exception ignored) {
			}
		});
		ctx.get().setPacketHandled(true);
	}
}
