package com.idcmcpvp.humanpvp.modules;

import com.idcmcpvp.humanpvp.HumanPvPClient;
import com.idcmcpvp.humanpvp.module.Category;
import com.idcmcpvp.humanpvp.module.Module;
import com.idcmcpvp.humanpvp.module.ModuleManager;
import net.minecraft.client.MinecraftClient;

/** Advanced technique toggles + helpers used by the engines. */
public final class AdvancedModules {
	private AdvancedModules() {}

	public static boolean enabled(String id) {
		return HumanPvPClient.modules != null && HumanPvPClient.modules.isEnabled(id);
	}

	public static void register(ModuleManager mm) {
		mm.add(new Flag("air_placing", "Air Placing",
				"Places anchors and blocks at extreme speed, including while you are midair.",
				Category.ADVANCED));

		mm.add(new Flag("th3bes", "Th3bes Anchor",
				"Ledge + face-crystal until they pop a totem, then anchor on the obsidian to pop the next one.",
				Category.ADVANCED));

		mm.add(new Flag("double_handing", "Double Handing",
				"Keeps a totem in your main hand as well as offhand so a D-Tap cannot delete you.",
				Category.ADVANCED));

		mm.add(new Flag("safe_anchor", "Safe Anchor",
				"Places a block between you and your own anchor to shield your legs from the blast.",
				Category.ADVANCED));

		mm.add(new Flag("retoteming", "Retoteming",
				"Rapidly swaps a fresh totem into your offhand during combat - opens the inventory like a real player would.",
				Category.ADVANCED));
	}

	public static class Flag extends Module {
		public Flag(String id, String name, String desc, Category cat) {
			super(id, name, desc, cat);
		}

		@Override
		public void onTick(MinecraftClient mc) {
			// flags are polled by the engines
		}
	}
}
