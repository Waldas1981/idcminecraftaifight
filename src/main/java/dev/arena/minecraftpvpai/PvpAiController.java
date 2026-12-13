package dev.arena.minecraftpvpai;

import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Coordinates perception, tactical planning, combat, aim, and safe input release. */
public final class PvpAiController {
    private static final Logger LOGGER = LoggerFactory.getLogger("minecraft_pvp_ai/controller");

    private final ClientPerception perception = new ClientPerception();
    private final OpponentModel opponentModel = new OpponentModel();
    private final MovementPlanner movementPlanner = new MovementPlanner();
    private final MeleeCombatController combatController = new MeleeCombatController();

    private long ticks;
    private long nextDecisionTick;
    private UUID lastTargetId;
    private MovementPlanner.Plan movementPlan = MovementPlanner.Plan.idle();
    private MeleeCombatController.Plan combatPlan = MeleeCombatController.Plan.idle();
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
        if (!PvpAiConfig.enabled) {
            releaseInputs(client);
            this.clearPlan();
            this.updateStatus("Disabled");
            this.detailLine = "Press [ to open settings";
            return;
        }

        if (client.gui.screen() != null) {
            releaseInputs(client);
            this.clearPlan();
            this.updateStatus("Paused while a screen is open");
            this.detailLine = "Close the settings/inventory screen to resume";
            return;
        }

        Player self = client.player;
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

        Player target = this.perception.nearestOpponent(client, self);
        if (target == null) {
            releaseInputs(client);
            this.clearPlan();
            this.updateStatus("Searching: no other player in render range");
            this.detailLine = "The AI only observes entities rendered by this client";
            return;
        }

        double distance = self.distanceTo(target);
        UUID targetId = target.getUUID();
        boolean targetChanged = !Objects.equals(this.lastTargetId, targetId);
        this.opponentModel.observe(self, target);

        if (targetChanged || this.ticks >= this.nextDecisionTick) {
            this.combatPlan = this.combatController.plan(self, target, distance, this.ticks);
            this.movementPlan = this.movementPlanner.plan(self, distance, this.opponentModel,
                    this.ticks, this.combatPlan.healing(), this.combatPlan.blockingWithShield(),
                    this.combatPlan.hasMeleeWeapon());
            this.lastTargetId = targetId;
            int delayTicks = Math.max(1, (PvpAiConfig.reactionDelayMs + 49) / 50);
            this.nextDecisionTick = this.ticks + delayTicks;
        }

        this.aimAt(self, target);
        this.applyInputs(client);
        boolean attacked = this.combatController.tryAttack(client, self, target, distance, this.combatPlan);
        String targetName = target.getName().getString();

        if (attacked) {
            this.updateStatus("Attacking " + targetName);
        } else {
            String action = this.combatPlan.action().equals("Combat ready")
                    ? this.movementPlan.action()
                    : this.combatPlan.action();
            this.updateStatus(action + " " + targetName + " (opponent: " + this.opponentModel.tendency() + ")");
        }
        this.detailLine = String.format(Locale.ROOT, "Target: %s   Range: %.2f   Health: %.1f",
                targetName, distance, self.getHealth());
    }

    private void aimAt(Player self, Player target) {
        Vec3 eye = self.getEyePosition();
        Vec3 targetEye = target.getEyePosition();
        double dx = targetEye.x - eye.x;
        double dy = targetEye.y - eye.y;
        double dz = targetEye.z - eye.z;
        double horizontalDistance = Math.sqrt(dx * dx + dz * dz);

        float desiredYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0D);
        float desiredPitch = (float) -Math.toDegrees(Math.atan2(dy, horizontalDistance));
        float turnLimit = PvpAiConfig.difficulty.maximumTurnDegreesPerTick();
        float yawDelta = Mth.wrapDegrees(desiredYaw - self.getYRot());
        float pitchDelta = desiredPitch - self.getXRot();
        self.setYRot(self.getYRot() + Mth.clamp(yawDelta, -turnLimit, turnLimit));
        self.setXRot(Mth.clamp(self.getXRot() + Mth.clamp(pitchDelta, -turnLimit * 0.75F, turnLimit * 0.75F), -90.0F, 90.0F));
    }

    private void applyInputs(Minecraft client) {
        client.options.keyUp.setDown(this.movementPlan.forward());
        client.options.keyDown.setDown(this.movementPlan.backward());
        client.options.keyLeft.setDown(this.movementPlan.left());
        client.options.keyRight.setDown(this.movementPlan.right());
        client.options.keySprint.setDown(this.movementPlan.sprint());
        client.options.keyJump.setDown(this.movementPlan.jump());
        client.options.keyUse.setDown(this.combatPlan.useItem());
    }

    private void clearPlan() {
        this.movementPlan = MovementPlanner.Plan.idle();
        this.combatPlan = MeleeCombatController.Plan.idle();
        this.lastTargetId = null;
        this.nextDecisionTick = this.ticks;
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

    private static void releaseInputs(Minecraft client) {
        if (client.options == null) return;
        client.options.keyUp.setDown(false);
        client.options.keyDown.setDown(false);
        client.options.keyLeft.setDown(false);
        client.options.keyRight.setDown(false);
        client.options.keySprint.setDown(false);
        client.options.keyJump.setDown(false);
        client.options.keyUse.setDown(false);
        client.options.keyAttack.setDown(false);
    }
}
