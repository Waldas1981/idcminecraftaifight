package dev.arena.minecraftpvpai;

import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Coordinates perception, kit scan, hazard response, tactical planning, and safe input arbitration. */
public final class PvpAiController {
    private static final Logger LOGGER = LoggerFactory.getLogger("minecraft_pvp_ai/controller");

    private final ClientPerception perception = new ClientPerception();
    private final OpponentModel opponentModel = new OpponentModel();
    private final MovementPlanner movementPlanner = new MovementPlanner();
    private final MeleeCombatController combatController = new MeleeCombatController();

    private long ticks;
    private long nextDecisionTick;
    private long nextInventoryScanTick;
    private long nextWaterAttemptTick;
    private UUID lastTargetId;
    private MovementPlanner.Plan movementPlan = MovementPlanner.Plan.idle();
    private MeleeCombatController.Plan combatPlan = MeleeCombatController.Plan.idle();
    private InventorySnapshot inventorySnapshot;
    private Screen lastObservedScreen;
    private boolean manualMovementOverride;
    private String statusLine = "Disabled";
    private String detailLine = "Press [ to open settings";

    public void tick(Minecraft client) {
        this.ticks++;
        try {
            this.tickSafely(client);
        } catch (RuntimeException exception) {
            releaseInputs(client);
            PvpAiConfig.enabled = false;
            PvpAiConfig.save();
            this.clearPlan();
            this.updateStatus("Stopped after a client error");
            this.detailLine = "Inputs released; see the log for the exception";
            LOGGER.error("PvP AI stopped safely after a client-side error", exception);
        }
    }

