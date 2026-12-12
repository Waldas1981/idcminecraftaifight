#!/usr/bin/env python3
"""Yarn 1.21.1 -> mojmap 26.3 mechanical port. Special cases are hand-fixed after."""
import re, pathlib

ROOT = pathlib.Path("src/main/java")

# --- import / FQN rewrites (longest first) ---
IMPORTS = [
    ("net.minecraft.client.MinecraftClient", "net.minecraft.client.Minecraft"),
    ("net.minecraft.text.Text", "net.minecraft.network.chat.Component"),
    ("net.minecraft.util.math.Vec3d", "net.minecraft.world.phys.Vec3"),
    ("net.minecraft.util.math.Box", "net.minecraft.world.phys.AABB"),
    ("net.minecraft.util.math.Direction", "net.minecraft.core.Direction"),
    ("net.minecraft.util.math.BlockPos", "net.minecraft.core.BlockPos"),
    ("net.minecraft.util.math.MathHelper", "net.minecraft.util.Mth"),
    ("net.minecraft.util.Hand", "net.minecraft.world.InteractionHand"),
    ("net.minecraft.util.ActionResult", "net.minecraft.world.InteractionResult"),
    ("net.minecraft.util.hit.BlockHitResult", "net.minecraft.world.phys.BlockHitResult"),
    ("net.minecraft.util.hit.RaycastContext", "net.minecraft.util.hit.REMOVE_RAYCAST"),
    ("net.minecraft.util.hit.HitResult", "net.minecraft.util.hit.REMOVE_HITRESULT"),
    ("net.minecraft.entity.player.PlayerEntity", "net.minecraft.world.entity.player.Player"),
    ("net.minecraft.entity.decoration.EndCrystalEntity", "net.minecraft.world.entity.boss.enderdragon.EndCrystal"),
    ("net.minecraft.entity.LivingEntity", "net.minecraft.world.entity.LivingEntity"),
    ("net.minecraft.entity.EquipmentSlot", "net.minecraft.world.entity.EquipmentSlot"),
    ("net.minecraft.entity.Entity", "net.minecraft.world.entity.Entity"),
    ("net.minecraft.item.ItemStack", "net.minecraft.world.item.ItemStack"),
    ("net.minecraft.item.Items", "net.minecraft.world.item.Items"),
    ("net.minecraft.block.Blocks", "net.minecraft.world.level.block.Blocks"),
    ("net.minecraft.block.BlockState", "net.minecraft.world.level.block.state.BlockState"),
    ("net.minecraft.block.FireBlock", "net.minecraft.world.level.block.BaseFireBlock"),
    ("net.minecraft.screen.PlayerScreenHandler", "net.minecraft.world.inventory.InventoryMenu"),
    ("net.minecraft.screen.ScreenHandler", "net.minecraft.world.inventory.AbstractContainerMenu"),
    ("net.minecraft.screen.slot.SlotActionType", "net.minecraft.world.inventory.ContainerInput"),
    ("net.minecraft.screen.slot.Slot", "net.minecraft.world.inventory.Slot"),
    ("net.minecraft.client.gui.screen.ingame.InventoryScreen", "net.minecraft.client.gui.screens.inventory.InventoryScreen"),
    ("net.minecraft.client.gui.screen.Screen", "net.minecraft.client.gui.screens.Screen"),
    ("net.minecraft.client.gui.DrawContext", "net.minecraft.client.gui.GuiGraphicsExtractor"),
    ("net.minecraft.client.font.TextRenderer", "net.minecraft.client.gui.Font"),
    ("net.minecraft.client.option.KeyBinding", "net.minecraft.client.KeyMapping"),
    ("net.minecraft.client.option.GameOptions", "net.minecraft.client.Options"),
    ("net.minecraft.client.multiplayer.ClientPlayerInteractionManager", "net.minecraft.client.multiplayer.MultiPlayerGameMode"),
    ("net.minecraft.client.world.ClientWorld", "net.minecraft.client.multiplayer.ClientLevel"),
    ("net.minecraft.client.render.RenderTickCounter", "net.minecraft.client.DeltaTracker"),
    ("net.minecraft.client.util.InputConstants", "com.mojang.blaze3d.platform.InputConstants"),
    ("net.minecraft.sound.SoundEvents", "net.minecraft.sounds.SoundEvents"),
    ("net.minecraft.util.Identifier", "net.minecraft.resources.Identifier"),
    ("net.minecraft.item.Item", "net.minecraft.world.item.Item"),
    ("net.minecraft.enchantment.EnchantmentHelper", "net.minecraft.world.item.enchantment.EnchantmentHelper"),
    ("net.minecraft.enchantment.Enchantment", "net.minecraft.world.item.enchantment.Enchantment"),
]

