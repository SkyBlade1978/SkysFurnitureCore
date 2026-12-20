package zone.moddev.mc.skysfurniturecore.api.network;

import java.nio.charset.StandardCharsets;

import io.netty.buffer.ByteBuf;

import zone.moddev.mc.skysfurniturecore.api.block.StorageBarrelBlock;
import zone.moddev.mc.skysfurniturecore.api.container.ContainerBarrel;
import zone.moddev.mc.skysfurniturecore.api.container.ContainerFurnitureLabel;
import zone.moddev.mc.skysfurniturecore.api.storage.FurnitureLabel;
import zone.moddev.mc.skysfurniturecore.api.storage.StorageBarrelTile;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

/**
 * Core's server-bound vessel and label actions, validated against the player's current open container.
 */
public final class StorageNetwork {

	/**
	 * Network channel for Core storage screen messages.
	 */
	public static final SimpleNetworkWrapper channel = NetworkRegistry.INSTANCE.newSimpleChannel("sfc_storage");

	private StorageNetwork() {
	}

	private static boolean initialized;

	/**
	 * Registers seal and label message discriminators once during initialization.
	 */
	public static void init() {
		if (initialized) return;
		initialized = true;
		channel.registerMessage(Handler.class, Seal.class, 0, Side.SERVER);
		channel.registerMessage(EditLabelHandler.class, EditLabel.class, 1, Side.SERVER);
	}

	/**
	 * Client request to save text for the player's currently open label-editor window.
	 */
	public static final class EditLabel implements IMessage {
		private int windowId;
		private String text;

		/**
		 * Creates an empty message for Forge deserialization.
		 */
		public EditLabel() {
		}

		/**
		 * Creates a label-edit request.
		 * @param windowId open container window identity
		 * @param text submitted label text
		 */
		public EditLabel(int windowId, String text) {
			this.windowId = windowId;
			this.text = text;
		}

		@Override
		public void fromBytes(ByteBuf buffer) {
			if (!buffer.isReadable()) {
				return;
			}

			this.windowId = buffer.readUnsignedByte();
			int length = buffer.readableBytes();

			if (length <= FurnitureLabel.MAX_LENGTH * 3) {
				this.text = buffer.toString(buffer.readerIndex(), length, StandardCharsets.UTF_8);
			}
			buffer.skipBytes(length);
		}

		@Override
		public void toBytes(ByteBuf buffer) {
			buffer.writeByte(this.windowId);
			buffer.writeBytes(this.text.getBytes(StandardCharsets.UTF_8));
		}
	}

	/**
	 * Schedules label edits on the server thread and validates the matching open window.
	 */
	public static final class EditLabelHandler implements IMessageHandler<EditLabel, IMessage> {
		@Override
		public IMessage onMessage(EditLabel message, MessageContext context) {
			EntityPlayerMP player = context.getServerHandler().player;
			player.getServerWorld().addScheduledTask(() -> {
				if (player.openContainer instanceof ContainerFurnitureLabel && player.openContainer.windowId == message.windowId) {
					if (message.text != null) {
						((ContainerFurnitureLabel)player.openContainer).save(player, message.text);
					}
					player.closeScreen();
				}
			});
			return null;
		}
	}

	/**
	 * Client request to change a vessel's sealed state through its open screen.
	 */
	public static final class Seal implements IMessage {
		private BlockPos pos;
		private boolean sealed;

		/**
		 * Creates an empty message for Forge deserialization.
		 */
		public Seal() {
		}

		/**
		 * Creates a vessel seal request.
		 * @param pos target vessel position
		 * @param sealed desired seal state
		 */
		public Seal(BlockPos pos, boolean sealed) {
			this.pos = pos;
			this.sealed = sealed;
		}

		@Override
		public void fromBytes(ByteBuf buffer) {
			this.pos = BlockPos.fromLong(buffer.readLong());
			this.sealed = buffer.readBoolean();
		}

		@Override
		public void toBytes(ByteBuf buffer) {
			buffer.writeLong(this.pos.toLong());
			buffer.writeBoolean(this.sealed);
		}
	}

	/**
	 * Schedules vessel sealing on the server thread before applying owner and permission checks.
	 */
	public static final class Handler implements IMessageHandler<Seal, IMessage> {
		@Override
		public IMessage onMessage(Seal message, MessageContext context) {
			EntityPlayerMP player = context.getServerHandler().player;
			player.getServerWorld().addScheduledTask(() -> apply(player, message.pos, message.sealed));
			return null;
		}
	}

	/**
	 * Validates the loaded vessel, open container, distance and edit permission before applying a seal request.
	 * @param player requesting server player
	 * @param pos vessel position
	 * @param sealed desired seal state
	 * @return whether the request passed validation
	 */
	public static boolean apply(EntityPlayerMP player, BlockPos pos, boolean sealed) {
		WorldServer world = player.getServerWorld();

		if (pos == null || !world.isBlockLoaded(pos) || !(player.openContainer instanceof ContainerBarrel)) {
			return false;
		}

		TileEntity tile = world.getTileEntity(pos);

		if (!(tile instanceof StorageBarrelTile) || !(world.getBlockState(pos).getBlock() instanceof StorageBarrelBlock)) {
			return false;
		}

		StorageBarrelTile barrel = (StorageBarrelTile)tile;
		ContainerBarrel container = (ContainerBarrel)player.openContainer;

		if (container.getBarrel() != barrel || !barrel.isUsableByPlayer(player) || !world.isBlockModifiable(player, pos)) {
			return false;
		}

		barrel.setSealed(sealed);
		barrel.markForFluidUpdate();
		return true;
	}
}
