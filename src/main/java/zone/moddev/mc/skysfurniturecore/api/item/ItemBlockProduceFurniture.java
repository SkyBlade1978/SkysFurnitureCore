package zone.moddev.mc.skysfurniturecore.api.item;

import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.util.NonNullList;
import java.util.List;
import java.util.Objects;

import zone.moddev.mc.skysfurniturecore.api.block.ProduceFurnitureBlock;
import zone.moddev.mc.skysfurniturecore.api.display.FurnitureWoods;
import zone.moddev.mc.skysfurniturecore.api.storage.ProduceFurnitureTile;
import zone.moddev.mc.skysfurniturecore.api.storage.ProduceTray;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.resources.I18n;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Tray/rack item that preserves wood and packed produce while supporting stacked tray placement.
 */
public final class ItemBlockProduceFurniture extends ItemBlock {

	private String unavailableContentsTooltipKey = "item.skysfurniturecore.produce_tray.unavailable";

	/**
	 * Creates an item for a produce tray or rack definition.
	 * @param block produce furniture block
	 */
	public ItemBlockProduceFurniture(ProduceFurnitureBlock block) {
		super(block);
	}

	/**
	 * Sets the content-owned tooltip shown for unresolved produce.
	 * @param key non-null translation key
	 * @return this item for registration chaining
	 */
	public ItemBlockProduceFurniture unavailableContentsTooltipKey(String key) {
		this.unavailableContentsTooltipKey = Objects.requireNonNull(key);
		return this;
	}

	/**
	 * Recognizes a nonempty standalone tray item rather than a rack.
	 * @param stack candidate item
	 * @return whether it is a tray
	 */
	public static boolean isTray(ItemStack stack) {
		return stack != null && stack.getCount() > 0 && stack.getItem() instanceof ItemBlockProduceFurniture
			&& !((ItemBlockProduceFurniture)stack.getItem()).isRack();
	}

	/**
	 * Checks the associated produce definition's rack mode.
	 * @return whether this item places a rack
	 */
	public boolean isRack() {
		return ((ProduceFurnitureBlock)this.block).isRack();
	}

	/**
	 * Decodes a non-null tray item's wood and contents, preserving unresolved item NBT.
	 * @param stack tray item
	 * @return independent tray state
	 */
	public static ProduceTray unpack(ItemStack stack) {
		return ProduceTray.read(stack.hasTagCompound() ? stack.getTagCompound() : new NBTTagCompound());
	}

	/**
	 * Creates one tray item carrying the tray's wood and exact contents.
	 * @param block registered tray block
	 * @param tray tray state
	 * @return packed item
	 */
	public static ItemStack pack(Block block, ProduceTray tray) {
		return variant(block, tray.write());
	}

	/**
	 * Creates empty produce furniture items with a saved wood suffix.
	 * @param block registered tray or rack block
	 * @param wood wood suffix
	 * @param count item quantity
	 * @return wood-specific item stack
	 */
	public static ItemStack empty(Block block, String wood, int count) {
		NBTTagCompound tag = new NBTTagCompound();
		tag.setString(ProduceTray.WOOD_TAG, wood);
		ItemStack stack = variant(block, tag);
		stack.setCount(count);
		return stack;
	}

	private static ItemStack variant(Block block, NBTTagCompound tag) {
		ItemStack stack = new ItemStack(block);
		stack.setTagCompound(tag);
		return stack;
	}

	/**
	 * Reads the wood suffix from item NBT, defaulting to oak for missing data.
	 * @param stack non-null produce item
	 * @return wood suffix
	 */
	public static String wood(ItemStack stack) {
		String wood = stack.hasTagCompound() ? stack.getTagCompound().getString(ProduceTray.WOOD_TAG) : "";
		return wood.isEmpty() ? ProduceTray.DEFAULT_WOOD : wood;
	}

	@Override
	public int getItemStackLimit(ItemStack stack) {
		return stack.hasTagCompound() && stack.getTagCompound().hasKey(ProduceTray.CONTENTS_TAG, 10)
			? 1 : super.getItemStackLimit(stack);
	}

	@Override
	public String getTranslationKey(ItemStack stack) {
		String wood = wood(stack);
		return super.getTranslationKey(stack) + "." + (FurnitureWoods.getEnabledWoodSuffixes(this.block).contains(wood)
			? wood : ProduceTray.DEFAULT_WOOD);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void getSubItems(CreativeTabs tab, NonNullList<ItemStack> stacks) {
		if (!this.isInCreativeTab(tab)) {
			return;
		}

		for (String wood : FurnitureWoods.getEnabledWoodSuffixes(this.block)) {
			stacks.add(empty(this.block, wood, 1));
		}
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void addInformation(ItemStack stack, World world, List<String> tooltip, ITooltipFlag flag) {
		ProduceTray tray = unpack(stack);
		ItemStack contents = tray.getContents();
		if (contents != null) {
			tooltip.add(contents.getCount() + " × " + contents.getDisplayName());
		} else if (tray.isPacked()) {
			tooltip.add(I18n.format(this.unavailableContentsTooltipKey));
		}
	}

	@Override
	public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand,
			EnumFacing side, float x, float y, float z) {
		ItemStack stack = player.getHeldItem(hand);
		EnumActionResult result = super.onItemUse(player, world, pos, hand, side, x, y, z);
		if (result == EnumActionResult.SUCCESS && player.capabilities.isCreativeMode && !this.isRack()
				&& stack.hasTagCompound()) {
			// The Creative interaction restores stack count after placement. Transfer the saved contents only once.
			stack.getTagCompound().removeTag(ProduceTray.CONTENTS_TAG);
		}
		return result;
	}

	@Override
	public boolean placeBlockAt(ItemStack stack, EntityPlayer player, World world, BlockPos pos, EnumFacing side,
			float x, float y, float z, IBlockState state) {
		ProduceFurnitureBlock furniture = (ProduceFurnitureBlock)this.block;
		BlockPos upper = pos.up();
		if (!furniture.canPlaceBlockAt(world, pos) || this.isRack() && (!world.isBlockModifiable(player, upper)
				|| !player.canPlayerEdit(upper, side, stack))) {
			return false;
		}
		if (!super.placeBlockAt(stack, player, world, pos, side, x, y, z, state)) {
			return false;
		}

		ProduceFurnitureTile owner = furniture.getOwner(world, pos, state);
		if (owner == null) {
			return false;
		}
		if (this.isRack()) {
			if (!world.setBlockState(upper, state.withProperty(ProduceFurnitureBlock.SECOND, true), 3)) {
				world.setBlockToAir(pos);
				return false;
			}
			owner.setWood(wood(stack));
		} else {
			owner.setTray(0, unpack(stack));
		}
		return true;
	}
}
