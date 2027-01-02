package info.tciu.mapoverlay;

/** Colours. */
final class Draw {
	static final int BG = 0xF205080F, SURFACE = 0xFF111722, HOVER = 0xFF1C2635, EDGE = 0xFF26374A;
	static final int ICE = 0xFF6FE7FF, TEAL = 0xFF2B7A78, TEXT = 0xFFEAF2F8, MUTED = 0xFF8FA3B5, WARN = 0xFFFFB454;

	private Draw() {
	}

	static int alpha(int rgb, double a) {
		return (int) Math.round(Math.max(0, Math.min(1, a)) * 255) << 24 | rgb & 0xFFFFFF;
	}

	static boolean light(int rgb) {
		return (.299 * (rgb >> 16 & 255) + .587 * (rgb >> 8 & 255) + .114 * (rgb & 255)) / 255 > .55;
	}
}
