package fixture.furniture;

import net.minecraftforge.fml.common.registry.ForgeRegistries;
import org.apache.logging.log4j.LogManager;

import zone.moddev.mc.skysfurniturecore.api.lighting.ClusterLightMountBlock;
import zone.moddev.mc.skysfurniturecore.api.lighting.LightDefinition;
import zone.moddev.mc.skysfurniturecore.api.lighting.LightDefinition.Link;
import zone.moddev.mc.skysfurniturecore.api.lighting.LightGeometry;
import zone.moddev.mc.skysfurniturecore.api.lighting.LightMountBlock;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartedEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/** A different content mod uses sea lanterns, a six-source capacity and its own activation choices. */
@Mod(modid = "coreclusterexample", version = "1", dependencies = "required-after:skysfurniturecore")
public final class ClusterLightExample {

	private static final LightGeometry SHAPE = LightGeometry.rotated(EnumFacing.NORTH,
		new AxisAlignedBB(.1, 0, .1, .9, .5, .9));
	private final Block[][] groups = new Block[2][6];
	private Block holder;
	private Block passive;
	private WorldServer world;
	private BlockPos powered;
	private int ticks;

	@Mod.EventHandler
	public void register(FMLPreInitializationEvent event) {
		this.holder = register("holder", new LightMountBlock(Material.WOOD, "holder", 1, 1) {
			@Override protected LightDefinition getLightDefinition() {
				return LightDefinition.builder().geometry(SHAPE).build();
			}
		});

		for (int active = 0; active < 2; active++) {
			for (int count = 1; count <= 6; count++) {
				this.groups[active][count - 1] = register("group_" + active + "_" + count, this.group(count, active == 1, true));
			}
		}

		this.passive = register("passive", this.group(2, false, false));
	}

	private ClusterLightMountBlock group(int count, boolean active, boolean configurable) {
		return new ClusterLightMountBlock(Material.WOOD, "group", 1, 1) {
			private final LightDefinition design = design();

			private LightDefinition design() {
				LightDefinition.Builder builder = LightDefinition.builder().geometry(SHAPE).capacity(6).contentCount(count)
					.link(Link.HOLDER_ITEM, () -> holder).link(Link.EMPTY, () -> holder)
					.link(Link.CONTENT, () -> Blocks.SEA_LANTERN)
					.link(Link.LIT, () -> groups[1][count - 1]).link(Link.UNLIT, () -> groups[0][count - 1])
					.countVariants((number, lit) -> groups[lit ? 1 : 0][number - 1]);

				if (!active && configurable) {
					builder.useItem(stack -> stack.getItem() == Items.SNOWBALL, Link.LIT)
						.useTool(stack -> stack.getItem() == Items.DIAMOND_AXE, Link.LIT, 3)
						.poweredTransition(Link.LIT, 7);
				}

				return builder.build();
			}

			@Override protected LightDefinition getLightDefinition() { return this.design; }
		};
	}

