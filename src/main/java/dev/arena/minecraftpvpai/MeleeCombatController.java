package dev.arena.minecraftpvpai;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Hotbar combat, consumables, shield timing, cobweb placement, Totem swaps, and melee decisions. */
final class MeleeCombatController {
    private static final double MELEE_RANGE = 3.0D;
    private static final double FULL_ATTACK_COOLDOWN_THRESHOLD = 0.92D;
    private long nextHealTick;
    private long healUntilTick;
    private long nextTotemAttemptTick;
    private long nextCobwebAttemptTick;
    private long potionUntilTick;
    private long foodUntilTick;
    private String potionAction = "Drinking a potion";
    private long totemSwapQueuedTick;
    private int totemSourceSlot = -1;
    private int selectedSlotBeforeTotemSwap = -1;
    private boolean totemSwapPending;

    record Plan(boolean useItem, boolean healing, boolean eatingFood, boolean drinkingPotion,
                boolean blockingWithShield, boolean placingWater, boolean breakingCobweb,
                boolean consumingItem, boolean hasMeleeWeapon, String action,
                boolean placingCobweb, int cobwebHotbarSlot) {
        Plan(boolean useItem, boolean healing, boolean eatingFood, boolean drinkingPotion,
             boolean blockingWithShield, boolean placingWater, boolean breakingCobweb,
             boolean consumingItem, boolean hasMeleeWeapon, String action) {
            this(useItem, healing, eatingFood, drinkingPotion, blockingWithShield,
                    placingWater, breakingCobweb, consumingItem, hasMeleeWeapon, action,
                    false, -1);
        }

        static Plan idle() {
            return new Plan(false, false, false, false, false, false, false,
                    false, false, "Idle");
        }
    }