# --- symbol renames applied to whole word (after imports) ---
WORDS = [
    ("MinecraftClientMixin", "\x00MIXIN\x00"),          # protect our own class name
    ("MinecraftClient", "Minecraft"),
    ("\x00MIXIN\x00", "MinecraftClientMixin"),
    ("PlayerEntity", "Player"),
    ("EndCrystalEntity", "EndCrystal"),
    ("Vec3d", "Vec3"),
    ("ItemEnchantmentsComponent", "\x00IEC\x00"),
    ("TextRenderer", "\x00TR\x00"),
    ("Text", "Component"),                               # after TextRenderer protected
    ("\x00TR\x00", "Font"),
    ("\x00IEC\x00", "ItemEnchantments"),
    ("MathHelper", "Mth"),
    ("DrawContext", "GuiGraphicsExtractor"),
    ("KeyBinding", "KeyMapping"),
    ("RenderTickCounter", "DeltaTracker"),
    ("FireBlock", "BaseFireBlock"),
    ("ClientPlayerInteractionManager", "MultiPlayerGameMode"),
    ("SlotActionType", "ContainerInput"),
    ("KeyBindingHelper", "KeyMappingHelper"),
    ("ActionResult", "InteractionResult"),
    ("ClientWorld", "ClientLevel"),
    ("Hand", "InteractionHand"),
    ("textRenderer", "font"),
]

# --- member renames: pattern -> replacement (regex) ---
MEMBERS = [
    # fields / accessors on Minecraft
    (r"\bmc\.currentScreen\b", "mc.gui.screen()"),
    (r"\bmc\.setScreen\(", "mc.gui.setScreen("),
    (r"\bmc\.world\b", "mc.level"),
    (r"\bmc\.interactionManager\b", "mc.gameMode"),
    (r"\bmc\.textRenderer\b", "mc.font"),
    (r"\.registerKeyBinding\(", ".registerKeyMapping("),
    (r"\.drawTextWithShadow\(", ".text("),
    (r"\.currentScreen\b", ".gui.screen()"),            # any leftover receivers
    # entity / player
    (r"\.getOffHandStack\(\)", ".getOffhandItem()"),
    (r"\.getMainHandStack\(\)", ".getMainHandItem()"),
    (r"\.swingHand\(", ".swing("),
    (r"\.getEyePos\(\)", ".getEyePosition()"),
    (r"\.getPos\(\)", ".position()"),
    (r"\.getWidth\(\)", ".getBbWidth()"),
    (r"\.getHeight\(\)", ".getBbHeight()"),
    (r"\.getYaw\(\)", ".getYRot()"),
    (r"\.setYaw\(", ".setYRot("),
    (r"\.getPitch\(\)", ".getXRot()"),
    (r"\.setPitch\(", ".setXRot("),
    (r"\.getEquippedStack\(", ".getItemBySlot("),
    (r"\.getItemCooldownManager\(\)", ".getCooldowns()"),
    (r"\.getActiveItem\(\)", ".getUseItem()"),
    (r"\.isOnGround\(\)", ".onGround()"),
    (r"\.getBlockPos\(\)", ".blockPosition()"),
    (r"\.canSee\(", ".hasLineOfSight("),
    # inventory / menus
    (r"\.playerScreenHandler\b", ".inventoryMenu"),
    (r"\.syncId\b", ".containerId"),
    (r"\.getCursorStack\(\)", ".getCarried()"),
    (r"\.getStack\(\)", ".getItem()"),                  # Slot.getStack -> getItem
    (r"\.getStack\(", ".getItem("),                     # Inventory.getStack(i)
    (r"([\w.]+)\.selectedSlot\s*=\s*([^;]+);", r"\1.setSelectedSlot(\2);"),
    (r"\.selectedSlot\b", ".getSelectedSlot()"),
    # interaction manager
    (r"\.interactBlock\(", ".useItemOn("),
    (r"\.interactItem\(", ".useItem("),
    (r"\.attackEntity\(", ".attack("),
    (r"\.clickSlot\(", ".handleContainerInput("),
    (r"\.attackBlock\(", ".startDestroyBlock("),
    (r"\.updateBlockBreakingProgress\(", ".continueDestroyBlock("),
    (r"\.cancelBlockBreaking\(\)", ".stopDestroyBlock()"),
    # key mappings
    (r"\.wasPressed\(\)", ".consumeClick()"),
    (r"\.isPressed\(\)", ".isDown()"),
    (r"([A-Za-z0-9_.]+)\.setPressed\((true|false)\)", r"KeyMapping.set(\1.getDefaultKey(), \2)"),
    (r"\bforwardKey\b", "keyUp"),
    (r"\bbackKey\b", "keyDown"),
    (r"\bjumpKey\b", "keyJump"),
    (r"\buseKey\b", "keyUse"),
    (r"\battackKey\b", "keyAttack"),
    (r"\bsprintKey\b", "keySprint"),
    (r"\bsneakKey\b", "keyShift"),
    # math / blocks / misc
    (r"MathHelper\.", "Mth."),
    (r"\.getOffsetX\(\)", ".getStepX()"),
    (r"\.getOffsetY\(\)", ".getStepY()"),
    (r"\.getOffsetZ\(\)", ".getStepZ()"),
    (r"Direction\.Type\.HORIZONTAL", "Direction.Plane.HORIZONTAL"),
    (r"BlockPos\.ofFloored\(", "BlockPos.containing("),
    (r"EquipmentSlot\.LEGGINGS", "EquipmentSlot.LEGS"),
    (r"\.dotProduct\(", ".dot("),
    (r"\.isAccepted\(\)", ".consumesAction()"),
    (r"\.getPlayers\(\)", ".players()"),
    (r"\.getEntitiesByClass\(", ".getEntitiesOfClass("),
    (r"\.getPlayerByUuid\(", ".getPlayerByUUID("),
    (r"new Box\(", "new AABB("),
    (r"\bBox\b", "AABB"),
    (r"\bRaycastContext\b", "\x00RMC\x00"),
    (r"\bHitResult\b", "\x00HR\x00"),
    (r"\x00RMC\x00|\x00HR\x00", ""),
    (r"shouldPause\(", "isPauseScreen("),
    (r"SoundEvents\.UI_BUTTON_CLICK,", "SoundEvents.UI_BUTTON_CLICK.value(),"),
]

