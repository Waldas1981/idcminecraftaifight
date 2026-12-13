package dev.arena.minecraftpvpai;

/** Recognised PvP loadout families. Recognition is inventory-based and never proves server rules. */
enum CombatKit {
    AUTO_DETECT("Auto-detect"),
    SWORD("Sword"),
    AXE_SHIELD("Axe / shield"),
    UHC("UHC-style"),
    POTION("Potion"),
    SMP("SMP / mixed"),
    CRYSTAL("Crystal"),
    MACE("Mace"),
    RANGED("Bow / crossbow"),
    FIST("No melee weapon");

    private final String label;

    CombatKit(String label) {
        this.label = label;
    }

    String label() {
        return this.label;
    }

    boolean hasDedicatedStrategy() {
        return this == SWORD || this == AXE_SHIELD;
    }

    String supportNote() {
        return switch (this) {
            case SWORD -> "Sword/axe melee baseline active";
            case AXE_SHIELD -> "Sword/axe baseline; shield response active";
            case AUTO_DETECT -> "Waiting for an inventory scan";
            case FIST -> "No supported melee weapon detected";
            case UHC -> "Recognised; safe melee / survival baseline only";
            case POTION -> "Recognised; drinkable buffs and healing only";
            case SMP -> "Recognised; safe melee / survival baseline only";
            case CRYSTAL -> "Recognised; crystal attacks are not automated";
            case MACE -> "Recognised; smash attacks are not automated";
            case RANGED -> "Recognised; bow / crossbow attacks are not automated";
        };
    }

    static CombatKit detect(InventorySnapshot inventory) {
        if (inventory.maceCount() > 0) return MACE;
        if (inventory.endCrystalCount() > 0
                && (inventory.obsidianCount() > 0 || inventory.respawnAnchorCount() > 0)) return CRYSTAL;
        if ((inventory.bowCount() > 0 || inventory.crossbowCount() > 0)
                && inventory.cobwebCount() > 0
                && (inventory.waterBucketCount() > 0 || inventory.lavaBucketCount() > 0)
                && inventory.blockStackCount() > 0) return UHC;
        if (inventory.totemCount() > 0 && inventory.shieldCount() > 0
                && (inventory.enderPearlCount() > 0 || inventory.goldenAppleCount() >= 4)) return SMP;
        if (inventory.potionCount() >= 3) return POTION;
        if (inventory.axeCount() > 0 && inventory.shieldCount() > 0) return AXE_SHIELD;
        if (inventory.bowCount() > 0 || inventory.crossbowCount() > 0) return RANGED;
        if (inventory.swordCount() > 0) return SWORD;
        return FIST;
    }
}