    Plan plan(Minecraft client, Player self, Player target, double distance, long tick,
              HazardAssessment hazard, boolean waterAllowed, InventorySnapshot inventorySnapshot) {
        Inventory inventory = self.getInventory();

        if (hazard.needsEscape()) {
            if ((hazard.burning() || hazard.inLava()) && PvpAiConfig.autoUseWaterBucket && waterAllowed) {
                int waterSlot = findWaterBucket(inventory);
                if (waterSlot >= 0) {
                    inventory.setSelectedSlot(waterSlot);
                    return new Plan(true, false, false, false, false, true, false,
                            false, false, "Placing water to escape " + hazard.description());
                }
            }

            if ((hazard.inLava() || hazard.nearbyHeat() || hazard.burning())
                    && PvpAiConfig.autoUsePotions && !self.hasEffect(MobEffects.FIRE_RESISTANCE)) {
                int fireResistanceSlot = findPotionWithEffect(inventory, MobEffects.FIRE_RESISTANCE);
                if (fireResistanceSlot >= 0) {
                    inventory.setSelectedSlot(fireResistanceSlot);
                    return potionPlan("Drinking Fire Resistance potion", tick);
                }
            }

            if (hazard.inCobweb()) {
                if (PvpAiConfig.autoSelectWeapon) {
                    int swordSlot = findBestSword(inventory);
                    if (swordSlot >= 0) {
                        inventory.setSelectedSlot(swordSlot);
                        return new Plan(false, false, false, false, false, false, true,
                                false, false, "Breaking cobweb with available sword");
                    }
                }
                if (PvpAiConfig.autoUseWaterBucket && waterAllowed) {
                    int waterSlot = findWaterBucket(inventory);
                    if (waterSlot >= 0) {
                        inventory.setSelectedSlot(waterSlot);
                        return new Plan(true, false, false, false, false, true, false,
                                false, false, "Trying water as a cobweb escape fallback");
                    }
                }
                return new Plan(false, false, false, false, false, false, false,
                        false, false, "Trapped in cobweb; no usable sword or water bucket");
            }

            // Visible projectiles and crystals are escaped by movement, not by speculative item use.
            return Plan.idle();
        }

        String totemAction = this.maintainTotem(client, self, inventorySnapshot, tick);
        if (totemAction != null) {
            return new Plan(false, false, false, false, false, false, false,
                    true, false, totemAction);
        }

        boolean safeToPause = target == null || distance >= 5.0D
                || (self.getOffhandItem().is(Items.SHIELD) && distance >= 3.8D
                && !isAxe(target.getMainHandItem()) && !isAxe(target.getOffhandItem()));
        if (this.healUntilTick > tick && isGoldenApple(self.getMainHandItem()) && self.isUsingItem()) {
            if (safeToPause) {
                return new Plan(true, true, false, false, false, false, false,
                        true, false, "Continuing golden-apple use in a safer gap");
            }
            return disengageBeforeUse("Interrupting heal to create space");
        }
        if (this.foodUntilTick > tick && self.getMainHandItem().get(DataComponents.FOOD) != null
                && self.isUsingItem()) {
            if (safeToPause) {
                return new Plan(true, false, true, false, false, false, false,
                        true, false, "Continuing food use in a safer gap");
            }
            return disengageBeforeUse("Interrupting food to create space");
        }
        if (this.potionUntilTick > tick && self.getMainHandItem().is(Items.POTION) && self.isUsingItem()) {
            if (safeToPause) return potionPlan(this.potionAction, tick);
            return disengageBeforeUse("Interrupting potion to create space");
        }
        this.potionUntilTick = 0L;
        this.foodUntilTick = 0L;

        if (target == null) return Plan.idle();

        boolean targetHasShield = target.getMainHandItem().is(Items.SHIELD)
                || target.getOffhandItem().is(Items.SHIELD);
        boolean targetBlockingWithShield = targetHasShield && target.isBlocking();
        int weaponSlot = findBestWeapon(inventory, targetBlockingWithShield);

        if (this.healUntilTick <= tick && tick >= this.nextHealTick
                && PvpAiConfig.autoHeal && self.getHealth() <= PvpAiConfig.healAtHealth) {
            int healingSlot = findGoldenApple(inventory);
            if (healingSlot < 0 && PvpAiConfig.autoUsePotions) {
                healingSlot = findPotionWithEffect(inventory, MobEffects.INSTANT_HEALTH);
                if (healingSlot < 0 && !self.hasEffect(MobEffects.REGENERATION)) {
                    healingSlot = findPotionWithEffect(inventory, MobEffects.REGENERATION);
                }
            }
            if (healingSlot >= 0) {
                if (!safeToPause) return disengageBeforeUse("Creating space before healing");
                inventory.setSelectedSlot(healingSlot);
                if (isGoldenApple(inventory.getItem(healingSlot))) {
                    this.healUntilTick = tick + 38L;
                    this.nextHealTick = tick + 100L;
                    return new Plan(true, true, false, false, false, false, false,
                            true, false, "Eating golden apple in a safer gap");
                }
                if (safeToPause) return potionPlan("Using an available healing potion in a safer gap", tick);
            }
        }

        if (PvpAiConfig.autoEatFood && self.getFoodData().getFoodLevel() <= PvpAiConfig.eatAtFoodLevel) {
            int foodSlot = findRegularFood(inventory);
            if (foodSlot >= 0 && safeToPause) {
                inventory.setSelectedSlot(foodSlot);
                this.foodUntilTick = tick + 36L;
                return new Plan(true, false, true, false, false, false, false,
                        true, false, "Eating food while outside immediate melee pressure");
            }
        }

        if (PvpAiConfig.autoUsePotions && safeToPause && self.getHealth() > 4.0F
                && self.getHealth() > PvpAiConfig.healAtHealth + 1.0D) {
            if (!self.hasEffect(MobEffects.STRENGTH)) {
                int strengthPotionSlot = findPotionWithEffect(inventory, MobEffects.STRENGTH);
                if (strengthPotionSlot >= 0) {
                    inventory.setSelectedSlot(strengthPotionSlot);
                    return potionPlan("Drinking Strength potion during a safe gap", tick);
                }
            }
            if (!self.hasEffect(MobEffects.SPEED)) {
                int speedPotionSlot = findPotionWithEffect(inventory, MobEffects.SPEED);
                if (speedPotionSlot >= 0) {
                    inventory.setSelectedSlot(speedPotionSlot);
                    return potionPlan("Drinking Speed potion during a safe gap", tick);
                }
            }
        }

        if (PvpAiConfig.autoSelectWeapon && weaponSlot >= 0
                && inventory.getSelectedSlot() != weaponSlot) {
            inventory.setSelectedSlot(weaponSlot);
        }

        boolean hasMeleeWeapon = isSword(self.getMainHandItem()) || isAxe(self.getMainHandItem());
        boolean targetHasAxe = isAxe(target.getMainHandItem()) || isAxe(target.getOffhandItem());
        boolean blocking = PvpAiConfig.autoShield
                && self.getOffhandItem().is(Items.SHIELD)
                && !targetHasAxe
                && distance <= 4.2D
                && self.getHealth() <= 12.0F;

        int cobwebSlot = findCobweb(inventory);
        if (PvpAiConfig.autoPlaceCobwebs && cobwebSlot >= 0) {
            BlockPos targetCell = BlockPos.containing(target.getX(), target.getY(), target.getZ());
            BlockState targetCellState = client.level == null ? null : client.level.getBlockState(targetCell);
            BlockPos supportPosition = targetCell.below();
            BlockState supportState = client.level == null ? null : client.level.getBlockState(supportPosition);
            boolean targetCellAir = targetCellState != null && targetCellState.isAir();
            boolean sturdySupport = supportState != null && client.level != null
                    && supportState.isFaceSturdy(client.level, supportPosition, Direction.UP);
            BlockHitResult placementHit = this.cobwebPlacementHit(client, self, target);
            if (CobwebPlacementPolicy.shouldAttempt(PvpAiConfig.autoPlaceCobwebs,
                    self.getHealth() > 6.0F, cobwebSlot, self.hasLineOfSight(target),
                    target.onGround(), targetCellAir, sturdySupport, placementHit != null,
                    !targetCell.equals(self.blockPosition()), distance, tick, this.nextCobwebAttemptTick)) {
                return new Plan(false, false, false, false, false, false, false,
                        false, hasMeleeWeapon, "Placing a cobweb at the visible opponent's feet",
                        true, cobwebSlot);
            }
        }

        String action;
        if (blocking) {
            action = "Blocking with offhand shield";
        } else if (!hasMeleeWeapon && weaponSlot < 0) {
            action = inventorySnapshot.detectedKit().supportNote();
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
                || plan.placingCobweb() || distance > MELEE_RANGE
                || !self.hasLineOfSight(target) || !plan.hasMeleeWeapon()) {
            return false;
        }
        if (self.getAttackStrengthScale(0.5F) < FULL_ATTACK_COOLDOWN_THRESHOLD) return false;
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

    BlockHitResult cobwebPlacementHit(Minecraft client, Player self, Player target) {
        if (client.level == null || target == null || !target.isAlive() || target.isSpectator()
                || !target.onGround() || !self.hasLineOfSight(target)) {
            return null;
        }
        double distance = self.distanceTo(target);
        if (!Double.isFinite(distance)
                || distance < CobwebPlacementPolicy.MIN_TARGET_DISTANCE
                || distance > CobwebPlacementPolicy.MAX_TARGET_DISTANCE) {
            return null;
        }

        BlockPos targetCell = BlockPos.containing(target.getX(), target.getY(), target.getZ());
        if (targetCell.equals(self.blockPosition()) || !client.level.getBlockState(targetCell).isAir()) {
            return null;
        }
        BlockPos supportPosition = targetCell.below();
        BlockState supportState = client.level.getBlockState(supportPosition);
        if (!supportState.isFaceSturdy(client.level, supportPosition, Direction.UP)) return null;

        Vec3 hitLocation = new Vec3(targetCell.getX() + 0.5D, targetCell.getY(), targetCell.getZ() + 0.5D);
        if (self.getEyePosition().distanceToSqr(hitLocation) > 4.5D * 4.5D) return null;
        HitResult lineTrace = client.level.clip(new ClipContext(self.getEyePosition(), hitLocation,
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, self));
        if (!(lineTrace instanceof BlockHitResult blockHit)
                || !blockHit.getBlockPos().equals(supportPosition)
                || blockHit.getDirection() != Direction.UP) {
            return null;
        }
        return new BlockHitResult(hitLocation, Direction.UP, supportPosition, false);
    }

    void noteCobwebAttempt(long tick) {
        this.nextCobwebAttemptTick = tick + CobwebPlacementPolicy.RETRY_TICKS;
    }

    boolean cobwebAttemptReady(long tick) {
        return tick >= this.nextCobwebAttemptTick;
    }

    void reset() {
        this.nextHealTick = 0L;
        this.healUntilTick = 0L;
        this.potionUntilTick = 0L;
        this.foodUntilTick = 0L;
        this.potionAction = "Drinking a potion";
        this.nextTotemAttemptTick = 0L;
        this.nextCobwebAttemptTick = 0L;
        this.totemSwapQueuedTick = 0L;
        this.totemSourceSlot = -1;
        this.selectedSlotBeforeTotemSwap = -1;
        this.totemSwapPending = false;
    }

    private String maintainTotem(Minecraft client, Player self, InventorySnapshot snapshot, long tick) {
        Inventory inventory = self.getInventory();
        if (this.totemSwapPending) {
            if (tick > this.totemSwapQueuedTick && self.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) {
                if (inventory.getSelectedSlot() == this.totemSourceSlot) {
                    if (this.selectedSlotBeforeTotemSwap != this.totemSourceSlot) {
                        inventory.setSelectedSlot(this.selectedSlotBeforeTotemSwap);
                    } else {
                        int weaponSlot = findBestWeapon(inventory, false);
                        if (weaponSlot < 0) weaponSlot = findBestWeapon(inventory, true);
                        if (weaponSlot >= 0) inventory.setSelectedSlot(weaponSlot);
                    }
                }
                this.totemSwapPending = false;
                this.nextTotemAttemptTick = tick + 100L;
                return null;
            }
            if (tick - this.totemSwapQueuedTick <= 5L) return "Equipping Totem of Undying from the hotbar";
            this.totemSwapPending = false;
            this.nextTotemAttemptTick = tick + 100L;
            return "Totem swap was not confirmed; reassessing inventory";
        }

        boolean lowHealth = TotemPolicy.mayReplaceOffhandShield(self.getHealth());
        boolean hasFood = snapshot == null || snapshot.hasFood();
        boolean hasShield = snapshot == null || snapshot.shieldCount() > 0;
        boolean trigger = TotemPolicy.shouldEquip(self.getHealth(), hasFood, hasShield);
        boolean offhandShield = self.getOffhandItem().is(Items.SHIELD);
        if (!PvpAiConfig.autoEquipTotem || tick < this.nextTotemAttemptTick || !trigger
                || self.getOffhandItem().is(Items.TOTEM_OF_UNDYING)
                || (offhandShield && !lowHealth)
                || snapshot == null || snapshot.totemHotbarSlot() < 0) {
            return null;
        }

        this.selectedSlotBeforeTotemSwap = inventory.getSelectedSlot();
        this.totemSourceSlot = snapshot.totemHotbarSlot();
        inventory.setSelectedSlot(this.totemSourceSlot);
        InputConstants.Key swapKey = KeyMappingHelper.getBoundKeyOf(client.options.keySwapOffhand);
        KeyMapping.click(swapKey);
        this.totemSwapQueuedTick = tick;
        this.totemSwapPending = true;
        return "Equipping Totem of Undying from the hotbar";
    }

    private boolean shouldWaitForFallingHit(Player self) {
        return PvpAiConfig.preferFallingHits
                && !self.onGround()
                && !(self.fallDistance > 0.0F && self.getDeltaMovement().y < 0.0D
                && !self.isSprinting());
    }

    private Plan potionPlan(String action, long tick) {
        this.potionUntilTick = tick + 40L;
        this.foodUntilTick = 0L;
        this.potionAction = action;
        return new Plan(true, false, false, true, false, false, false,
                true, false, action);
    }

    private static Plan disengageBeforeUse(String action) {
        return new Plan(false, false, false, false, false, false, false,
                true, false, action);
    }

    private static int findBestWeapon(Inventory inventory, boolean preferAxe) {
        int bestSlot = -1;
        int bestScore = Integer.MIN_VALUE;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = inventory.getItem(slot);
            int swordRank = swordRank(stack);
            int axeRank = axeRank(stack);
            if (swordRank < 0 && axeRank < 0) continue;
            int rank = Math.max(swordRank, axeRank);
            int score = rank * 10;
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

    private static int findCobweb(Inventory inventory) {
        for (int slot = 0; slot < 9; slot++) {
            if (inventory.getItem(slot).is(Items.COBWEB)) return slot;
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
                || stack.is(Items.CHICKEN)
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
