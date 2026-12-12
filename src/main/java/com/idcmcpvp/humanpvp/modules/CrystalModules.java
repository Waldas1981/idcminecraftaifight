package com.idcmcpvp.humanpvp.modules;

import com.idcmcpvp.humanpvp.module.Category;
import com.idcmcpvp.humanpvp.module.Module;
import com.idcmcpvp.humanpvp.module.ModuleManager;

/**
 * Crystal technique toggles. The actual sequencing lives in CrystalEngine,
 * which reads these enabled flags - one shared engine keeps timings sane.
 */
public final class CrystalModules {
	private CrystalModules() {}

	public static void register(ModuleManager mm) {
		mm.add(new Flag("hitcrystaling", "Hitcrystaling",
				"Knock the opponent up with a sword hit, then drop obsidian and a crystal under their airborne hitbox.",
				Category.CRYSTAL));

		mm.add(new Flag("dtap", "D-Tap",
				"Hit, place one crystal while they are midair, then detonate a second before they land.",
				Category.CRYSTAL));

		mm.add(new Flag("butterfly", "Butterfly",
				"D-Tap variant: second obsidian + crystal midair using the first explosion's knockback.",
				Category.CRYSTAL));

		mm.add(new Flag("faceplacing", "Faceplacing",
				"Places the crystal at the upper section of the opponent's hitbox.",
				Category.CRYSTAL));

		mm.add(new Flag("ledging", "Ledging",
				"Crystals an opponent who is above you on a ledge by placing obsidian near the edge.",
				Category.CRYSTAL));

		mm.add(new Flag("rainbow_anchor", "Rainbow Anchoring",
				"Uses respawn anchor knockback / crater to crystal an opponent still midair.",
				Category.CRYSTAL));

		mm.add(new Flag("double_anchor", "Double Anchoring",
				"Anchors twice rapidly to mimic D-Tap killing power.",
				Category.CRYSTAL));

		mm.add(new Flag("chainpopping", "Chainpopping",
				"Repeatedly pops the opponent's totems in succession while they hold or just used one.",
				Category.CRYSTAL));
	}

	/** A toggle-only module: the engine polls its enabled flag. */
	public static class Flag extends Module {
		public Flag(String id, String name, String desc, Category cat) {
			super(id, name, desc, cat);
		}
	}
}
