package dev.arena.minecraftpvpai;

/** User-selected, client-observable fallback rule for swapping a hotbar Totem into the offhand. */
final class TotemPolicy {
    static final double LOW_HEALTH_THRESHOLD = 3.0D;

    private TotemPolicy() {
    }

    /** Current code policy: health <= 3.0 game units, or both food and shields are absent. */
    static boolean shouldEquip(double health, boolean hasFood, boolean hasShield) {
        return health <= LOW_HEALTH_THRESHOLD || (!hasFood && !hasShield);
    }

    /** Only the low-health trigger is urgent enough to replace an offhand shield. */
    static boolean mayReplaceOffhandShield(double health) {
        return health <= LOW_HEALTH_THRESHOLD;
    }
}
