package dev.arena.minecraftpvpai;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.phys.Vec3;

/** Hotbar, food, potion, shield, hazard recovery, and melee attack decisions. */
final class MeleeCombatController {
    private static final double MELEE_RANGE = 3.0D;
    private static final float ATTACK_COOLDOWN_THRESHOLD = 0.92F;
    private long nextHealTick;
    private long healUntilTick;

    record Plan(boolean useItem, boolean healing, boolean eatingFood, boolean drinkingPotion,
                boolean blockingWithShield, boolean placingWater, boolean breakingCobweb,
                boolean consumingItem, boolean hasMeleeWeapon, String action) {
        static Plan idle() {
            return new Plan(false, false, false, false, false, false, false,
                    false, false, "Idle");
        }
    }

    Plan plan(Player self, Player target, double distance, long tick,
              HazardAssessment hazard, boolean waterAllowed) {
        Inventory inventory = self.getInventory();

        if (hazard.needsEscape()) {
            if (hazard.burning() && !hazard.inLava() && PvpAiConfig.autoUseWaterBucket && waterAllowed) {
                int waterSlot = findWaterBucket(inventory);
                if (waterSlot >= 0) {
                    inventory.setSelectedSlot(waterSlot);
                    return new Plan(true, false, false, false, false, true, false,
                            false, false, "Placing water to extinguish fire");
                }
            }

            if ((hazard.inLava() || hazard.nearbyHeat() || hazard.burning())
                    && PvpAiConfig.autoUsePotions && !self.hasEffect(MobEffects.FIRE_RESISTANCE)) {
                int fireResistanceSlot = findPotionWithEffect(inventory, MobEffects.FIRE_RESISTANCE);
                if (fireResistanceSlot >= 0) {
                    inventory.setSelectedSlot(fireResistanceSlot);
                    return potionPlan("Drinking Fire Resistance potion");
                }
            }

            if ((hazard.burning() || hazard.inLava()) && PvpAiConfig.autoUseWaterBucket && waterAllowed) {
                int waterSlot = findWaterBucket(inventory);
                if (waterSlot >= 0) {
                    inventory.setSelectedSlot(waterSlot);
                    return new Plan(true, false, false, false, false, true, false,
                            false, false, "Placing water to escape " + hazard.description());
                }
            }

            if (hazard.inCobweb()) {
                if (PvpAiConfig.autoSelectWeapon) {
                    int swordSlot = findBestSword(inventory);
                    if (swordSlot >= 0) inventory.setSelectedSlot(swordSlot);
                }
                return new Plan(false, false, false, false, false, false, true,
                        false, false, "Breaking out of cobweb");
            }

            // Safety movement takes precedence over eating, buffs, shielding, and attacks.
            return Plan.idle();
        }

        if (target == null) return Plan.idle();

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
        if (healing) {
            return new Plan(true, true, false, false, false, false, false,
                    true, false, "Eating golden apple");
        }

        if (PvpAiConfig.autoUsePotions && self.getHealth() <= PvpAiConfig.healAtHealth
                && self.getHealth() < self.getMaxHealth()) {
            int healingPotionSlot = findPotionWithEffect(inventory, MobEffects.INSTANT_HEALTH);
            if (healingPotionSlot < 0 && !self.hasEffect(MobEffects.REGENERATION)) {
                healingPotionSlot = findPotionWithEffect(inventory, MobEffects.REGENERATION);
            }
            if (healingPotionSlot >= 0) {
                inventory.setSelectedSlot(healingPotionSlot);
                return potionPlan("Drinking a healing potion");
            }
        }

        if (PvpAiConfig.autoEatFood && self.getFoodData().getFoodLevel() <= PvpAiConfig.eatAtFoodLevel) {
            int foodSlot = findRegularFood(inventory);
            if (foodSlot >= 0) {
                inventory.setSelectedSlot(foodSlot);
                return new Plan(true, false, true, false, false, false, false,
                        true, false, "Eating food and creating space");
            }
        }

        if (PvpAiConfig.autoUsePotions && distance > MELEE_RANGE + 0.5D
                && self.getHealth() > PvpAiConfig.healAtHealth + 1.0D) {
            if (!self.hasEffect(MobEffects.STRENGTH)) {
                int strengthPotionSlot = findPotionWithEffect(inventory, MobEffects.STRENGTH);
                if (strengthPotionSlot >= 0) {
                    inventory.setSelectedSlot(strengthPotionSlot);
                    return potionPlan("Drinking Strength potion");
                }
            }
            if (!self.hasEffect(MobEffects.SPEED)) {
                int speedPotionSlot = findPotionWithEffect(inventory, MobEffects.SPEED);
                if (speedPotionSlot >= 0) {
                    inventory.setSelectedSlot(speedPotionSlot);
                    return potionPlan("Drinking Speed potion");
                }
            }
        }

        if (!healing && PvpAiConfig.autoSelectWeapon && weaponSlot >= 0) {
            inventory.setSelectedSlot(weaponSlot);
        }

        boolean hasMeleeWeapon = isSword(self.getMainHandItem()) || isAxe(self.getMainHandItem());
        boolean targetHasAxe = isAxe(target.getMainHandItem());
        boolean blocking = PvpAiConfig.autoShield
                && self.getOffhandItem().is(Items.SHIELD)
                && !targetHasAxe
                && distance <= 4.2D
                && self.getHealth() <= 12.0F;

        String action;
        if (blocking) {
            action = "Blocking with offhand shield";
        } else if (!hasMeleeWeapon && PvpAiConfig.autoSelectWeapon && weaponSlot < 0) {
            action = "No sword/axe found in hotbar";
        } else if (!hasMeleeWeapon) {
            action = "No sword/axe in hand";
        } else if (this.shouldWaitForFallingHit(self)) {
            action = "Timing a falling melee hit";
        } else {
            action = "Combat ready";
        }
        return new Plan(blocking, false, false, false, blocking, false, false,
                false, hasMeleeWeapon, action);
    }

