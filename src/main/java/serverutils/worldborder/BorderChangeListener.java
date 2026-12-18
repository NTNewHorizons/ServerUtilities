package serverutils.worldborder;

/** Backport of modern {@code BorderChangeListener}. */
public interface BorderChangeListener {

    void onBorderSizeSet(WorldBorder border, double size);

    void onBorderSizeLerping(WorldBorder border, double from, double to, long durationMs);

    void onBorderCenterSet(WorldBorder border, double x, double z);

    void onBorderSetWarningTime(WorldBorder border, int time);

    void onBorderSetWarningBlocks(WorldBorder border, int blocks);

    void onBorderSetDamagePerBlock(WorldBorder border, double damage);

    void onBorderSetDamageSafeZone(WorldBorder border, double safeZone);
}
