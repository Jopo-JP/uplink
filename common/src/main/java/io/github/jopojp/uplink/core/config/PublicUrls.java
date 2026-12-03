package io.github.jopojp.uplink.core.config;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/** Validates {@code web.publicUrl}: http or https, a host, optional port, nothing else. */
final class PublicUrls {
    private PublicUrls() {}

    static URI parse(String text) {
        URI uri;
        try {
            uri = new URI(text.strip());
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("not a URL: " + text);
        }
        validate(uri);
        return uri;
    }

    static void validate(URI uri) {
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw new IllegalArgumentException("must start with http:// or https://");
        }
        if (uri.getHost() == null) {
            throw new IllegalArgumentException("needs a host name");
        }
        String path = uri.getRawPath();
        if (uri.getRawUserInfo() != null
                || uri.getRawQuery() != null
                || uri.getRawFragment() != null
                || (path != null && !path.isEmpty() && !path.equals("/"))) {
            throw new IllegalArgumentException("only scheme, host and port are supported (no path)");
        }
    }
}
