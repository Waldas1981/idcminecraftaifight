package dev.arena.minecraftpvpai;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Hotbar, food, shield and melee attack decisions for the first PvP profile. */
final class MeleeCombatController {
    private static final double MELEE_RANGE = 3.0D;
    private static final float ATTACK_COOLDOWN_THRESHOLD = 0.92F;
    private long nextHealTick;
    private long healUntilTick;

    record Plan(boolean useItem, boolean healing, boolean blockingWithShield,
                boolean hasMeleeWeapon, String action) {
        static Plan idle() {
            return new Plan(false, false, false, false, "Idle");
        }
    }

    Plan plan(Player self, Player target, double distance, long tick) {
        Inventory inventory = self.getInventory();
        boolean targetHasShield = target.getMainHandItem().is(Items.SHIELD)
                || target.getOffhandItem().is(Items.SHIELD);
        int weaponSlot = findBestWeapon(inventory, targetHasShield);

        if (this.healUntilTick <= tick && tick >= this.nextHealTick
                && PvpAiConfig.autoHeal && self.getHealth() <= PvpAiConfig.healAtHealth) {
            int foodSlot = findGoldenApple(inventory);
            if (foodSlot >= 0) {
                inventory.setSelectedSlot(foodSlot);
                this.healUntilTick = tick + 38L;
                this.nextHealTick = tick + 100L;
            }
        }

        boolean healing = tick < this.healUntilTick && isGoldenApple(self.getMainHandItem());
        if (!healing && PvpAiConfig.autoSelectWeapon && weaponSlot >= 0) {
            inventory.setSelectedSlot(weaponSlot);
        }

        boolean hasMeleeWeapon = isSword(self.getMainHandItem()) || isAxe(self.getMainHandItem());
        boolean targetHasAxe = isAxe(target.getMainHandItem());
        boolean blocking = !healing && PvpAiConfig.autoShield
                && self.getOffhandItem().is(Items.SHIELD)
                && !targetHasAxe
                && distance <= 4.2D
                && self.getHealth() <= 12.0F;
        boolean useItem = healing || blocking;

        String action;
        if (healing) {
            action = "Healing and retreating";
        } else if (blocking) {
            action = "Blocking with offhand shield";
        } else if (!hasMeleeWeapon && PvpAiConfig.autoSelectWeapon && weaponSlot < 0) {
            action = "No sword/axe found in hotbar";
        } else if (!hasMeleeWeapon) {
            action = "No sword/axe in hand";
        } else {
            action = "Combat ready";
        }
        return new Plan(useItem, healing, blocking, hasMeleeWeapon, action);
    }

    boolean tryAttack(Minecraft client, Player self, Player target, double distance, Plan plan) {
        if (plan.healing() || plan.blockingWithShield() || distance > MELEE_RANGE
                || !self.hasLineOfSight(target) || !plan.hasMeleeWeapon()) {
            return false;
        }
        if (self.getAttackStrengthScale(0.5F) < ATTACK_COOLDOWN_THRESHOLD) return false;

        Vec3 eye = self.getEyePosition();
        Vec3 targetEye = target.getEyePosition();
        double dx = targetEye.x - eye.x;
        double dy = targetEye.y - eye.y;
        double dz = targetEye.z - eye.z;
        float desiredYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0D);
        float desiredPitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        float yawError = Math.abs(Mth.wrapDegrees(desiredYaw - self.getYRot()));
        float pitchError = Math.abs(desiredPitch - self.getXRot());
        if (yawError > 8.0F || pitchError > 10.0F) return false;

        InputConstants.Key attackKey = KeyMappingHelper.getBoundKeyOf(client.options.keyAttack);
        KeyMapping.click(attackKey);
        return true;
    }

    void reset() {
        this.nextHealTick = 0L;
        this.healUntilTick = 0L;
    }

    private static int findBestWeapon(Inventory inventory, boolean preferAxe) {
        int bestSlot = -1;
        int bestScore = -1;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = inventory.getItem(slot);
            int swordRank = swordRank(stack);
            int axeRank = axeRank(stack);
            if (swordRank < 0 && axeRank < 0) continue;
            int score = Math.max(swordRank, axeRank) * 10;
            if (preferAxe && axeRank >= 0) score += 4;
            if (!preferAxe && swordRank >= 0) score += 4;
            if (score > bestScore) {
                bestScore = score;
                bestSlot = slot;
            }
        }
        return bestSlot;
    }

    private static int findGoldenApple(Inventory inventory) {
        for (int slot = 0; slot < 9; slot++) {
            if (isGoldenApple(inventory.getItem(slot))) return slot;
        }
        return -1;
    }

    private static boolean isGoldenApple(ItemStack stack) {
        return stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE);
    }

    private static boolean isSword(ItemStack stack) {
        return swordRank(stack) >= 0;
    }

    private static boolean isAxe(ItemStack stack) {
        return axeRank(stack) >= 0;
    }

    private static int swordRank(ItemStack stack) {
        if (stack.is(Items.NETHERITE_SWORD)) return 6;
        if (stack.is(Items.DIAMOND_SWORD)) return 5;
        if (stack.is(Items.IRON_SWORD)) return 4;
        if (stack.is(Items.COPPER_SWORD)) return 3;
        if (stack.is(Items.STONE_SWORD)) return 2;
        if (stack.is(Items.GOLDEN_SWORD)) return 1;
        if (stack.is(Items.WOODEN_SWORD)) return 0;
        return -1;
    }

    private static int axeRank(ItemStack stack) {
        if (stack.is(Items.NETHERITE_AXE)) return 6;
        if (stack.is(Items.DIAMOND_AXE)) return 5;
        if (stack.is(Items.IRON_AXE)) return 4;
        if (stack.is(Items.COPPER_AXE)) return 3;
        if (stack.is(Items.STONE_AXE)) return 2;
        if (stack.is(Items.GOLDEN_AXE)) return 1;
        if (stack.is(Items.WOODEN_AXE)) return 0;
        return -1;
    }
}
