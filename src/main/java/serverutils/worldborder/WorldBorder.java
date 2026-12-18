package serverutils.worldborder;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;

/**
 * Backport of the modern (1.17+) {@code net.minecraft.world.level.border.WorldBorder}.
 * <p>
 * The border is a square centered on ({@link #getCenterX()}, {@link #getCenterZ()}) with side {@link #getSize()}. Its
 * size is either static or interpolated between two values over a wall-clock duration (milliseconds), exactly like
 * vanilla. Server and client both hold an instance; they are kept in sync through {@link BorderChangeListener}s that
 * send packets, mirroring vanilla's {@code BorderChangeListener} + {@code ClientboundSetBorder*Packet} design.
 */
public class WorldBorder {

    public static final double MAX_SIZE = 5.999997E7F;
    public static final double MAX_CENTER_COORDINATE = 2.9999984E7D;
    public static final int DEFAULT_ABSOLUTE_MAX_SIZE = 29999984;

    private final List<BorderChangeListener> listeners = new ArrayList<>();
    private double damagePerBlock = 0.2D;
    private double damageSafeZone = 5.0D;
    private int warningTime = 15;
    private int warningBlocks = 5;
    private double centerX;
    private double centerZ;
    int absoluteMaxSize = DEFAULT_ABSOLUTE_MAX_SIZE;
    private BorderExtent extent = new StaticBorderExtent(MAX_SIZE);

    public static long millis() {
        return System.nanoTime() / 1000000L;
    }

    /** Equivalent to modern {@code isWithinBounds(BlockPos)}. */
    public boolean isWithinBounds(int blockX, int blockZ) {
        return blockX + 1 > getMinX() && blockX < getMaxX() && blockZ + 1 > getMinZ() && blockZ < getMaxZ();
    }

    /** Equivalent to modern {@code isWithinBounds(ChunkPos)}: the whole chunk must be inside. */
    public boolean isChunkWithinBounds(int chunkX, int chunkZ) {
        return isWithinBounds(chunkX << 4, chunkZ << 4) && isWithinBounds((chunkX << 4) + 15, (chunkZ << 4) + 15);
    }

    public boolean isWithinBounds(double x, double z) {
        return x >= getMinX() && x < getMaxX() && z >= getMinZ() && z < getMaxZ();
    }

    public boolean isWithinBounds(double x, double z, double margin) {
        return x >= getMinX() - margin && x < getMaxX() + margin && z >= getMinZ() - margin && z < getMaxZ() + margin;
    }

    public boolean isWithinBounds(AxisAlignedBB box) {
        return box.maxX > getMinX() && box.minX < getMaxX() && box.maxZ > getMinZ() && box.minZ < getMaxZ();
    }

    /** Returns {x, z} clamped into the border (modern {@code clampToBounds}). */
    public double[] clampToBounds(double x, double z) {
        return new double[] { clamp(x, getMinX(), getMaxX() - 1.0E-5D), clamp(z, getMinZ(), getMaxZ() - 1.0E-5D) };
    }

    public double getDistanceToBorder(Entity entity) {
        return getDistanceToBorder(entity.posX, entity.posZ);
    }

    public double getDistanceToBorder(double x, double z) {
        double d0 = z - getMinZ();
        double d1 = getMaxZ() - z;
        double d2 = x - getMinX();
        double d3 = getMaxX() - x;
        double d4 = Math.min(d2, d3);
        d4 = Math.min(d4, d0);
        return Math.min(d4, d1);
    }

    /** Modern {@code isInsideCloseToBorder}: whether collision with the border should be considered for the entity. */
    public boolean isInsideCloseToBorder(Entity entity, AxisAlignedBB box) {
        double d0 = Math.max(absMax(box.maxX - box.minX, box.maxZ - box.minZ), 1.0D);
        return getDistanceToBorder(entity) < d0 * 2.0D && isWithinBounds(entity.posX, entity.posZ, d0);
    }

    /**
     * Adds the collision boxes of everything outside the border (modern {@code getCollisionShape()}, which is the
     * infinite shape minus the block-aligned inner box) that intersect {@code query}.
     */
    public void addCollisionBoxes(AxisAlignedBB query, List<AxisAlignedBB> out) {
        double minX = Math.floor(getMinX());
        double minZ = Math.floor(getMinZ());
        double maxX = Math.ceil(getMaxX());
        double maxZ = Math.ceil(getMaxZ());
        double y0 = query.minY - 1.0D;
        double y1 = query.maxY + 1.0D;
        double qx0 = query.minX - 1.0D;
        double qx1 = query.maxX + 1.0D;
        double qz0 = query.minZ - 1.0D;
        double qz1 = query.maxZ + 1.0D;

        if (query.minX < minX) {
            out.add(AxisAlignedBB.getBoundingBox(Math.min(qx0, minX - 1.0D), y0, qz0, minX, y1, qz1));
        }
        if (query.maxX > maxX) {
            out.add(AxisAlignedBB.getBoundingBox(maxX, y0, qz0, Math.max(qx1, maxX + 1.0D), y1, qz1));
        }
        if (query.minZ < minZ) {
            out.add(AxisAlignedBB.getBoundingBox(qx0, y0, Math.min(qz0, minZ - 1.0D), qx1, y1, minZ));
        }
        if (query.maxZ > maxZ) {
            out.add(AxisAlignedBB.getBoundingBox(qx0, y0, maxZ, qx1, y1, Math.max(qz1, maxZ + 1.0D)));
        }
    }

