package serverutils.worldborder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;

import org.junit.Test;

public class WorldBorderTest {

    @Test
    public void staticBounds() {
        WorldBorder border = new WorldBorder();
        assertTrue(border.isEffectivelyInfinite());
        border.setCenter(10.0D, -20.0D);
        border.setSize(100.0D);
        assertFalse(border.isEffectivelyInfinite());
        assertEquals(-40.0D, border.getMinX(), 0.0D);
        assertEquals(60.0D, border.getMaxX(), 0.0D);
        assertEquals(-70.0D, border.getMinZ(), 0.0D);
        assertEquals(30.0D, border.getMaxZ(), 0.0D);
        assertTrue(border.isWithinBounds(-40, 29));
        assertFalse(border.isWithinBounds(60, 0));
        assertFalse(border.isWithinBounds(-41, 0));
        assertEquals(5.0D, border.getDistanceToBorder(55.0D, 0.0D), 1.0E-9D);
        assertEquals(BorderStatus.STATIONARY, border.getStatus());
    }

    @Test
    public void lerpAndStatus() throws InterruptedException {
        WorldBorder border = new WorldBorder();
        border.lerpSizeBetween(100.0D, 50.0D, 200L);
        assertEquals(BorderStatus.SHRINKING, border.getStatus());
        assertEquals(50.0D, border.getLerpTarget(), 0.0D);
        assertTrue(border.getSize() <= 100.0D && border.getSize() >= 50.0D);
        Thread.sleep(250L);
        border.tick();
        assertEquals(BorderStatus.STATIONARY, border.getStatus());
        assertEquals(50.0D, border.getSize(), 0.0D);
    }

    @Test
    public void absoluteMaxClamps() {
        WorldBorder border = new WorldBorder();
        border.setCenter(29999000.0D, 0.0D);
        border.setSize(10000.0D);
        assertEquals(WorldBorder.DEFAULT_ABSOLUTE_MAX_SIZE, border.getMaxX(), 0.0D);
    }

    @Test
    public void collisionBoxesOnlyOutside() {
        WorldBorder border = new WorldBorder();
        border.setSize(20.0D); // [-10, 10)
        List<AxisAlignedBB> out = new ArrayList<>();
        border.addCollisionBoxes(AxisAlignedBB.getBoundingBox(0, 64, 0, 1, 66, 1), out);
        assertTrue(out.isEmpty());
        AxisAlignedBB crossing = AxisAlignedBB.getBoundingBox(9.5, 64, 0, 10.5, 66, 1);
        border.addCollisionBoxes(crossing, out);
        assertEquals(1, out.size());
        assertEquals(10.0D, out.get(0).minX, 0.0D);
        assertTrue(out.get(0).intersectsWith(crossing));
    }

    @Test
    public void nbtRoundTrip() {
        WorldBorder border = new WorldBorder();
        border.setCenter(1.5D, 2.5D);
        border.setSize(300.0D);
        border.setDamagePerBlock(1.0D);
        border.setDamageSafeZone(2.0D);
        border.setWarningBlocks(7);
        border.setWarningTime(20);
        NBTTagCompound tag = new NBTTagCompound();
        border.writeToNBT(tag);
        WorldBorder copy = new WorldBorder();
        copy.readFromNBT(tag);
        assertEquals(1.5D, copy.getCenterX(), 0.0D);
        assertEquals(2.5D, copy.getCenterZ(), 0.0D);
        assertEquals(300.0D, copy.getSize(), 0.0D);
        assertEquals(1.0D, copy.getDamagePerBlock(), 0.0D);
        assertEquals(2.0D, copy.getDamageSafeZone(), 0.0D);
        assertEquals(7, copy.getWarningBlocks());
        assertEquals(20, copy.getWarningTime());
    }
}
