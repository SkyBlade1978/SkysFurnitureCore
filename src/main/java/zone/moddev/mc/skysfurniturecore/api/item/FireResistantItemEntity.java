package zone.moddev.mc.skysfurniturecore.api.item;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;

/** A dropped item protected from ordinary fire, with normal lava damage, pickup and despawning. */
public class FireResistantItemEntity extends EntityItem {

	/**
	 * Creates the registered dropped-item entity for network spawning or loading saved data.
	 * @param world containing world
	 */
	public FireResistantItemEntity(World world) {
		super(world);
	}

	/**
	 * Copies an existing drop, including its exact stack, motion, age, pickup delay, owner and lifespan.
	 * @param world containing world
	 * @param original non-null drop being replaced through Item.createEntity
	 */
	public FireResistantItemEntity(World world, EntityItem original) {
		this(world);
		this.readFromNBT((NBTTagCompound)original.writeToNBT(new NBTTagCompound()).copy());
	}

	/**
	 * Ignores damage from touching fire or continuing to burn; other sources use normal item damage rules.
	 * @param source damage source
	 * @param amount damage amount
	 * @return false for ignored fire damage, otherwise the ordinary item damage result
	 */
	@Override
	public boolean attackEntityFrom(DamageSource source, float amount) {
		if (source == DamageSource.IN_FIRE || source == DamageSource.ON_FIRE) {
			return false;
		}

		return super.attackEntityFrom(source, amount);
	}
}
