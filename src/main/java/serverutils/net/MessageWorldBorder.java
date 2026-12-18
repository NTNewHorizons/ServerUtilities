package serverutils.net;

import net.minecraft.client.Minecraft;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import serverutils.lib.io.DataIn;
import serverutils.lib.io.DataOut;
import serverutils.lib.net.MessageToClient;
import serverutils.lib.net.NetworkWrapper;
import serverutils.worldborder.WorldBorder;
import serverutils.worldborder.WorldBorders;

/**
 * One message covering all of modern Minecraft's border packets: {@code ClientboundInitializeBorderPacket},
 * {@code SetBorderSize}, {@code SetBorderLerpSize}, {@code SetBorderCenter}, {@code SetBorderWarningDelay} and
 * {@code SetBorderWarningDistance}.
 */
public class MessageWorldBorder extends MessageToClient {

    private static final int INITIALIZE = 0;
    private static final int SET_SIZE = 1;
    private static final int LERP_SIZE = 2;
    private static final int SET_CENTER = 3;
    private static final int WARNING_TIME = 4;
    private static final int WARNING_BLOCKS = 5;

    private int action;
    private int dim;
    private double centerX, centerZ;
    private double oldSize, newSize;
    private long lerpTime;
    private int absoluteMaxSize;
    private int warningBlocks, warningTime;
    private double damagePerBlock, damageSafeZone;

    public MessageWorldBorder() {}

    /** Initialize packet: the full border state. */
    public MessageWorldBorder(int dim, WorldBorder border) {
        this.action = INITIALIZE;
        this.dim = dim;
        this.centerX = border.getCenterX();
        this.centerZ = border.getCenterZ();
        this.oldSize = border.getSize();
        this.newSize = border.getLerpTarget();
        this.lerpTime = Math.max(0L, border.getLerpRemainingTime());
        this.absoluteMaxSize = border.getAbsoluteMaxSize();
        this.warningBlocks = border.getWarningBlocks();
        this.warningTime = border.getWarningTime();
        this.damagePerBlock = border.getDamagePerBlock();
        this.damageSafeZone = border.getDamageSafeZone();
    }

    private static MessageWorldBorder of(int action, int dim) {
        MessageWorldBorder m = new MessageWorldBorder();
        m.action = action;
        m.dim = dim;
        return m;
    }

    public static MessageWorldBorder size(int dim, double size) {
        MessageWorldBorder m = of(SET_SIZE, dim);
        m.newSize = size;
        return m;
    }

    public static MessageWorldBorder lerpSize(int dim, double from, double to, long durationMs) {
        MessageWorldBorder m = of(LERP_SIZE, dim);
        m.oldSize = from;
        m.newSize = to;
        m.lerpTime = durationMs;
        return m;
    }

    public static MessageWorldBorder center(int dim, double x, double z) {
        MessageWorldBorder m = of(SET_CENTER, dim);
        m.centerX = x;
        m.centerZ = z;
        return m;
    }

    public static MessageWorldBorder warningTime(int dim, int time) {
        MessageWorldBorder m = of(WARNING_TIME, dim);
        m.warningTime = time;
        return m;
    }

    public static MessageWorldBorder warningBlocks(int dim, int blocks) {
        MessageWorldBorder m = of(WARNING_BLOCKS, dim);
        m.warningBlocks = blocks;
        return m;
    }

    @Override
    public NetworkWrapper getWrapper() {
        return ServerUtilitiesNetHandler.GENERAL;
    }

    @Override
    public void writeData(DataOut data) {
        data.writeByte(action);
        data.writeInt(dim);

        switch (action) {
            case INITIALIZE:
                data.writeDouble(centerX);
                data.writeDouble(centerZ);
                data.writeDouble(oldSize);
                data.writeDouble(newSize);
                data.writeLong(lerpTime);
                data.writeInt(absoluteMaxSize);
                data.writeInt(warningBlocks);
                data.writeInt(warningTime);
                data.writeDouble(damagePerBlock);
                data.writeDouble(damageSafeZone);
                break;
            case SET_SIZE:
                data.writeDouble(newSize);
                break;
            case LERP_SIZE:
                data.writeDouble(oldSize);
                data.writeDouble(newSize);
                data.writeLong(lerpTime);
                break;
            case SET_CENTER:
                data.writeDouble(centerX);
                data.writeDouble(centerZ);
                break;
            case WARNING_TIME:
                data.writeInt(warningTime);
                break;
            case WARNING_BLOCKS:
                data.writeInt(warningBlocks);
                break;
        }
    }

    @Override
    public void readData(DataIn data) {
        action = data.readByte();
        dim = data.readInt();

        switch (action) {
            case INITIALIZE:
                centerX = data.readDouble();
                centerZ = data.readDouble();
                oldSize = data.readDouble();
                newSize = data.readDouble();
                lerpTime = data.readLong();
                absoluteMaxSize = data.readInt();
                warningBlocks = data.readInt();
                warningTime = data.readInt();
                damagePerBlock = data.readDouble();
                damageSafeZone = data.readDouble();
                break;
            case SET_SIZE:
                newSize = data.readDouble();
                break;
            case LERP_SIZE:
                oldSize = data.readDouble();
                newSize = data.readDouble();
                lerpTime = data.readLong();
                break;
            case SET_CENTER:
                centerX = data.readDouble();
                centerZ = data.readDouble();
                break;
            case WARNING_TIME:
                warningTime = data.readInt();
                break;
            case WARNING_BLOCKS:
                warningBlocks = data.readInt();
                break;
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void onMessage() {
        // Packets arrive on the netty thread; apply them on the client thread like vanilla does.
        Minecraft.getMinecraft().func_152344_a(this::apply);
    }

    @SideOnly(Side.CLIENT)
    private void apply() {
        WorldBorder border = WorldBorders.getClient(dim);

        switch (action) {
            case INITIALIZE:
                border.setCenter(centerX, centerZ);
                if (lerpTime > 0L) {
                    border.lerpSizeBetween(oldSize, newSize, lerpTime);
                } else {
                    border.setSize(newSize);
                }
                border.setAbsoluteMaxSize(absoluteMaxSize);
                border.setWarningBlocks(warningBlocks);
                border.setWarningTime(warningTime);
                border.setDamagePerBlock(damagePerBlock);
                border.setDamageSafeZone(damageSafeZone);
                break;
            case SET_SIZE:
                border.setSize(newSize);
                break;
            case LERP_SIZE:
                border.lerpSizeBetween(oldSize, newSize, lerpTime);
                break;
            case SET_CENTER:
                border.setCenter(centerX, centerZ);
                break;
            case WARNING_TIME:
                border.setWarningTime(warningTime);
                break;
            case WARNING_BLOCKS:
                border.setWarningBlocks(warningBlocks);
                break;
        }
    }
}