	@Mod.EventHandler
	public void start(FMLServerStartedEvent event) {
		require(!Loader.isModLoaded("ironagefurniture"), "Run this example without IAF");
		this.world = FMLCommonHandler.instance().getMinecraftServerInstance().getWorld(0);
		FakePlayer player = FakePlayerFactory.getMinecraft(this.world);
		BlockPos pos = new BlockPos(96, 90, 96);
		this.world.setBlockState(pos.down(), Blocks.STONE.getDefaultState(), 2);

		for (EnumFacing facing : EnumFacing.Plane.HORIZONTAL) {
			for (EnumHand hand : EnumHand.values()) {
				for (boolean creative : new boolean[] {false, true}) {
					player.capabilities.isCreativeMode = creative;
					this.place(pos, this.groups[0][2], facing);
					require(!this.click(pos, player, hand, new ItemStack(Items.FLINT_AND_STEEL)), "No built-in ignition tool");
					require(!this.click(pos, player, hand, new ItemStack(Items.WATER_BUCKET)), "No built-in extinguishing item");
					ItemStack tool = new ItemStack(Items.DIAMOND_AXE);
					require(this.click(pos, player, hand, tool), "Custom activation tool");
					require(tool.getItemDamage() == (creative ? 0 : 3), "Content-defined tool cost");
					this.expect(pos, this.groups[1][2], facing);

					for (int count = 4; count <= 6; count++) {
						ItemStack source = new ItemStack(Blocks.SEA_LANTERN, 2);
						require(this.click(pos, player, hand, source), "Add another source");
						require(source.getCount() == (creative ? 2 : 1), "Exact source consumption");
						this.expect(pos, this.groups[1][count - 1], facing);
					}

					java.util.List<ItemStack> drops = this.groups[1][5].getDrops(this.world, pos, this.world.getBlockState(pos), 0);
					require(drops.size() == 2 && drops.get(1).getItem() == Item.getItemFromBlock(Blocks.SEA_LANTERN)
						&& drops.get(1).getCount() == 6, "Six-source drops");
					require(this.click(pos, player, hand, null), "Take the complete group");
					this.expect(pos, this.holder, facing);
					require(creative || player.getHeldItem(hand).getCount() == 6, "Exact source retrieval");
					this.place(pos, this.groups[0][2], facing);
					require(this.click(pos, player, hand, new ItemStack(Items.SNOWBALL)), "Custom item activation");
					this.expect(pos, this.groups[1][2], facing);
				}
			}
		}

		player.capabilities.isCreativeMode = false;
		player.setHeldItem(EnumHand.MAIN_HAND, ItemStack.EMPTY);
		player.setHeldItem(EnumHand.OFF_HAND, ItemStack.EMPTY);
		this.powered = pos.east(4);
		this.world.setBlockState(this.powered.down(), Blocks.REDSTONE_BLOCK.getDefaultState(), 2);
		this.place(this.powered, this.groups[0][2], EnumFacing.WEST);
		this.world.setBlockState(pos.down(), Blocks.REDSTONE_BLOCK.getDefaultState(), 2);
		this.place(pos, this.passive, EnumFacing.SOUTH);
		FMLCommonHandler.instance().bus().register(this);
	}

	@SubscribeEvent
	public void tick(TickEvent.ServerTickEvent event) {
		if (event.phase != TickEvent.Phase.END) return;
		if (++this.ticks == 3) this.expect(this.powered, this.groups[0][2], EnumFacing.WEST);
		if (this.ticks < 12) return;
		this.expect(this.powered, this.groups[1][2], EnumFacing.WEST);
		this.expect(this.powered.west(4), this.passive, EnumFacing.SOUTH);
		FMLCommonHandler.instance().bus().unregister(this);
		LogManager.getLogger().info("SKYS FURNITURE CORE GENERIC CLUSTER PROBE PASSED");
	}

	private boolean click(BlockPos pos, FakePlayer player, EnumHand hand, ItemStack held) {
		player.setHeldItem(hand, held == null ? ItemStack.EMPTY : held);
		IBlockState state = this.world.getBlockState(pos);
		return state.getBlock().onBlockActivated(this.world, pos, state, player, hand, EnumFacing.UP, .5F, .5F, .5F);
	}

	private void place(BlockPos pos, Block block, EnumFacing facing) {
		this.world.setBlockState(pos, block.getDefaultState().withProperty(LightMountBlock.FACING, facing), 3);
	}

	private void expect(BlockPos pos, Block block, EnumFacing facing) {
		IBlockState state = this.world.getBlockState(pos);
		require(state.getBlock() == block && state.getValue(LightMountBlock.FACING) == facing, "Variant and facing");
	}

	private static Block register(String name, Block block) {
		block.setRegistryName("coreclusterexample", name);
		ForgeRegistries.BLOCKS.register(block);
		return block;
	}

	private static void require(boolean condition, String message) {
		if (!condition) throw new IllegalStateException("Generic light cluster: " + message);
	}
}
