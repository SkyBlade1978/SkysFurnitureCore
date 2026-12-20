package zone.moddev.mc.skysfurniturecore.api.lighting;

import java.util.Random;

import zone.moddev.mc.skysfurniturecore.client.particle.LightEffectRegistry;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Inactive registered variant of a wall-mounted redstone inverter, including recovery after burnout.
 */
public abstract class SconceRedTorchWallUnlitBlock extends SconceRedTorchWallBlock {
	/**
	 * Creates the off state of a wall-mounted redstone inverter.
	 * @param materialIn Minecraft material used for the block
	 * @param name legacy naming argument; registry and translation names are assigned separately by the content mod
	 * @param resistance stored blast-resistance value
	 * @param hardness stored mining-hardness value
	 */
	public SconceRedTorchWallUnlitBlock(Material materialIn, String name, float resistance, float hardness) {
		super(materialIn, name, resistance, hardness);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void randomDisplayTick(IBlockState state, World world, BlockPos pos, Random random) {
		LightEffectRegistry.tick(this.getLightDefinition(), state, world, pos, random);
	}

	@Override
	public boolean onBlockActivated(World worldIn, BlockPos pos, IBlockState state, EntityPlayer playerIn, EnumHand hand, EnumFacing side, float hitX,
			float hitY, float hitZ) {
		return super.onBlockActivated(worldIn, pos, state, playerIn, hand, side, hitX, hitY, hitZ);
	}

	@Override
	protected boolean IsLit() {
		return false;
	}

	@Override
	protected Block getWallVariant() {
		return this.getLightDefinition().get(LightDefinition.Link.WALL);
	}

	@Override
	protected Block getInactiveVariant() {
		return this.getLightDefinition().get(LightDefinition.Link.UNLIT);
	}
}
