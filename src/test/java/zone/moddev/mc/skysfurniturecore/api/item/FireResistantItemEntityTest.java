package zone.moddev.mc.skysfurniturecore.api.item;

import static org.junit.Assert.*;

import org.junit.BeforeClass;
import org.junit.Test;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;

public class FireResistantItemEntityTest {

	@BeforeClass
	public static void bootstrap() {
		Bootstrap.register();
	}

	@Test
	public void ordinaryFireDoesNotDamageTheDropOrMakeItGenerallyInvulnerable() {
		FireResistantItemEntity item = createItem();
		item.attackEntityFrom(DamageSource.IN_FIRE, 20);
		item.attackEntityFrom(DamageSource.ON_FIRE, 20);

		assertFalse(item.isDead);
		assertFalse(item.isEntityInvulnerable(DamageSource.GENERIC));
	}

	private static FireResistantItemEntity createItem() {
		FireResistantItemEntity item = new FireResistantItemEntity(null);
		item.setItem(new ItemStack(Items.STICK));
		return item;
	}
}
