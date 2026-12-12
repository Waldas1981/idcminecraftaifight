package com.idcmcpvp.humanpvp.util;

import java.util.concurrent.ThreadLocalRandom;

/** Randomised, human paced timing helpers. */
public final class Human {
	private Human() {}

	public static int rand(int min, int max) {
		if (max <= min) return min;
		return ThreadLocalRandom.current().nextInt(min, max + 1);
	}

	public static double rand(double min, double max) {
		if (max <= min) return min;
		return ThreadLocalRandom.current().nextDouble(min, max);
	}

	/** Deadline in nanoseconds from now for a randomised ms delay. */
	public static long deadline(int minMs, int maxMs) {
		return System.nanoTime() + rand(minMs, maxMs) * 1_000_000L;
	}

	public static long deadlineMs(long delayMs) {
		return System.nanoTime() + delayMs * 1_000_000L;
	}

	public static boolean past(long deadline) {
		return System.nanoTime() >= deadline;
	}

	public static boolean ready(long deadline) {
		return deadline == 0 || past(deadline);
	}
}