GLOBAL = [
    ("net.minecraft.entity.Entity", "net.minecraft.world.entity.Entity"),
    ("net.minecraft.client.font.TextRenderer", "net.minecraft.client.gui.Font"),
    ("net.minecraft.component.type.ItemEnchantmentsComponent", "net.minecraft.world.item.enchantment.ItemEnchantments"),
    ("net.minecraft.registry.entry.RegistryEntry", "\x00REGENTRY\x00"),
]

def fix_line(line: str) -> str:
    for pat, rep in MEMBERS:
        line = re.sub(pat, rep, line)
    return line

changed = 0
for path in sorted(ROOT.rglob("*.java")):
    src = path.read_text()
    orig = src
    for old, new in GLOBAL:
        src = src.replace(old, new)
    # imports (exact FQN on import lines)
    out_lines = []
    for line in src.splitlines():
        m = re.match(r"import (net\.minecraft\.[\w.]+);", line)
        if m:
            fqn = m.group(1)
            for old, new in IMPORTS:
                if fqn == old:
                    if "REMOVE_" in new:
                        line = None  # drop import
                    else:
                        line = line.replace(old, new)
                    break
        if line is not None:
            out_lines.append(line)
    src = "\n".join(out_lines) + ("\n" if src.endswith("\n") else "")
    # symbol renames
    for old, new in WORDS:
        src = re.sub(r"\b" + re.escape(old) + r"\b", new, src)
    # member renames per line (skip comment-only lines lightly)
    src = "\n".join(fix_line(l) for l in src.splitlines()) + ("\n" if orig.endswith("\n") else "")
    if src != orig:
        path.write_text(src)
        changed += 1
print(f"transformed {changed} files")

# report leftover yarn-ish tokens
issues = {}
for path in ROOT.rglob("*.java"):
    for i, line in enumerate(path.read_text().splitlines(), 1):
        for tok in ["MinecraftClient", "PlayerEntity", "Vec3d", "Text.", "Text ", "DrawContext",
                    "KeyBinding", "MathHelper", "raycast", "Raycast", "HitResult", "Box.",
                    "Box ", "interactBlock", "clickSlot", "selectedSlot", "getStack",
                    "drawTextWithShadow", "trimToWidth", "HudRenderCallback", "KeyBindingHelper",
                    "registerKeyBinding", "EnchantmentHelper", "ItemEnchantmentsComponent",
                    "FireBlock", "shouldPause", "doAttack", "doItemUse", "getEyePos",
                    "swingHand", "getOffset", "LEGGINGS", "ofFloored", "dotProduct",
                    "isAccepted", "getPlayers", "getPlayerByUuid", "getScaledHeight",
                    "RenderTickCounter", "GameOptions", "ClientWorld", "interactionManager",
                    "currentScreen", "textRenderer", "playerScreenHandler", "forwardKey",
                    "wasPressed", "isPressed", "setPressed", "new Box"]:
            if tok in line:
                issues.setdefault(str(path), []).append(f"{i}: {line.strip()[:110]}")
for f, ls in issues.items():
    print(f"\n== {f}")
    for l in ls[:12]:
        print("  " + l)
