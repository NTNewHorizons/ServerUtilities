package serverutils.mixins.early.minecraft.worldborder;

import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import serverutils.worldborder.WorldBorder;
import serverutils.worldborder.WorldBorders;

/**
 * Modern {@code Entity#collide}: when an entity is inside the border and close to it, the area outside the border is
 * solid. Entities already outside the border can move freely (so they can walk back in), exactly like vanilla.
 */
@Mixin(World.class)
public abstract class MixinWorld_WorldBorderCollision {

    @Inject(method = "getCollidingBoundingBoxes", at = @At("RETURN"))
    private void serverutilities$addBorderCollision(Entity entity, AxisAlignedBB query,
            CallbackInfoReturnable<List<AxisAlignedBB>> cir) {
        if (entity == null) {
            return;
        }

        WorldBorder border = WorldBorders.getActive((World) (Object) this);

        if (border != null && border.isInsideCloseToBorder(entity, entity.boundingBox)) {
            border.addCollisionBoxes(query, cir.getReturnValue());
        }
    }
}
