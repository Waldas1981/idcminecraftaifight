package com.idcmcpvp.humanpvp.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

public final class ConfigManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("humanpvp.json");

	private ConfigManager() {}

	public static Config load() {
		try {
			if (Files.exists(FILE)) {
				Config cfg = GSON.fromJson(Files.readString(FILE), Config.class);
				if (cfg != null) {
					cfg.modules = cfg.modules == null ? new java.util.HashMap<>() : cfg.modules;
					return cfg;
				}
			}
		} catch (Exception e) {
			System.err.println("[HumanPvP] Failed to load config: " + e.getMessage());
		}
		return new Config();
	}

	public static void save(Config cfg) {
		try {
			Files.createDirectories(FILE.getParent());
			Files.writeString(FILE, GSON.toJson(cfg));
		} catch (Exception e) {
			System.err.println("[HumanPvP] Failed to save config: " + e.getMessage());
		}
	}
}
