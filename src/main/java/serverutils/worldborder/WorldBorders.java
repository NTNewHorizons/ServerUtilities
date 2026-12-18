package serverutils.worldborder;

import java.io.File;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import org.jetbrains.annotations.Nullable;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import serverutils.ServerUtilities;
import serverutils.lib.util.NBTUtils;
import serverutils.net.MessageWorldBorder;

/**
 * Holds one {@link WorldBorder} per dimension on each logical side.
 * <p>
 * Modern Minecraft gives every level its own border. Server borders are persisted to
 * {@code <world>/serverutilities/worldborders.dat}; client borders only mirror what the server sent. Each map is only
 * accessed from its own side's main thread.
 */
public final class WorldBorders {

    public static final String FILE_NAME = "worldborders.dat";

    private static final Int2ObjectMap<WorldBorder> SERVER = new Int2ObjectOpenHashMap<>();
    private static final Int2ObjectMap<WorldBorder> CLIENT = new Int2ObjectOpenHashMap<>();
    private static boolean dirty;

    private WorldBorders() {}

    /** Returns the border for this world, or null if none was ever configured (meaning: infinite). */
    @Nullable
    public static WorldBorder getIfPresent(World world) {
        return (world.isRemote ? CLIENT : SERVER).get(world.provider.dimensionId);
    }

    /** Returns the border that should be enforced for this world, or null if it cannot affect anything. */
    @Nullable
    public static WorldBorder getActive(World world) {
        WorldBorder border = getIfPresent(world);
        return border == null || border.isEffectivelyInfinite() ? null : border;
    }

    public static WorldBorder getServer(int dim) {
        WorldBorder border = SERVER.get(dim);

        if (border == null) {
            border = new WorldBorder();
            border.addListener(new SyncListener(dim));
            SERVER.put(dim, border);
        }

        return border;
    }

    public static WorldBorder getClient(int dim) {
        WorldBorder border = CLIENT.get(dim);

        if (border == null) {
            border = new WorldBorder();
            CLIENT.put(dim, border);
        }

        return border;
    }

    public static void markDirty() {
        dirty = true;
    }

    public static void tickServer() {
        for (WorldBorder border : SERVER.values()) {
            border.tick();
        }
    }

    public static void tickClient() {
        for (WorldBorder border : CLIENT.values()) {
            border.tick();
        }
    }

    public static void sendTo(EntityPlayerMP player) {
        WorldBorder border = SERVER.get(player.dimension);
        new MessageWorldBorder(player.dimension, border == null ? new WorldBorder() : border).sendTo(player);
    }

    public static void load(File dataFolder) {
        SERVER.clear();
        dirty = false;
        NBTTagCompound nbt = NBTUtils.readNBT(new File(dataFolder, FILE_NAME));

        if (nbt == null) {
            return;
        }

        for (Object key : nbt.func_150296_c()) {
            String name = (String) key;

            try {
                int dim = Integer.parseInt(name);
                getServer(dim).readFromNBT(nbt.getCompoundTag(name));
            } catch (NumberFormatException ignored) {}
        }

        dirty = false;
    }

    /**
     * Writes the server borders synchronously. {@link #dirty} stays set if the write fails, so the next save retries.
     *
     * @return false if a write was needed and failed
     */
    public static boolean save(File dataFolder, boolean force) {
        if (!dirty && !force && !anyMoving()) {
            return true;
        }

        NBTTagCompound nbt = new NBTTagCompound();

        for (Int2ObjectMap.Entry<WorldBorder> entry : SERVER.int2ObjectEntrySet()) {
            NBTTagCompound tag = new NBTTagCompound();
            entry.getValue().writeToNBT(tag);
            nbt.setTag(Integer.toString(entry.getIntKey()), tag);
        }

        boolean success = NBTUtils.writeNBTChecked(new File(dataFolder, FILE_NAME), nbt);

        if (success) {
            dirty = false;
        } else {
            ServerUtilities.LOGGER.error("Failed to save world borders to {}", FILE_NAME);
        }

        return success;
    }

    private static boolean anyMoving() {
        for (WorldBorder border : SERVER.values()) {
            if (border.getStatus() != BorderStatus.STATIONARY) {
                return true;
            }
        }

        return false;
    }

    public static void clearServer() {
        SERVER.clear();
        dirty = false;
    }

    public static void clearClient() {
        CLIENT.clear();
    }

    /** Server-side listener: mirrors vanilla's {@code PlayerList#addWorldborderListener}, scoped to one dimension. */
    private static final class SyncListener implements BorderChangeListener {

        private final int dim;

        private SyncListener(int dim) {
            this.dim = dim;
        }

        private void send(MessageWorldBorder message) {
            dirty = true;
            message.sendToDimension(dim);
        }

        @Override
        public void onBorderSizeSet(WorldBorder border, double size) {
            send(MessageWorldBorder.size(dim, size));
        }

        @Override
        public void onBorderSizeLerping(WorldBorder border, double from, double to, long durationMs) {
            send(MessageWorldBorder.lerpSize(dim, from, to, durationMs));
        }

        @Override
        public void onBorderCenterSet(WorldBorder border, double x, double z) {
            send(MessageWorldBorder.center(dim, x, z));
        }

        @Override
        public void onBorderSetWarningTime(WorldBorder border, int time) {
            send(MessageWorldBorder.warningTime(dim, time));
        }

        @Override
        public void onBorderSetWarningBlocks(WorldBorder border, int blocks) {
            send(MessageWorldBorder.warningBlocks(dim, blocks));
        }

        @Override
        public void onBorderSetDamagePerBlock(WorldBorder border, double damage) {
            dirty = true;
        }

        @Override
        public void onBorderSetDamageSafeZone(WorldBorder border, double safeZone) {
            dirty = true;
        }
    }
}
