package com.idcmcpvp.humanpvp.module;

public enum Category {
	CRYSTAL("Crystal"),
	ADVANCED("Advanced"),
	DEFENSIVE("Defensive"),
	UTILITY("Utility");

	public final String title;

	Category(String title) {
		this.title = title;
	}
}