    private void tickSafely(Minecraft client) {
        Player self = client.player;
        Screen screen = client.gui.screen();
        boolean screenOpened = screen != null && screen != this.lastObservedScreen;
        this.lastObservedScreen = screen;
        if (self == null || client.level == null) {
            this.inventorySnapshot = null;
            InventoryScanner.clear();
        }
        if (self != null && client.level != null
                && (this.inventorySnapshot == null || this.ticks >= this.nextInventoryScanTick
                || screenOpened || screen instanceof PvpAiSettingsScreen)) {
            // Read PlayerInventory only; an open chest or other container screen is never scanned.
            this.inventorySnapshot = InventoryScanner.scan(self);
            this.nextInventoryScanTick = this.ticks + 10L;
        }

        if (!PvpAiConfig.enabled) {
            releaseInputs(client);
            this.clearPlan();
            this.updateStatus("Disabled");
            this.detailLine = self == null ? "Press [ to open settings"
                    : "Manual controls active | " + this.inventorySummary();
            return;
        }

        if (client.gui.screen() != null) {
            releaseInputs(client);
            this.clearPlan();
            this.updateStatus("Paused while a screen is open");
            this.detailLine = "Inventory scan is read-only; close the screen to resume";
            return;
        }

        if (client.level == null || self == null || client.gameMode == null || !self.isAlive() || self.isSpectator()) {
            releaseInputs(client);
            this.clearPlan();
            this.updateStatus("Waiting for an active player in a world");
            this.detailLine = "No actions are being held";
            return;
        }

        if (!client.isLocalServer() && !PvpAiConfig.allowRemoteAutomation) {
            releaseInputs(client);
            this.clearPlan();
            this.updateStatus("Remote-server automation is disabled");
            this.detailLine = "Enable it only on a server where automation is permitted";
            return;
        }

        if (this.inventorySnapshot == null) this.inventorySnapshot = InventoryScanner.scan(self);
        HazardAssessment hazard = HazardAssessment.assess(client.level, self);
        Player target = this.perception.nearestOpponent(client, self);
        double distance = target == null ? Double.POSITIVE_INFINITY : self.distanceTo(target);
        UUID targetId = target == null ? null : target.getUUID();
        boolean targetChanged = !Objects.equals(this.lastTargetId, targetId);
        boolean otherRenderedPlayer = this.perception.hasOtherRenderedPlayer(client, self);
        ItemEntity drop = target == null && !otherRenderedPlayer && !hazard.needsEscape()
                && PvpAiConfig.autoPickupItems && this.inventorySnapshot.hasOpenMainSlot()
                ? this.perception.nearestUsefulDrop(client, self, this.inventorySnapshot) : null;
        boolean totemLowHealth = TotemPolicy.mayReplaceOffhandShield(self.getHealth());
        boolean totemTrigger = TotemPolicy.shouldEquip(self.getHealth(), this.inventorySnapshot.hasFood(),
                this.inventorySnapshot.shieldCount() > 0);
        boolean totemTask = PvpAiConfig.autoEquipTotem && totemTrigger
                && this.inventorySnapshot.totemHotbarSlot() >= 0
                && !self.getOffhandItem().is(net.minecraft.world.item.Items.TOTEM_OF_UNDYING)
                && (!self.getOffhandItem().is(net.minecraft.world.item.Items.SHIELD) || totemLowHealth);

        if (target == null) {
            this.opponentModel.reset();
            if (!hazard.needsEscape() && drop == null && !totemTask) {
                releaseInputs(client);
                this.clearPlan();
                this.updateStatus("Searching: no other player in render range");
                this.detailLine = "Read-only kit scan | " + this.inventorySummary();
                return;
            }
        } else {
            this.opponentModel.observe(self, target);
        }

        if (hazard.needsEscape() || targetChanged || this.ticks >= this.nextDecisionTick) {
            boolean waterAllowed = !client.level.environmentAttributes().getValue(
                    EnvironmentAttributes.WATER_EVAPORATES, self.blockPosition());
            this.combatPlan = this.combatController.plan(client, self, target, distance, this.ticks,
                    hazard, waterAllowed, this.inventorySnapshot);
            if (target == null && drop != null && !hazard.needsEscape()
                    && this.combatPlan.action().equals("Idle")) {
                this.movementPlan = this.movementPlanner.planToward(
                        client.level, self, drop.position(), this.ticks);
            } else {
                this.movementPlan = this.movementPlanner.plan(client.level, self, target, distance,
                        this.opponentModel, this.ticks, this.combatPlan, hazard);
            }
            this.lastTargetId = targetId;
            int delayTicks = Math.max(1, (PvpAiConfig.reactionDelayMs + 49) / 50);
            this.nextDecisionTick = this.ticks + delayTicks;
        }

        BlockHitResult cobwebPlacementHit = this.combatPlan.placingCobweb() && target != null
                ? this.combatController.cobwebPlacementHit(client, self, target) : null;
        if (this.combatPlan.breakingCobweb() && hazard.cobwebPosition() != null) {
            var cobweb = hazard.cobwebPosition();
            this.aimAtPosition(self, new Vec3(cobweb.getX() + 0.5D, cobweb.getY() + 0.5D, cobweb.getZ() + 0.5D));
        } else if (this.combatPlan.placingWater()) {
            this.aimAtPosition(self, this.waterAimPoint(self, hazard));
        } else if (cobwebPlacementHit != null) {
            this.aimAtPosition(self, cobwebPlacementHit.getLocation());
        } else if (target != null) {
            this.aimAtPosition(self, this.opponentModel.predictedAimPosition(target));
        }

        this.manualMovementOverride = this.applyInputs(client, self, hazard);
        boolean cobwebUseQueued = this.combatPlan.placingCobweb()
                && this.tryPlaceCobweb(client, self, cobwebPlacementHit, this.combatPlan.cobwebHotbarSlot());
        boolean attacked = target != null
                && this.combatController.tryAttack(client, self, target, distance, this.combatPlan);
        if (attacked) this.movementPlanner.noteAttackQueued(this.ticks);

        if (target == null) {
            if (drop != null && !hazard.needsEscape() && !this.combatPlan.consumingItem()) {
                this.updateStatus(this.movementPlan.action());
            } else {
                this.updateStatus(this.movementPlan.action() + " (no target)");
            }
            this.detailLine = String.format(Locale.ROOT, "Kit: %s | HP %.1f | food %d | %s",
                    PvpAiConfig.activeKit(this.inventorySnapshot).label(), self.getHealth(),
                    self.getFoodData().getFoodLevel(), this.manualMovementOverride ? "manual movement" : this.inventorySummary());
            return;
        }

        String targetName = target.getName().getString();
        if (attacked) {
            this.updateStatus("Attack queued for " + targetName);
        } else {
            String action;
            if (cobwebUseQueued) {
                action = "Cobweb placement request sent; server result is not confirmed";
            } else if (hazard.needsEscape() || this.combatPlan.action().equals("Combat ready")) {
                action = this.movementPlan.action();
            } else {
                action = this.combatPlan.action();
            }
            this.updateStatus(action + " | opponent: " + this.opponentModel.tendency());
        }
        this.detailLine = String.format(Locale.ROOT, "Kit: %s | target %.1f blocks | HP %.1f | %s",
                PvpAiConfig.activeKit(this.inventorySnapshot).label(), distance, self.getHealth(),
                this.manualMovementOverride ? "manual movement override" : this.inventorySummary());
    }

