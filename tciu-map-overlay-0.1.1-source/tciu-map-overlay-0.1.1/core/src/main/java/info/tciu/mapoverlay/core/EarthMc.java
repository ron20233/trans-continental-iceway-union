package info.tciu.mapoverlay.core;

import java.util.Locale;

public final class EarthMc {
	private EarthMc() {
	}

	/** True for earthmc.net and its subdomains, with or without a port. */
	public static boolean matches(String address) {
		if (address == null) return false;
		String host = address.trim().toLowerCase(Locale.ROOT);
		int colon = host.indexOf(':');
		if (colon >= 0) host = host.substring(0, colon);
		if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
		return host.equals("earthmc.net") || host.endsWith(".earthmc.net");
	}
}
