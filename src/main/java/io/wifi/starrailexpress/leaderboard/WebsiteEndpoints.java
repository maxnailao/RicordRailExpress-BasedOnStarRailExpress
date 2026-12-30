package io.wifi.starrailexpress.leaderboard;

import java.net.URI;
import java.util.Set;

/** Upgrade known deployment URLs from existing config files, preserving custom hosts. */
public final class WebsiteEndpoints {
    private static final Set<String> OFFICIAL = Set.of("182-92-91-152.sslip.io", "182.92.91.152",
            "39.96.202.48", "39-96-202-48.sslip.io");

    private WebsiteEndpoints() {}

    public static String resolve(String configured) {
        if (configured == null || configured.isBlank()) return "";
        String url = configured.strip();
        try {
            URI uri = URI.create(url);
            if (uri.getHost() != null && OFFICIAL.contains(uri.getHost().toLowerCase(java.util.Locale.ROOT))
                    && uri.getRawPath().startsWith("/sre-api/") && uri.getUserInfo() == null
                    && ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))) {
                return "https://39.96.202.48" + url.substring(url.indexOf("/sre-api/"));
            }
        } catch (IllegalArgumentException ignored) {
            return "";
        }
        return url;
    }

    static String sibling(String configured, String route) {
        String url = resolve(configured);
        int index = url.indexOf("/sre-api/");
        return index < 0 ? "" : url.substring(0, index) + "/sre-api/" + route;
    }
}
