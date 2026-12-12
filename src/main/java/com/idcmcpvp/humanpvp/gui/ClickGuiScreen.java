package com.idcmcpvp.humanpvp.gui;

import com.idcmcpvp.humanpvp.HumanPvPClient;
import com.idcmcpvp.humanpvp.config.ConfigManager;
import com.idcmcpvp.humanpvp.module.Category;
import com.idcmcpvp.humanpvp.module.Module;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * The click GUI. Opened with ]. Sections on the left (Crystal, Advanced,
 * Defensive, Utility, Settings), toggle cards on the right, sliders for all
 * humanised delays in Settings.
 */
public class ClickGuiScreen extends Screen {

	private enum Sec { CRYSTAL, ADVANCED, DEFENSIVE, UTILITY, SETTINGS }

	// palette
	private static final int OVERLAY   = 0xC808080D;
	private static final int PANEL     = 0xE812121A;
	private static final int SIDEBAR   = 0xF0101018;
	private static final int ROW_OFF   = 0x18182090;
	private static final int ROW_ON    = 0x1C2A2450;
	private static final int ROW_HOVER = 0x2A2A38C0;
	private static final int ACCENT    = 0x5AE0E8;
	private static final int PURPLE    = 0x9B7BFF;
	private static final int ON_COLOR  = 0x39D98A;
	private static final int OFF_COLOR = 0x44444F;
	private static final int TEXT      = 0xE8E8F0;
	private static final int SUB       = 0x93939F;

	private Sec section = Sec.CRYSTAL;
	private long openNanos = System.nanoTime();
	private int scroll;
	private Slider activeSlider;

	private record ModuleRow(Module m, int x, int y, int w, int h) {}

	private record SecButton(Sec sec, int x, int y, int w, int h) {}

	private final List<ModuleRow> rows = new ArrayList<>();
	private final List<SecButton> secButtons = new ArrayList<>();
	private List<Slider> sliders = new ArrayList<>();

	public ClickGuiScreen() {
		super(Text.literal("Human PvP"));
	}

	@Override
	public boolean shouldPause() {
		return false;
	}

	@Override
	public void init() {
		openNanos = System.nanoTime();
		scroll = 0;
		activeSlider = null;
		if (sliders.isEmpty()) buildSliders();
	}

	// ------------------------------------------------------------- layout

	private int panelY() {
		float t = progress();
		return 16 + (int) ((1 - t) * 24);
	}

	private float progress() {
		float t = (System.nanoTime() - openNanos) / 180_000_000f;
		return Math.max(0f, Math.min(1f, t));
	}

	// ------------------------------------------------------------- render

