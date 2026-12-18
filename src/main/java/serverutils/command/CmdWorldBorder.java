package serverutils.command;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraftforge.common.DimensionManager;

import serverutils.ServerUtilities;
import serverutils.lib.command.CmdBase;
import serverutils.worldborder.WorldBorder;
import serverutils.worldborder.WorldBorders;

/**
 * Backport of the modern {@code /worldborder} command. It acts on the dimension the sender is in (the console uses the
 * overworld). {@code /worldborder in <dimension> ...} picks another dimension.
 *
 * <pre>
 * /worldborder add &lt;distance&gt; [time]
 * /worldborder set &lt;distance&gt; [time]
 * /worldborder center &lt;x&gt; &lt;z&gt;
 * /worldborder damage amount &lt;damagePerBlock&gt;
 * /worldborder damage buffer &lt;distance&gt;
 * /worldborder warning distance &lt;distance&gt;
 * /worldborder warning time &lt;time&gt;
 * /worldborder get
 * </pre>
 *
 * Time is in seconds, like vanilla; {@code s}, {@code m}, {@code h} and {@code d} suffixes are also accepted.
 */
public class CmdWorldBorder extends CmdBase {

    private static final List<String> SUBCOMMANDS = Arrays
            .asList("add", "set", "center", "damage", "warning", "get", "in");