    /** Fast check used by hot paths: a border at (or above) the default size never affects anything. */
    public boolean isEffectivelyInfinite() {
        return extent instanceof StaticBorderExtent && getSize() >= MAX_SIZE;
    }

    public BorderStatus getStatus() {
        return extent.getStatus();
    }

    public double getMinX() {
        return extent.getMinX();
    }

    public double getMinZ() {
        return extent.getMinZ();
    }

    public double getMaxX() {
        return extent.getMaxX();
    }

    public double getMaxZ() {
        return extent.getMaxZ();
    }

    public double getCenterX() {
        return centerX;
    }

    public double getCenterZ() {
        return centerZ;
    }

    public void setCenter(double x, double z) {
        centerX = x;
        centerZ = z;
        extent.onCenterChange();

        for (BorderChangeListener listener : getListeners()) {
            listener.onBorderCenterSet(this, x, z);
        }
    }

    public double getSize() {
        return extent.getSize();
    }

    public long getLerpRemainingTime() {
        return extent.getLerpRemainingTime();
    }

    public double getLerpTarget() {
        return extent.getLerpTarget();
    }

    public void setSize(double size) {
        extent = new StaticBorderExtent(size);

        for (BorderChangeListener listener : getListeners()) {
            listener.onBorderSizeSet(this, size);
        }
    }

    public void lerpSizeBetween(double from, double to, long durationMs) {
        extent = from == to ? new StaticBorderExtent(to) : new MovingBorderExtent(from, to, durationMs);

        for (BorderChangeListener listener : getListeners()) {
            listener.onBorderSizeLerping(this, from, to, durationMs);
        }
    }

    protected List<BorderChangeListener> getListeners() {
        return new ArrayList<>(listeners);
    }

    public void addListener(BorderChangeListener listener) {
        listeners.add(listener);
    }

    public void removeListener(BorderChangeListener listener) {
        listeners.remove(listener);
    }

    public void setAbsoluteMaxSize(int size) {
        absoluteMaxSize = size;
        extent.onAbsoluteMaxSizeChange();
    }

    public int getAbsoluteMaxSize() {
        return absoluteMaxSize;
    }

    public double getDamageSafeZone() {
        return damageSafeZone;
    }

    public void setDamageSafeZone(double safeZone) {
        damageSafeZone = safeZone;

        for (BorderChangeListener listener : getListeners()) {
            listener.onBorderSetDamageSafeZone(this, safeZone);
        }
    }

    public double getDamagePerBlock() {
        return damagePerBlock;
    }

    public void setDamagePerBlock(double damage) {
        damagePerBlock = damage;

        for (BorderChangeListener listener : getListeners()) {
            listener.onBorderSetDamagePerBlock(this, damage);
        }
    }

    public double getLerpSpeed() {
        return extent.getLerpSpeed();
    }

    public int getWarningTime() {
        return warningTime;
    }

    public void setWarningTime(int time) {
        warningTime = time;

        for (BorderChangeListener listener : getListeners()) {
            listener.onBorderSetWarningTime(this, time);
        }
    }

    public int getWarningBlocks() {
        return warningBlocks;
    }

    public void setWarningBlocks(int blocks) {
        warningBlocks = blocks;

        for (BorderChangeListener listener : getListeners()) {
            listener.onBorderSetWarningBlocks(this, blocks);
        }
    }

    public void tick() {
        extent = extent.update();
    }

    /** Same keys as vanilla's {@code WorldBorder.Settings#write}. */
    public void writeToNBT(NBTTagCompound tag) {
        tag.setDouble("BorderCenterX", centerX);
        tag.setDouble("BorderCenterZ", centerZ);
        tag.setDouble("BorderSize", getSize());
        tag.setLong("BorderSizeLerpTime", Math.max(0L, getLerpRemainingTime()));
        tag.setDouble("BorderSafeZone", damageSafeZone);
        tag.setDouble("BorderDamagePerBlock", damagePerBlock);
        tag.setDouble("BorderSizeLerpTarget", getLerpTarget());
        tag.setDouble("BorderWarningBlocks", warningBlocks);
        tag.setDouble("BorderWarningTime", warningTime);
    }

