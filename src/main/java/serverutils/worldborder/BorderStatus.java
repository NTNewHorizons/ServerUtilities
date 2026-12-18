package serverutils.worldborder;

/** Backport of modern {@code BorderStatus}: the color the border is rendered with. */
public enum BorderStatus {

    GROWING(0x40FF80),
    SHRINKING(0xFF3030),
    STATIONARY(0x20A0FF);

    private final int color;

    BorderStatus(int color) {
        this.color = color;
    }

    public int getColor() {
        return color;
    }
}