    public CmdWorldBorder() {
        super("worldborder", Level.OP);
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "commands.worldborder.usage";
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        int dim = sender.getEntityWorld() == null ? 0 : sender.getEntityWorld().provider.dimensionId;

        if (args.length >= 2 && args[0].equalsIgnoreCase("in")) {
            dim = parseInt(sender, args[1]);

            if (!DimensionManager.isDimensionRegistered(dim)) {
                throw ServerUtilities.error(sender, "commands.worldborder.unknown_dimension", dim);
            }

            args = Arrays.copyOfRange(args, 2, args.length);
        }

        if (args.length < 1) {
            throw new WrongUsageException(getCommandUsage(sender));
        }

        WorldBorder border = WorldBorders.getServer(dim);

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "add":
                checkArgs(sender, args, 2);
                setSize(
                        sender,
                        border,
                        border.getLerpTarget()
                                + parseDoubleBounded(sender, args[1], -WorldBorder.MAX_SIZE, WorldBorder.MAX_SIZE),
                        args.length > 2 ? parseTime(sender, args[2]) : 0L);
                break;
            case "set":
                checkArgs(sender, args, 2);
                setSize(
                        sender,
                        border,
                        parseDoubleBounded(sender, args[1], -WorldBorder.MAX_SIZE, WorldBorder.MAX_SIZE),
                        args.length > 2 ? parseTime(sender, args[2]) : 0L);
                break;
            case "center": {
                checkArgs(sender, args, 3);
                double x = func_110666_a(sender, sender.getPlayerCoordinates().posX + 0.5D, args[1]);
                double z = func_110666_a(sender, sender.getPlayerCoordinates().posZ + 0.5D, args[2]);
                setCenter(sender, border, x, z);
                break;
            }
            case "damage":
                checkArgs(sender, args, 3);

                if (args[1].equalsIgnoreCase("amount")) {
                    double amount = parseDoubleBounded(sender, args[2], 0.0D, Float.MAX_VALUE);

                    if (border.getDamagePerBlock() == amount) {
                        throw ServerUtilities.error(sender, "commands.worldborder.damage.amount.failed");
                    }

                    border.setDamagePerBlock(amount);
                    sender.addChatMessage(
                            ServerUtilities.lang(
                                    sender,
                                    "commands.worldborder.damage.amount.success",
                                    String.format(Locale.ROOT, "%.2f", amount)));
                } else if (args[1].equalsIgnoreCase("buffer")) {
                    double buffer = parseDoubleBounded(sender, args[2], 0.0D, Float.MAX_VALUE);

                    if (border.getDamageSafeZone() == buffer) {
                        throw ServerUtilities.error(sender, "commands.worldborder.damage.buffer.failed");
                    }

                    border.setDamageSafeZone(buffer);
                    sender.addChatMessage(
                            ServerUtilities.lang(
                                    sender,
                                    "commands.worldborder.damage.buffer.success",
                                    String.format(Locale.ROOT, "%.2f", buffer)));
                } else {
                    throw new WrongUsageException(getCommandUsage(sender));
                }
                break;
            case "warning":
                checkArgs(sender, args, 3);

                if (args[1].equalsIgnoreCase("distance")) {
                    int distance = parseIntWithMin(sender, args[2], 0);

                    if (border.getWarningBlocks() == distance) {
                        throw ServerUtilities.error(sender, "commands.worldborder.warning.distance.failed");
                    }

                    border.setWarningBlocks(distance);
                    sender.addChatMessage(
                            ServerUtilities.lang(sender, "commands.worldborder.warning.distance.success", distance));
                } else if (args[1].equalsIgnoreCase("time")) {
                    int time = (int) Math.min(Integer.MAX_VALUE, parseTime(sender, args[2]) / 1000L);

                    if (border.getWarningTime() == time) {
                        throw ServerUtilities.error(sender, "commands.worldborder.warning.time.failed");
                    }

                    border.setWarningTime(time);
                    sender.addChatMessage(
                            ServerUtilities.lang(sender, "commands.worldborder.warning.time.success", time));
                } else {
                    throw new WrongUsageException(getCommandUsage(sender));
                }
                break;
            case "get": {
                double size = border.getSize();
                sender.addChatMessage(
                        ServerUtilities.lang(
                                sender,
                                "commands.worldborder.get",
                                String.format(Locale.ROOT, "%.0f", size),
                                String.format(Locale.ROOT, "%.1f", border.getCenterX()),
                                String.format(Locale.ROOT, "%.1f", border.getCenterZ())));
                break;
            }
            default:
                throw new WrongUsageException(getCommandUsage(sender));
        }
    }

    private static void setCenter(ICommandSender sender, WorldBorder border, double x, double z) {
        if (border.getCenterX() == x && border.getCenterZ() == z) {
            throw ServerUtilities.error(sender, "commands.worldborder.center.failed");
        }

        if (Math.abs(x) > WorldBorder.MAX_CENTER_COORDINATE || Math.abs(z) > WorldBorder.MAX_CENTER_COORDINATE) {
            throw ServerUtilities
                    .error(sender, "commands.worldborder.set.failed.far", WorldBorder.MAX_CENTER_COORDINATE);
        }

        border.setCenter(x, z);
        sender.addChatMessage(
                ServerUtilities.lang(
                        sender,
                        "commands.worldborder.center.success",
                        String.format(Locale.ROOT, "%.2f", x),
                        String.format(Locale.ROOT, "%.2f", z)));
    }

    /** Same checks and messages as modern {@code WorldBorderCommand#setSize}. */
    private static void setSize(ICommandSender sender, WorldBorder border, double size, long timeMs) {
        double current = border.getSize();

        if (current == size) {
            throw ServerUtilities.error(sender, "commands.worldborder.set.failed.nochange");
        } else if (size < 1.0D) {
            throw ServerUtilities.error(sender, "commands.worldborder.set.failed.small");
        } else if (size > WorldBorder.MAX_SIZE) {
            throw ServerUtilities.error(
                    sender,
                    "commands.worldborder.set.failed.big",
                    String.format(Locale.ROOT, "%.0f", WorldBorder.MAX_SIZE));
        }

        if (timeMs > 0L) {
            border.lerpSizeBetween(current, size, timeMs);
            sender.addChatMessage(
                    ServerUtilities.lang(
                            sender,
                            size > current ? "commands.worldborder.set.grow" : "commands.worldborder.set.shrink",
                            String.format(Locale.ROOT, "%.1f", size),
                            Long.toString(timeMs / 1000L)));
        } else {
            border.setSize(size);
            sender.addChatMessage(
                    ServerUtilities.lang(
                            sender,
                            "commands.worldborder.set.immediate",
                            String.format(Locale.ROOT, "%.1f", size)));
        }
    }

    /** Seconds by default; accepts t (ticks), s, m, h and d suffixes. */
    static long parseTime(ICommandSender sender, String arg) {
        String s = arg.toLowerCase(Locale.ROOT).trim();
        double multiplier = 1000.0D;

        if (!s.isEmpty()) {
            char unit = s.charAt(s.length() - 1);

            switch (unit) {
                case 't':
                    multiplier = 50.0D;
                    break;
                case 's':
                    multiplier = 1000.0D;
                    break;
                case 'm':
                    multiplier = 60000.0D;
                    break;
                case 'h':
                    multiplier = 3600000.0D;
                    break;
                case 'd':
                    multiplier = 86400000.0D;
                    break;
                default:
                    unit = 0;
            }

            if (unit != 0) {
                s = s.substring(0, s.length() - 1);
            }
        }

        double value = parseDoubleBounded(sender, s, 0.0D, Double.MAX_VALUE);
        return (long) Math.min(Long.MAX_VALUE / 2, value * multiplier);
    }

    @Override
    public List<String> addTabCompletionOptions(ICommandSender sender, String[] args) {
        if (args.length == 1) {
            return getListOfStringsFromIterableMatchingLastWord(args, SUBCOMMANDS);
        }

        int offset = 0;

        if (args[0].equalsIgnoreCase("in")) {
            if (args.length == 2) {
                return getListOfStringsMatchingLastWord(args, dimensionIds());
            }

            offset = 2;

            if (args.length == 3) {
                return getListOfStringsFromIterableMatchingLastWord(args, SUBCOMMANDS.subList(0, 6));
            }
        }

        if (args.length == offset + 2) {
            String sub = args[offset].toLowerCase(Locale.ROOT);

            if (sub.equals("damage")) {
                return getListOfStringsMatchingLastWord(args, "amount", "buffer");
            } else if (sub.equals("warning")) {
                return getListOfStringsMatchingLastWord(args, "distance", "time");
            } else if (sub.equals("center")) {
                return getListOfStringsMatchingLastWord(args, "~");
            }
        } else if (args.length == offset + 3 && args[offset].equalsIgnoreCase("center")) {
            return getListOfStringsMatchingLastWord(args, "~");
        }

        return Collections.emptyList();
    }

    static String[] dimensionIds() {
        Integer[] ids = DimensionManager.getIDs();
        String[] out = new String[ids.length];

        for (int i = 0; i < ids.length; i++) {
            out[i] = Integer.toString(ids[i]);
        }

        return out;
    }
}
