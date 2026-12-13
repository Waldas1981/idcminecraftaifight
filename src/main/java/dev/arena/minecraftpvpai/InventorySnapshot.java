package dev.arena.minecraftpvpai;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Read-only snapshot of the local player's inventory; it never opens or edits a container. */
record InventorySnapshot(
        CombatKit detectedKit,
        int occupiedSlots,
        int freeMainSlots,
        int swordCount,
        int axeCount,
        int bowCount,
        int crossbowCount,
        int maceCount,
        int shieldCount,
        int totemCount,
        int totemHotbarSlot,
        int foodCount,
        int goldenAppleCount,
        int potionCount,
        int blockStackCount,
        int cobwebCount,
        int waterBucketCount,
        int lavaBucketCount,
        int enderPearlCount,
        int endCrystalCount,
        int obsidianCount,
        int respawnAnchorCount,
        int windChargeCount,
        boolean offhandShield,
        List<SlotContent> slotContents) {

    record SlotContent(int slot, String itemId, int count) {
    }

    InventorySnapshot {
        slotContents = List.copyOf(slotContents);
    }

    private static final int HOTBAR_SIZE = 9;
    private static final int MAIN_INVENTORY_SIZE = 36;
    // 36 main slots + 4 armor slots + offhand; deliberately excludes 26.3 body/saddle slots.
    private static final int MAX_PLAYER_INVENTORY_SLOTS = 41;

    static InventorySnapshot scan(Player player) {
        Inventory inventory = player.getInventory();
        int size = Math.min(MAX_PLAYER_INVENTORY_SLOTS, inventory.getContainerSize());
        int occupied = 0;
        int freeMain = 0;
        int swords = 0;
        int axes = 0;
        int bows = 0;
        int crossbows = 0;
        int maces = 0;
        int shields = 0;
        int totems = 0;
        int totemHotbarSlot = -1;
        int foods = 0;
        int goldenApples = 0;
        int potions = 0;
        int blockStacks = 0;
        int cobwebs = 0;
        int waterBuckets = 0;
        int lavaBuckets = 0;
        int pearls = 0;
        int crystals = 0;
        int obsidian = 0;
        int anchors = 0;
        int windCharges = 0;
        List<SlotContent> slotContents = new ArrayList<>();

        for (int slot = 0; slot < size; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty()) {
                if (slot < MAIN_INVENTORY_SIZE) freeMain++;
                continue;
            }
            occupied++;
            slotContents.add(new SlotContent(slot,
                    BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getCount()));
            if (isSword(stack)) swords++;
            if (isAxe(stack)) axes++;
            if (stack.is(Items.BOW)) bows++;
            if (stack.is(Items.CROSSBOW)) crossbows++;
            if (stack.is(Items.MACE)) maces++;
            if (stack.is(Items.SHIELD)) shields++;
            if (stack.is(Items.TOTEM_OF_UNDYING)) {
                totems++;
                if (slot < HOTBAR_SIZE && totemHotbarSlot < 0) totemHotbarSlot = slot;
            }
            if (stack.get(DataComponents.FOOD) != null) foods++;
            if (stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE)) goldenApples++;
            if (stack.is(Items.POTION) || stack.is(Items.SPLASH_POTION) || stack.is(Items.LINGERING_POTION)) potions++;
            if (stack.getItem() instanceof BlockItem) blockStacks++;
            if (stack.is(Items.COBWEB)) cobwebs++;
            if (stack.is(Items.WATER_BUCKET)) waterBuckets++;
            if (stack.is(Items.LAVA_BUCKET)) lavaBuckets++;
            if (stack.is(Items.ENDER_PEARL)) pearls++;
            if (stack.is(Items.END_CRYSTAL)) crystals++;
            if (stack.is(Items.OBSIDIAN)) obsidian++;
            if (stack.is(Items.RESPAWN_ANCHOR)) anchors++;
            if (stack.is(Items.WIND_CHARGE)) windCharges++;
        }

        ItemStack offhand = player.getOffhandItem();
        boolean offhandShield = offhand.is(Items.SHIELD);
        if (offhandShield && shields == 0) shields = 1;
        if (offhand.is(Items.TOTEM_OF_UNDYING) && totems == 0) totems = 1;
        if (offhand.get(DataComponents.FOOD) != null && foods == 0) foods = 1;
        InventorySnapshot snapshot = new InventorySnapshot(
                CombatKit.FIST, occupied, freeMain, swords, axes, bows, crossbows, maces,
                shields, totems, totemHotbarSlot, foods, goldenApples, potions, blockStacks,
                cobwebs, waterBuckets, lavaBuckets, pearls, crystals, obsidian, anchors,
                windCharges, offhandShield, slotContents);
        return new InventorySnapshot(
                CombatKit.detect(snapshot), snapshot.occupiedSlots(), snapshot.freeMainSlots(),
                snapshot.swordCount(), snapshot.axeCount(), snapshot.bowCount(), snapshot.crossbowCount(),
                snapshot.maceCount(), snapshot.shieldCount(), snapshot.totemCount(), snapshot.totemHotbarSlot(),
                snapshot.foodCount(), snapshot.goldenAppleCount(), snapshot.potionCount(), snapshot.blockStackCount(),
                snapshot.cobwebCount(), snapshot.waterBucketCount(), snapshot.lavaBucketCount(),
                snapshot.enderPearlCount(), snapshot.endCrystalCount(), snapshot.obsidianCount(),
                snapshot.respawnAnchorCount(), snapshot.windChargeCount(), snapshot.offhandShield(),
                snapshot.slotContents());
    }

    boolean hasFood() {
        return this.foodCount > 0;
    }

    boolean hasTotem() {
        return this.totemCount > 0;
    }

    boolean hasCobwebInHotbar() {
        return this.slotContents.stream().anyMatch(slot -> slot.slot() < HOTBAR_SIZE
                && slot.itemId().equals("minecraft:cobweb"));
    }

    boolean hasOpenMainSlot() {
        return this.freeMainSlots > 0;
    }

    String summary() {
        return String.format("%s | sword %d axe %d ranged %d/%d | food %d pots %d shield %d totem %d | web %d blocks %d",
                this.detectedKit.label(), this.swordCount, this.axeCount, this.bowCount,
                this.crossbowCount, this.foodCount, this.potionCount, this.shieldCount,
                this.totemCount, this.cobwebCount, this.blockStackCount);
    }

    static boolean isUsefulPickup(ItemStack stack) {
        return !stack.isEmpty()
                && (isSword(stack) || isAxe(stack)
                || stack.is(Items.BOW) || stack.is(Items.CROSSBOW) || stack.is(Items.MACE)
                || stack.is(Items.SHIELD) || stack.is(Items.TOTEM_OF_UNDYING)
                || stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE)
                || stack.get(DataComponents.FOOD) != null
                || stack.is(Items.POTION) || stack.is(Items.SPLASH_POTION)
                || stack.is(Items.LINGERING_POTION) || stack.is(Items.ENDER_PEARL)
                || stack.is(Items.WATER_BUCKET) || stack.is(Items.LAVA_BUCKET)
                || stack.is(Items.COBWEB) || stack.is(Items.END_CRYSTAL)
                || stack.is(Items.WIND_CHARGE) || stack.getItem() instanceof BlockItem);
    }

    private static boolean isSword(ItemStack stack) {
        return stack.is(Items.WOODEN_SWORD) || stack.is(Items.GOLDEN_SWORD)
                || stack.is(Items.STONE_SWORD) || stack.is(Items.COPPER_SWORD)
                || stack.is(Items.IRON_SWORD) || stack.is(Items.DIAMOND_SWORD)
                || stack.is(Items.NETHERITE_SWORD);
    }

    private static boolean isAxe(ItemStack stack) {
        return stack.is(Items.WOODEN_AXE) || stack.is(Items.GOLDEN_AXE)
                || stack.is(Items.STONE_AXE) || stack.is(Items.COPPER_AXE)
                || stack.is(Items.IRON_AXE) || stack.is(Items.DIAMOND_AXE)
                || stack.is(Items.NETHERITE_AXE);
    }
}