	/** Entry points: the GUI loop may call either, funnel into one draw. */
	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		drawScreen(ctx, mouseX, mouseY, delta);
	}

	@Override
	public void renderWithTooltip(DrawContext ctx, int mouseX, int mouseY, float delta) {
		drawScreen(ctx, mouseX, mouseY, delta);
	}

	private void drawScreen(DrawContext ctx, int mouseX, int mouseY, float delta) {
		float t = progress();
		int alpha = (int) (210 * t);

		ctx.fill(0, 0, width, height, OVERLAY);

		rows.clear();
		secButtons.clear();

		int py = panelY();
		int ph = height - py - 16;

		// sidebar
		int sbX = 16, sbW = 112;
		RenderUtil.roundedRect(ctx, sbX, py, sbW, ph, 10, RenderUtil.withAlpha(0x101018, alpha + 30));
		ctx.drawTextWithShadow(textRenderer, "HumanPvP", sbX + 12, py + 12, ACCENT);
		ctx.drawTextWithShadow(textRenderer, "crystal pvp", sbX + 12, py + 23, SUB);

		int bx = sbX + 8;
		int bw = sbW - 16;
		int by = py + 40;
		for (Sec s : Sec.values()) {
			boolean sel = s == section;
			boolean hov = RenderUtil.inside(mouseX, mouseY, bx, by, bw, 24);
			int bg = sel ? RenderUtil.withAlpha(0x2A2450, alpha)
					: hov ? RenderUtil.withAlpha(0x22222E, alpha)
					: RenderUtil.withAlpha(0x17171F, alpha);
			RenderUtil.roundedRect(ctx, bx, by, bw, 24, 6, bg);
			if (sel) {
				RenderUtil.roundedRect(ctx, bx, by, 3, 24, 2, PURPLE);
			}
			String label = s == Sec.CRYSTAL ? "Crystal" : s.name().charAt(0) + s.name().substring(1).toLowerCase();
			ctx.drawTextWithShadow(textRenderer, label, bx + 10, by + 8, sel ? 0xFFFFFF : SUB);
			secButtons.add(new SecButton(s, bx, by, bw, 24));
			by += 28;
		}

		// footer hint inside sidebar
		ctx.drawTextWithShadow(textRenderer, "] to close", bx, py + ph - 16, 0x6E6E78);

		// content panel
		int cx = sbX + sbW + 14;
		int cw = width - cx - 16;
		RenderUtil.roundedRect(ctx, cx, py, cw, ph, 10, RenderUtil.withAlpha(0x12121A, alpha));

		String title = switch (section) {
			case CRYSTAL -> "Crystal";
			case ADVANCED -> "Advanced";
			case DEFENSIVE -> "Defensive";
			case UTILITY -> "Utility";
			case SETTINGS -> "Settings";
		};
		ctx.drawTextWithShadow(textRenderer, title, cx + 16, py + 14, TEXT);

		if (section == Sec.SETTINGS) {
			renderSettings(ctx, mouseX, mouseY, cx, py, cw, ph);
		} else {
			renderModules(ctx, mouseX, mouseY, cx, py, cw, ph, title);
		}
	}

	private void renderModules(DrawContext ctx, int mouseX, int mouseY,
							   int cx, int py, int cw, int ph, String title) {
		Category cat = switch (section) {
			case CRYSTAL -> Category.CRYSTAL;
			case ADVANCED -> Category.ADVANCED;
			case DEFENSIVE -> Category.DEFENSIVE;
			case UTILITY -> Category.UTILITY;
			case SETTINGS -> Category.CRYSTAL; // unused
		};
		List<Module> mods = HumanPvPClient.modules.byCategory(cat);
		int on = 0;
		for (Module m : mods) if (m.enabled) on++;
		String count = on + "/" + mods.size() + " on";
		ctx.drawTextWithShadow(textRenderer, count,
				cx + cw - 14 - textRenderer.getWidth(count), py + 14, on > 0 ? ON_COLOR : SUB);

		int areaTop = py + 40;
		int areaH = ph - 56;
		int step = 40;
		int total = mods.size() * step;
		int maxScroll = Math.max(0, total - areaH);
		if (scroll > maxScroll) scroll = maxScroll;
		if (scroll < 0) scroll = 0;

		ctx.enableScissor(cx, areaTop, cx + cw, areaTop + areaH);
		int ry = areaTop - scroll;
		for (Module m : mods) {
			if (ry + step > areaTop - step && ry < areaTop + areaH) {
				boolean hover = RenderUtil.inside(mouseX, mouseY, cx + 10, ry, cw - 20, 34);
				int bg = hover ? ROW_HOVER : (m.enabled ? ROW_ON : ROW_OFF);
				RenderUtil.roundedRect(ctx, cx + 10, ry, cw - 20, 34, 7, bg);

				int nameCol = m.enabled ? 0xC8FFE0 : TEXT;
				ctx.drawTextWithShadow(textRenderer, m.name, cx + 20, ry + 6, nameCol);
				String desc = textRenderer.trimToWidth(m.desc, cw - 60);
				ctx.drawTextWithShadow(textRenderer, desc, cx + 20, ry + 19, SUB);

				// toggle pill
				int pw = 30, phh = 14;
				int px = cx + cw - 20 - pw;
				int pyy = ry + 10;
				RenderUtil.roundedRect(ctx, px, pyy, pw, phh, 7, m.enabled ? ON_COLOR : OFF_COLOR);
				int kx = m.enabled ? px + pw - 8 : px + 8;
				RenderUtil.circle(ctx, kx, pyy + 7, 5, 0xF0F0F4);

				rows.add(new ModuleRow(m, cx + 10, ry, cw - 20, 34));
			}
			ry += step;
		}
		ctx.disableScissor();

		if (maxScroll > 0) {
			int barH = Math.max(20, (int) ((float) areaH / total * areaH));
			int barY = areaTop + (int) ((float) scroll / maxScroll * (areaH - barH));
			RenderUtil.roundedRect(ctx, cx + cw - 6, barY, 3, barH, 2, 0x40404F);
		}
	}

	private void renderSettings(DrawContext ctx, int mouseX, int mouseY,
								int cx, int py, int cw, int ph) {
		ctx.drawTextWithShadow(textRenderer,
				"every delay is randomised between min and max - just like a human",
				cx + 16, py + 26, SUB);

		int areaTop = py + 44;
		int areaH = ph - 60;
		int step = 26;
		int total = sliders.size() * step;
		int maxScroll = Math.max(0, total - areaH);
		if (scroll > maxScroll) scroll = maxScroll;
		if (scroll < 0) scroll = 0;

		ctx.enableScissor(cx, areaTop, cx + cw, areaTop + areaH);
		int ry = areaTop - scroll;
		for (Slider s : sliders) {
			if (ry + step > areaTop - step && ry < areaTop + areaH) {
				s.render(ctx, textRenderer, cx + 14, ry, cw - 28);
			}
			ry += step;
		}
		ctx.disableScissor();

		if (maxScroll > 0) {
			int barH = Math.max(20, (int) ((float) areaH / total * areaH));
			int barY = areaTop + (int) ((float) scroll / maxScroll * (areaH - barH));
			RenderUtil.roundedRect(ctx, cx + cw - 6, barY, 3, barH, 2, 0x40404F);
		}
	}

	// ------------------------------------------------------------ input

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (button == 0) {
			for (SecButton sb : secButtons) {
				if (RenderUtil.inside(mouseX, mouseY, sb.x, sb.y, sb.w, sb.h)) {
					if (section != sb.sec) {
						section = sb.sec;
						scroll = 0;
						clickSound();
					}
					return true;
				}
			}
			for (ModuleRow row : rows) {
				if (RenderUtil.inside(mouseX, mouseY, row.x, row.y, row.w, row.h)) {
					HumanPvPClient.modules.setEnabled(row.m, !row.m.enabled);
					clickSound();
					return true;
				}
			}
			if (section == Sec.SETTINGS) {
				for (Slider s : sliders) {
					if (s.hitTest(mouseX, mouseY)) {
						activeSlider = s;
						s.apply(mouseX);
						return true;
					}
				}
			}
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
		if (activeSlider != null) {
			activeSlider.apply(mouseX);
			return true;
		}
		return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
	}

	@Override
	public boolean mouseReleased(double mouseX, double mouseY, int button) {
		activeSlider = null;
		return super.mouseReleased(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		scroll -= (int) (verticalAmount * 14);
		return true;
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_RIGHT_BRACKET) {
			close();
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public void close() {
		ConfigManager.save(HumanPvPClient.config);
		super.close();
	}

	private void clickSound() {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player != null) {
			mc.player.playSound(SoundEvents.UI_BUTTON_CLICK, 0.35f, 1.5f);
		}
	}

	// ------------------------------------------------------------ sliders

	private void buildSliders() {
		var c = HumanPvPClient.config;
		sliders = List.of(
				new Slider("Reaction delay min", 20, 300, () -> c.reactionMin, v -> c.reactionMin = v, "ms"),
				new Slider("Reaction delay max", 40, 400, () -> c.reactionMax, v -> c.reactionMax = v, "ms"),
				new Slider("Place delay min", 30, 300, () -> c.placeMin, v -> c.placeMin = v, "ms"),
				new Slider("Place delay max", 50, 450, () -> c.placeMax, v -> c.placeMax = v, "ms"),
				new Slider("Break delay min", 20, 250, () -> c.breakMin, v -> c.breakMin = v, "ms"),
				new Slider("Break delay max", 40, 400, () -> c.breakMax, v -> c.breakMax = v, "ms"),
				new Slider("Slot switch min", 10, 200, () -> c.switchMin, v -> c.switchMin = v, "ms"),
				new Slider("Slot switch max", 20, 350, () -> c.switchMax, v -> c.switchMax = v, "ms"),
				new Slider("Attack delay min", 40, 250, () -> c.attackMin, v -> c.attackMin = v, "ms"),
				new Slider("Attack delay max", 60, 400, () -> c.attackMax, v -> c.attackMax = v, "ms"),
				new Slider("Turn speed min", 1, 8, () -> c.aimMin, v -> c.aimMin = v, "ticks"),
				new Slider("Turn speed max", 2, 12, () -> c.aimMax, v -> c.aimMax = v, "ticks"),
				new Slider("Crystal range", 30, 70, () -> (int) (c.crystalRange * 10),
						v -> c.crystalRange = v / 10.0, "blocks"));
	}

	private static final class Slider {
		final String label;
		final int min, max;
		final IntSupplier getter;
		final IntConsumer setter;
		final String unit;

		Slider(String label, int min, int max, IntSupplier getter, IntConsumer setter, String unit) {
			this.label = label;
			this.min = min;
			this.max = max;
			this.getter = getter;
			this.setter = setter;
			this.unit = unit;
		}

		int x, y, w;

		void render(DrawContext ctx, net.minecraft.client.font.TextRenderer tr, int x, int y, int w) {
			this.x = x;
			this.y = y;
			this.w = w;
			int v = getter.getAsInt();
			ctx.drawTextWithShadow(tr, label, x, y, SUB);
			String val = v + " " + unit;
			ctx.drawTextWithShadow(tr, val, x + w - tr.getWidth(val), y, TEXT);

			int trackY = y + 14;
			RenderUtil.roundedRect(ctx, x, trackY, w, 4, 2, 0x2E2E3A);
			float ratio = (v - min) / (float) Math.max(1, max - min);
			int fill = Math.max(4, (int) (w * ratio));
			RenderUtil.roundedRect(ctx, x, trackY, fill, 4, 2, ACCENT);
			RenderUtil.circle(ctx, x + fill, trackY + 2, 5, 0xF0F0F4);
		}

		boolean hitTest(double mx, double my) {
			return RenderUtil.inside(mx, my, x, y - 2, w, 24);
		}

		void apply(double mx) {
			double ratio = (mx - x) / (double) Math.max(1, w);
			ratio = Math.max(0, Math.min(1, ratio));
			int v = min + (int) Math.round(ratio * (max - min));
			setter.accept(v);
		}
	}
}