    /** Same as vanilla's {@code Settings#read} + {@code applySettings}. */
    public void readFromNBT(NBTTagCompound tag) {
        double cx = clamp(tag.getDouble("BorderCenterX"), -MAX_CENTER_COORDINATE, MAX_CENTER_COORDINATE);
        double cz = clamp(tag.getDouble("BorderCenterZ"), -MAX_CENTER_COORDINATE, MAX_CENTER_COORDINATE);
        double size = tag.hasKey("BorderSize") ? tag.getDouble("BorderSize") : MAX_SIZE;
        long lerpTime = tag.getLong("BorderSizeLerpTime");
        double lerpTarget = tag.hasKey("BorderSizeLerpTarget") ? tag.getDouble("BorderSizeLerpTarget") : size;

        centerX = cx;
        centerZ = cz;
        damagePerBlock = tag.hasKey("BorderDamagePerBlock") ? tag.getDouble("BorderDamagePerBlock") : 0.2D;
        damageSafeZone = tag.hasKey("BorderSafeZone") ? tag.getDouble("BorderSafeZone") : 5.0D;
        warningBlocks = tag.hasKey("BorderWarningBlocks") ? (int) tag.getDouble("BorderWarningBlocks") : 5;
        warningTime = tag.hasKey("BorderWarningTime") ? (int) tag.getDouble("BorderWarningTime") : 15;

        if (lerpTime > 0L) {
            lerpSizeBetween(size, lerpTarget, lerpTime);
        } else {
            setSize(size);
        }
    }

    static double clamp(double value, double min, double max) {
        return value < min ? min : (value > max ? max : value);
    }

    private static double absMax(double a, double b) {
        return Math.max(Math.abs(a), Math.abs(b));
    }

    interface BorderExtent {

        double getMinX();

        double getMaxX();

        double getMinZ();

        double getMaxZ();

        double getSize();

        double getLerpSpeed();

        long getLerpRemainingTime();

        double getLerpTarget();

        BorderStatus getStatus();

        void onAbsoluteMaxSizeChange();

        void onCenterChange();

        BorderExtent update();
    }

    class MovingBorderExtent implements BorderExtent {

        private final double from;
        private final double to;
        private final long lerpEnd;
        private final long lerpBegin;
        private final double lerpDuration;

        MovingBorderExtent(double from, double to, long duration) {
            this.from = from;
            this.to = to;
            this.lerpDuration = (double) duration;
            this.lerpBegin = millis();
            this.lerpEnd = this.lerpBegin + duration;
        }

        @Override
        public double getMinX() {
            return clamp(getCenterX() - getSize() / 2.0D, -absoluteMaxSize, absoluteMaxSize);
        }

        @Override
        public double getMinZ() {
            return clamp(getCenterZ() - getSize() / 2.0D, -absoluteMaxSize, absoluteMaxSize);
        }

        @Override
        public double getMaxX() {
            return clamp(getCenterX() + getSize() / 2.0D, -absoluteMaxSize, absoluteMaxSize);
        }

        @Override
        public double getMaxZ() {
            return clamp(getCenterZ() + getSize() / 2.0D, -absoluteMaxSize, absoluteMaxSize);
        }

        @Override
        public double getSize() {
            double d0 = (double) (millis() - lerpBegin) / lerpDuration;
            return d0 < 1.0D ? from + d0 * (to - from) : to;
        }

        @Override
        public double getLerpSpeed() {
            return Math.abs(from - to) / (double) (lerpEnd - lerpBegin);
        }

        @Override
        public long getLerpRemainingTime() {
            return lerpEnd - millis();
        }

        @Override
        public double getLerpTarget() {
            return to;
        }

        @Override
        public BorderStatus getStatus() {
            return to < from ? BorderStatus.SHRINKING : BorderStatus.GROWING;
        }

        @Override
        public void onCenterChange() {}

        @Override
        public void onAbsoluteMaxSizeChange() {}

        @Override
        public BorderExtent update() {
            return getLerpRemainingTime() <= 0L ? new StaticBorderExtent(to) : this;
        }
    }

    class StaticBorderExtent implements BorderExtent {

        private final double size;
        private double minX;
        private double minZ;
        private double maxX;
        private double maxZ;

        StaticBorderExtent(double size) {
            this.size = size;
            updateBox();
        }

        @Override
        public double getMinX() {
            return minX;
        }

        @Override
        public double getMaxX() {
            return maxX;
        }

        @Override
        public double getMinZ() {
            return minZ;
        }

        @Override
        public double getMaxZ() {
            return maxZ;
        }

        @Override
        public double getSize() {
            return size;
        }

        @Override
        public BorderStatus getStatus() {
            return BorderStatus.STATIONARY;
        }

        @Override
        public double getLerpSpeed() {
            return 0.0D;
        }

        @Override
        public long getLerpRemainingTime() {
            return 0L;
        }

        @Override
        public double getLerpTarget() {
            return size;
        }

        private void updateBox() {
            minX = clamp(getCenterX() - size / 2.0D, -absoluteMaxSize, absoluteMaxSize);
            minZ = clamp(getCenterZ() - size / 2.0D, -absoluteMaxSize, absoluteMaxSize);
            maxX = clamp(getCenterX() + size / 2.0D, -absoluteMaxSize, absoluteMaxSize);
            maxZ = clamp(getCenterZ() + size / 2.0D, -absoluteMaxSize, absoluteMaxSize);
        }

        @Override
        public void onAbsoluteMaxSizeChange() {
            updateBox();
        }

        @Override
        public void onCenterChange() {
            updateBox();
        }

        @Override
        public BorderExtent update() {
            return this;
        }
    }
}
