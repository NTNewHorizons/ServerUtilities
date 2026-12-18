package serverutils.worldborder;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.event.world.WorldEvent;

import com.gtnewhorizon.gtnhlib.eventbus.EventBusSubscriber;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import serverutils.ServerUtilitiesConfig;
import serverutils.events.universe.UniverseClosedEvent;
import serverutils.events.universe.UniverseLoadedEvent;
import serverutils.lib.data.Universe;

@EventBusSubscriber
public class WorldBorderEventHandler {

    /** Modern {@code DamageSources#outOfBorder()}. */
    public static final DamageSource OUTSIDE_BORDER = new DamageSource("outsideBorder").setDamageBypassesArmor();

    @EventBusSubscriber.Condition
    public static boolean shouldRegister() {
        return ServerUtilitiesConfig.world_border.enabled;
    }

    @SubscribeEvent
    public static void onUniverseLoaded(UniverseLoadedEvent.Post event) {
        WorldBorders.load(event.getUniverse().dataFolder);
    }

    /**
     * Saves alongside the overworld save, independently of {@code Universe.needsSaving} (UniverseSavedEvent only fires
     * when universe data itself changed). A failed write keeps the borders dirty and is retried on the next save.
     */
    @SubscribeEvent
    public static void onWorldSaved(WorldEvent.Save event) {
        if (!event.world.isRemote && event.world.provider.dimensionId == 0 && Universe.loaded()) {
            WorldBorders.save(Universe.get().dataFolder, false);
        }
    }

    @SubscribeEvent
    public static void onUniverseClosed(UniverseClosedEvent event) {
        WorldBorders.save(event.getUniverse().dataFolder, false);
        WorldBorders.clearServer();
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            WorldBorders.tickServer();
        }
    }

    @SubscribeEvent
    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            WorldBorders.sendTo((EntityPlayerMP) event.player);
        }
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            WorldBorders.sendTo((EntityPlayerMP) event.player);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            WorldBorders.sendTo((EntityPlayerMP) event.player);
        }
    }

    /** Modern {@code LivingEntity#baseTick} border damage, which only applies to players. */
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        EntityPlayer player = event.player;

        if (event.phase != TickEvent.Phase.START || player.worldObj.isRemote || player.isDead) {
            return;
        }

        WorldBorder border = WorldBorders.getActive(player.worldObj);

        if (border == null || border.isWithinBounds(player.boundingBox) || player.isEntityInsideOpaqueBlock()) {
            return;
        }

        double distance = border.getDistanceToBorder(player) + border.getDamageSafeZone();

        if (distance < 0.0D) {
            double damagePerBlock = border.getDamagePerBlock();

            if (damagePerBlock > 0.0D) {
                player.attackEntityFrom(
                        OUTSIDE_BORDER,
                        (float) Math.max(1, MathHelper.floor_double(-distance * damagePerBlock)));
            }
        }
    }

    /** Modern servers ignore block use/break packets for positions outside the border. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onInteract(PlayerInteractEvent event) {
        if (event.action == PlayerInteractEvent.Action.RIGHT_CLICK_AIR) {
            return;
        }

        WorldBorder border = WorldBorders.getActive(event.world);

        if (border != null && !border.isWithinBounds(event.x, event.z)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onPlace(BlockEvent.PlaceEvent event) {
        WorldBorder border = WorldBorders.getActive(event.world);

        if (border != null && !border.isWithinBounds(event.x, event.z)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onBreak(BlockEvent.BreakEvent event) {
        WorldBorder border = WorldBorders.getActive(event.world);

        if (border != null && !border.isWithinBounds(event.x, event.z)) {
            event.setCanceled(true);
        }
    }
}
