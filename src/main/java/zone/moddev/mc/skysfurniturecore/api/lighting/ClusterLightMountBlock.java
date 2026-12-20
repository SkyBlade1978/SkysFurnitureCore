package zone.moddev.mc.skysfurniturecore.api.lighting;

import java.util.List;

import com.google.common.collect.Lists;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/** Adds or removes matching light sources; the definition supplies their item, capacity and count variants. */
public abstract class ClusterLightMountBlock extends RemovableLightMountBlock {

	/**
	 * Creates a mount whose registered variants represent different source counts.
	 * @param material Minecraft material used for the block
	 * @param name legacy naming argument; registry and translation names are assigned separately by the content mod
	 * @param resistance stored blast-resistance value
	 * @param hardness stored mining-hardness value
	 */
	public ClusterLightMountBlock(Material material, String name, float resistance, float hardness) {
		super(material, name, resistance, hardness);
	}

	@Override
	public List<ItemStack> getDrops(IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
		return Lists.newArrayList(this.getLightAppearance().drop(this.getLightDefinition().get(LightDefinition.Link.HOLDER_ITEM), world, pos),
				new ItemStack(this.getContentBlock(), this.getContentCount()));
	}

	@Override
	public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hitX, float hitY,
			float hitZ) {
		ItemStack held = player.getHeldItem(hand);
		// A content-defined action takes priority over adding another source, for example when relighting an inactive group.
		if (this.tryUseItem(world, pos, state, player, held)) {
			return true;
		}

		if (held.isEmpty()) {
			if (!world.isRemote) {
				this.replaceVariant(world, pos, state, this.getEmptyVariant());
				this.giveContent(player, hand, held, this.getContentCount());
			}

			return true;
		}

		if (held.getItem() == Item.getItemFromBlock(this.getContentBlock())) {
			int count = this.getContentCount();
			boolean hasSpace = count < this.getLightDefinition().getCapacity();
			boolean active = this.getInactiveVariant() != this;
			Block target = hasSpace ? this.getLightDefinition().forCount(count + 1, active) : this.getEmptyVariant();

			if (target == null) {
				return false;
			}

			if (!world.isRemote) {
				this.replaceVariant(world, pos, state, target);

				if (!hasSpace) {
					this.giveContent(player, hand, held, count);
				} else if (!player.capabilities.isCreativeMode) {
					held.shrink(1);
				}
			}

			return true;
		}

		return this.isBlockedFilledMountItem(held);
	}

	/**
	 * @return number of sources represented by this registered mount variant
	 */
	protected final int getContentCount() {
		return this.getLightDefinition().getContentCount();
	}

	/**
	 * Returns removed sources to a non-creative player, filling the active hand before trying inventory insertion. Call on the server after removing the sources from the mount.
	 * @param player recipient
	 * @param hand hand used for the interaction
	 * @param held current held stack, or null for an empty hand
	 * @param count number of sources to return
	 */
	protected void giveContent(EntityPlayer player, EnumHand hand, ItemStack held, int count) {
		if (player.capabilities.isCreativeMode) {
			return;
		}

		if (held.isEmpty()) {
			player.setHeldItem(hand, new ItemStack(this.getContentBlock(), count));
			return;
		}

		int remaining = count;

		if (held.getItem() == Item.getItemFromBlock(this.getContentBlock()) && held.getCount() < held.getMaxStackSize()) {
			int added = Math.min(held.getMaxStackSize() - held.getCount(), remaining);
			held.grow(added);
			remaining -= added;
		}

		if (remaining > 0) {
			player.inventory.addItemStackToInventory(new ItemStack(this.getContentBlock(), remaining));
		}
	}
}
