package com.idcmcpvp.humanpvp.module;

import com.idcmcpvp.humanpvp.HumanPvPClient;
import com.idcmcpvp.humanpvp.modules.AdvancedModules;
import com.idcmcpvp.humanpvp.modules.CrystalModules;
import com.idcmcpvp.humanpvp.modules.DefensiveModules;
import com.idcmcpvp.humanpvp.modules.UtilityModules;
import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ModuleManager {
	public final List<Module> modules = new ArrayList<>();
	private final Map<String, Module> byId = new HashMap<>();

	public void registerAll() {
		// order = tick order
		CrystalModules.register(this);
		AdvancedModules.register(this);
		DefensiveModules.register(this);
		UtilityModules.register(this);

		// restore saved states
		for (Module m : modules) {
			Boolean b = HumanPvPClient.config.modules.get(m.id);
			m.enabled = b != null && b;
		}
	}

	public void add(Module m) {
		modules.add(m);
		byId.put(m.id, m);
	}

	public Module get(String id) {
		return byId.get(id);
	}

	public boolean isEnabled(String id) {
		Module m = byId.get(id);
		return m != null && m.enabled;
	}

	public List<Module> byCategory(Category c) {
		List<Module> out = new ArrayList<>();
		for (Module m : modules) {
			if (m.category == c) out.add(m);
		}
		return out;
	}

	public void setEnabled(Module m, boolean enabled) {
		if (m.enabled == enabled) return;
		m.enabled = enabled;
		HumanPvPClient.config.modules.put(m.id, enabled);
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player != null) {
			if (enabled) m.onEnable(mc);
			else m.onDisable(mc);
		}
	}

	public void tick(MinecraftClient mc) {
		for (Module m : modules) {
			if (m.enabled) {
				try {
					m.onTick(mc);
				} catch (Exception e) {
					// never let one module break the whole client
					System.err.println("[HumanPvP] Module " + m.id + " error: " + e);
					e.printStackTrace();
				}
			}
		}
	}
}
