package com.idcmcpvp.humanpvp.module;

import net.minecraft.client.MinecraftClient;

public abstract class Module {
	public final String id;
	public final String name;
	public final String desc;
	public final Category category;
	public boolean enabled;

	protected Module(String id, String name, String desc, Category category) {
		this.id = id;
		this.name = name;
		this.desc = desc;
		this.category = category;
	}

	/** Called every client tick while the module is enabled. */
	public void onTick(MinecraftClient mc) {}

	public void onEnable(MinecraftClient mc) {}

	public void onDisable(MinecraftClient mc) {}
}
