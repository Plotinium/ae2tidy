package plotinium.ae2tidy.part;

/** When the bus forgets an accepted entry that is no longer in the chest. */
public enum ForgetMode {
    NEVER, AFTER_TIME, IMMEDIATELY;

    /** The delays the player can choose for {@link #AFTER_TIME}, in seconds. */
    public static final int[] DELAYS = { 30, 60, 300 };
    public static final int DEFAULT_DELAY = 300;

    /** The next mode of the button, in the order never, after a time, immediately. */
    public ForgetMode next() {
        return values()[(ordinal() + 1) % values().length];
    }

    public static boolean isValidDelay(int seconds) {
        for (int d : DELAYS) {
            if (d == seconds) {
                return true;
            }
        }
        return false;
    }
}