    private void aimAtPosition(Player self, Vec3 targetPosition) {
        Vec3 eye = self.getEyePosition();
        double dx = targetPosition.x - eye.x;
        double dy = targetPosition.y - eye.y;
        double dz = targetPosition.z - eye.z;
        double horizontalDistance = Math.sqrt(dx * dx + dz * dz);

        float desiredYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0D);
        float desiredPitch = (float) -Math.toDegrees(Math.atan2(dy, horizontalDistance));
        float turnLimit = PvpAiConfig.difficulty.maximumTurnDegreesPerTick();
        float yawDelta = Mth.wrapDegrees(desiredYaw - self.getYRot());
        float pitchDelta = desiredPitch - self.getXRot();
        self.setYRot(self.getYRot() + Mth.clamp(yawDelta, -turnLimit, turnLimit));
        self.setXRot(Mth.clamp(self.getXRot() + Mth.clamp(pitchDelta, -turnLimit * 0.75F, turnLimit * 0.75F), -90.0F, 90.0F));
    }

    private boolean tryPlaceCobweb(Minecraft client, Player self, BlockHitResult placementHit, int hotbarSlot) {
        if (placementHit == null || client.player == null || client.gameMode == null
                || hotbarSlot < 0 || hotbarSlot >= 9
                || !this.combatController.cobwebAttemptReady(this.ticks)
                || !this.isFacing(self, placementHit.getLocation())) {
            return false;
        }
        var inventory = self.getInventory();
        if (!inventory.getItem(hotbarSlot).is(Items.COBWEB)) return false;

        int previousSlot = inventory.getSelectedSlot();
        inventory.setSelectedSlot(hotbarSlot);
        try {
            client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND, placementHit);
            this.combatController.noteCobwebAttempt(this.ticks);
            return true;
        } finally {
            if (inventory.getSelectedSlot() == hotbarSlot) inventory.setSelectedSlot(previousSlot);
        }
    }

    private Vec3 waterAimPoint(Player self, HazardAssessment hazard) {
        double y = hazard.inLava()
                ? Math.floor(self.getY()) + 0.5D
                : Math.floor(self.getY()) - 0.05D;
        return new Vec3(self.getX(), y, self.getZ());
    }

    private boolean isFacing(Player self, Vec3 targetPosition) {
        Vec3 eye = self.getEyePosition();
        double dx = targetPosition.x - eye.x;
        double dy = targetPosition.y - eye.y;
        double dz = targetPosition.z - eye.z;
        float desiredYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0D);
        float desiredPitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        return Math.abs(Mth.wrapDegrees(desiredYaw - self.getYRot())) <= 8.0F
                && Math.abs(desiredPitch - self.getXRot()) <= 10.0F;
    }

    private boolean applyInputs(Minecraft client, Player self, HazardAssessment hazard) {
        boolean physicalUp = physicalKeyDown(client.options.keyUp);
        boolean physicalDown = physicalKeyDown(client.options.keyDown);
        boolean physicalLeft = physicalKeyDown(client.options.keyLeft);
        boolean physicalRight = physicalKeyDown(client.options.keyRight);
        boolean physicalSprint = physicalKeyDown(client.options.keySprint);
        boolean physicalJump = physicalKeyDown(client.options.keyJump);
        boolean manualOverride = physicalUp || physicalDown || physicalLeft || physicalRight || physicalSprint || physicalJump;

        if (manualOverride) {
            client.options.keyUp.setDown(physicalUp);
            client.options.keyDown.setDown(physicalDown);
            client.options.keyLeft.setDown(physicalLeft);
            client.options.keyRight.setDown(physicalRight);
            client.options.keySprint.setDown(physicalSprint);
            client.options.keyJump.setDown(physicalJump);
        } else {
            boolean sprintReset = this.movementPlanner.sprintResetActive(this.ticks);
            client.options.keyUp.setDown(!sprintReset && this.movementPlan.forward());
            client.options.keyDown.setDown(this.movementPlan.backward());
            client.options.keyLeft.setDown(this.movementPlan.left());
            client.options.keyRight.setDown(this.movementPlan.right());
            client.options.keySprint.setDown(!sprintReset && this.movementPlan.sprint());
            client.options.keyJump.setDown(this.movementPlan.jump());
        }

        client.options.keyAttack.setDown(this.combatPlan.breakingCobweb());
        if (this.combatPlan.placingWater()) {
            client.options.keyUse.setDown(false);
            if (this.ticks >= this.nextWaterAttemptTick && this.isFacing(self, this.waterAimPoint(self, hazard))) {
                InputConstants.Key useKey = KeyMappingHelper.getBoundKeyOf(client.options.keyUse);
                KeyMapping.click(useKey);
                this.nextWaterAttemptTick = this.ticks + 20L;
            }
        } else {
            this.nextWaterAttemptTick = this.ticks;
            client.options.keyUse.setDown(this.combatPlan.useItem());
        }
        return manualOverride;
    }

    private String inventorySummary() {
        return this.inventorySnapshot == null ? "Kit scan pending" : this.inventorySnapshot.summary();
    }

    private void clearPlan() {
        this.movementPlan = MovementPlanner.Plan.idle();
        this.combatPlan = MeleeCombatController.Plan.idle();
        this.lastTargetId = null;
        this.nextDecisionTick = this.ticks;
        this.nextWaterAttemptTick = this.ticks;
        this.manualMovementOverride = false;
        this.opponentModel.reset();
        this.movementPlanner.reset();
        this.combatController.reset();
    }

    private void updateStatus(String value) {
        if (!value.equals(this.statusLine)) {
            this.statusLine = value;
            if (PvpAiConfig.decisionLogging) LOGGER.info("[PvP AI] {}", value);
        }
    }

    public String statusLine() {
        return this.statusLine;
    }

    public String detailLine() {
        return this.detailLine;
    }

    public boolean isActive() {
        return PvpAiConfig.enabled;
    }

    public InventorySnapshot inventorySnapshot() {
        return this.inventorySnapshot;
    }

    private static boolean physicalKeyDown(KeyMapping mapping) {
        InputConstants.Key key = KeyMappingHelper.getBoundKeyOf(mapping);
        return key != null && key.getValue() >= 0 && InputConstants.isKeyDown(key.getValue());
    }

    private static void releaseInputs(Minecraft client) {
        if (client.options == null) return;
        // Preserve real keyboard input so disabling or pausing the AI never locks out movement.
        client.options.keyUp.setDown(physicalKeyDown(client.options.keyUp));
        client.options.keyDown.setDown(physicalKeyDown(client.options.keyDown));
        client.options.keyLeft.setDown(physicalKeyDown(client.options.keyLeft));
        client.options.keyRight.setDown(physicalKeyDown(client.options.keyRight));
        client.options.keySprint.setDown(physicalKeyDown(client.options.keySprint));
        client.options.keyJump.setDown(physicalKeyDown(client.options.keyJump));
        client.options.keyUse.setDown(false);
        client.options.keyAttack.setDown(false);
    }
}
