package zone.moddev.mc.skysfurniturecore.api.storage;

import zone.moddev.mc.skysfurniturecore.api.block.GridStorageBlock;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;

/** One authoritative inventory owner for an entire multipart layout. */
public abstract class GridStorageTile extends StorageTile {

	private final StorageLayoutDefinition layout;
	/**
	 * Reentrancy guard while the multipart structure removes its owner and part blocks.
	 */
	public boolean dismantling;

	/**
	 * Creates the owner inventory from a multipart storage layout.
	 * @param layout layout shared by owner, parts and renderer
	 */
	protected GridStorageTile(StorageLayoutDefinition layout) {
		super(layout.getStorage());
		this.layout = layout;
	}

	/**
	 * Gets this structure's grid and storage definition.
	 * @return layout definition
	 */
	public final StorageLayoutDefinition getLayout() {
		return this.layout;
	}

	@Override
	public AxisAlignedBB getRenderBoundingBox() {
		IBlockState state = this.world == null ? null : this.world.getBlockState(this.pos);
		EnumFacing facing = state != null && state.getPropertyKeys().contains(GridStorageBlock.FACING)
			? state.getValue(GridStorageBlock.FACING) : EnumFacing.SOUTH;
		return GridStorageBlock.rotateBounds(new AxisAlignedBB(0, 0, 0, this.layout.getColumns(),
			this.layout.getHeightBlocks(), 1), facing)
			.offset(this.pos).grow(1, 0, 1);
	}
}
