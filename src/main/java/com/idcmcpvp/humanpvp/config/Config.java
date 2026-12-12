package com.idcmcpvp.humanpvp.config;

import java.util.HashMap;
import java.util.Map;

/**
 * All user facing settings. Serialized to config/humanpvp.json.
 * Every delay is in milliseconds and is randomized between min and max so
 * no two actions ever repeat with the same timing.
 */
public class Config {
	// --- humanised timing (ms) ---
	public int reactionMin = 70;
	public int reactionMax = 220;

	public int placeMin = 90;
	public int placeMax = 240;

	public int breakMin = 70;
	public int breakMax = 190;

	public int switchMin = 40;
	public int switchMax = 130;

	public int attackMin = 80;
	public int attackMax = 180;

	// rotation smoothing: ticks spent turning toward a spot
	public int aimMin = 2;
	public int aimMax = 5;

	// how far the crystal engine looks for a victim
	public double crystalRange = 5.0;

	// GUI (inventory routine) click pacing uses reaction/place/break/switch above

	// --- module enabled states, saved by id ---
	public Map<String, Boolean> modules = new HashMap<>();
}
