package com.idcmcpvp.humanpvp.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class RenderUtil {
	private RenderUtil() {}

	/** Rounded rectangle built from strips (no shader needed). */
	public static void roundedRect(GuiGraphicsExtractor ctx, int x, int y, int w, int h, int r, int color) {
		if (w <= 0 || h <= 0) return;
		r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
		if (r == 0) {
			ctx.fill(x, y, x + w, y + h, color);
			return;
		}
		ctx.fill(x + r, y, x + w - r, y + h, color);
		ctx.fill(x, y + r, x + w, y + h - r, color);
		for (int i = 0; i < r; i++) {
			double dy = r - i - 0.5;
			double inset = r - Math.sqrt(Math.max(0, r * r - dy * dy));
			int ix = (int) Math.ceil(inset);
			ctx.fill(x + ix, y + i, x + w - ix, y + i + 1, color);
			ctx.fill(x + ix, y + h - 1 - i, x + w - ix, y + h - i, color);
		}
	}

	/** Small filled circle (for toggle knobs). */
	public static void circle(GuiGraphicsExtractor ctx, int cx, int cy, int radius, int color) {
		for (int i = -radius; i <= radius; i++) {
			double dx = Math.max(0, Math.sqrt((double) radius * radius - (double) i * i));
			int half = (int) Math.ceil(dx);
			ctx.fill(cx - half, cy + i, cx + half, cy + i + 1, color);
		}
	}

	public static int withAlpha(int rgb, int alpha) {
		return (alpha & 0xFF) << 24 | (rgb & 0xFFFFFF);
	}

	public static boolean inside(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	/** Trim a string so it fits maxWidth pixels (Font has no trimToWidth in 26.3). */
	public static String elide(net.minecraft.client.gui.Font font, String str, int maxWidth) {
		if (font.width(str) <= maxWidth) return str;
		StringBuilder sb = new StringBuilder();
		for (char c : str.toCharArray()) {
			if (font.width(sb.toString() + c + "...") > maxWidth) break;
			sb.append(c);
		}
		return sb + "...";
	}
}