    boolean tryAttack(Minecraft client, Player self, Player target, double distance, Plan plan) {
        if (plan.useItem() || plan.consumingItem() || plan.placingWater() || plan.breakingCobweb()
                || distance > MELEE_RANGE || !self.hasLineOfSight(target) || !plan.hasMeleeWeapon()) {
            return false;
        }
        if (self.getAttackStrengthScale(0.5F) < ATTACK_COOLDOWN_THRESHOLD) return false;
        if (this.shouldWaitForFallingHit(self)) return false;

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

    private boolean shouldWaitForFallingHit(Player self) {
        return PvpAiConfig.preferFallingHits
                && !self.onGround()
                && !(self.fallDistance > 0.0F && self.getDeltaMovement().y < 0.0D
                && !self.isSprinting());
    }

    private static Plan potionPlan(String action) {
        return new Plan(true, false, false, true, false, false, false,
                true, false, action);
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

    private static int findBestSword(Inventory inventory) {
        int bestSlot = -1;
        int bestRank = -1;
        for (int slot = 0; slot < 9; slot++) {
            int rank = swordRank(inventory.getItem(slot));
            if (rank > bestRank) {
                bestRank = rank;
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

    private static int findRegularFood(Inventory inventory) {
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty() || stack.get(DataComponents.FOOD) == null
                    || isGoldenApple(stack) || isRiskyFood(stack)) {
                continue;
            }
            return slot;
        }
        return -1;
    }

    private static int findWaterBucket(Inventory inventory) {
        for (int slot = 0; slot < 9; slot++) {
            if (inventory.getItem(slot).is(Items.WATER_BUCKET)) return slot;
        }
        return -1;
    }

    private static int findPotionWithEffect(Inventory inventory, Holder<MobEffect> desiredEffect) {
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(Items.POTION) && containsEffect(stack, desiredEffect)) return slot;
        }
        return -1;
    }

    private static boolean containsEffect(ItemStack stack, Holder<MobEffect> desiredEffect) {
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents == null) return false;
        boolean foundDesiredEffect = false;
        for (MobEffectInstance instance : contents.getAllEffects()) {
            if (instance.getEffect().value().getCategory() != MobEffectCategory.BENEFICIAL) return false;
            if (instance.getEffect().is(desiredEffect)) foundDesiredEffect = true;
        }
        return foundDesiredEffect;
    }

    private static boolean isGoldenApple(ItemStack stack) {
        return stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE);
    }

    private static boolean isRiskyFood(ItemStack stack) {
        return stack.is(Items.CHORUS_FRUIT)
                || stack.is(Items.POISONOUS_POTATO)
                || stack.is(Items.SUSPICIOUS_STEW)
                || stack.is(Items.PUFFERFISH)
                || stack.is(Items.RAW_CHICKEN)
                || stack.is(Items.ROTTEN_FLESH)
                || stack.is(Items.SPIDER_EYE);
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
