package io.github.kozeirokodak.eleanor;

import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/** Wire validation for the Auth0 Connected Accounts redirect. */
final class GithubLinkProtocol {
    private static final SecureRandom RANDOM = new SecureRandom();

    private GithubLinkProtocol() {}

    static String randomValue() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return base64(bytes);
    }

    static String pkceChallenge(String verifier) {
        try {
            return base64(MessageDigest.getInstance("SHA-256")
                .digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static String base64(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static URI browserUri(String domain, String connectUri, String ticket) {
        URI uri = URI.create(connectUri);
        if (!"https".equals(uri.getScheme()) || !domain.equalsIgnoreCase(uri.getHost())
                || uri.getPort() != -1 || uri.getRawUserInfo() != null
                || uri.getRawQuery() != null || uri.getRawFragment() != null
                || !("/connect".equals(uri.getRawPath()) || "/connected-accounts/connect".equals(uri.getRawPath()))
                || !ticket.matches("[A-Za-z0-9._~-]{1,2048}")) {
            throw new IllegalArgumentException("Invalid Auth0 connect URL");
        }
        return URI.create(connectUri + "?ticket=" + ticket);
    }

    /** Null marks a provider error that belongs to this transaction. */
    static String callbackCode(URI callback, URI expected, String state) {
        if (!expected.getScheme().equals(callback.getScheme())
                || !expected.getRawAuthority().equals(callback.getRawAuthority())
                || !expected.getRawPath().equals(callback.getRawPath())) {
            throw new IllegalArgumentException("Unexpected redirect");
        }
        Map<String, String> values = new HashMap<>();
        readParams(callback.getRawQuery(), values);
        readParams(callback.getRawFragment(), values);
        if (!state.equals(values.get("state"))) {
            throw new IllegalArgumentException("Unexpected state");
        }
        if (values.containsKey("error")) return null;
        String code = values.get("connect_code");
        if (code == null || code.isEmpty() || code.length() > 4096) {
            throw new IllegalArgumentException("Invalid connection code");
        }
        return code;
    }

    private static void readParams(String raw, Map<String, String> values) {
        if (raw == null || raw.isEmpty()) return;
        if (raw.length() > 8192) throw new IllegalArgumentException("Redirect too long");
        for (String item : raw.split("&")) {
            int delimiter = item.indexOf('=');
            if (delimiter <= 0) throw new IllegalArgumentException("Invalid redirect parameter");
            String key = decode(item.substring(0, delimiter));
            String value = decode(item.substring(delimiter + 1));
            if (values.putIfAbsent(key, value) != null) {
                throw new IllegalArgumentException("Duplicate redirect parameter");
            }
        }
    }

    private static String decode(String value) {
        try {
            return URLDecoder.decode(value, StandardCharsets.UTF_8.name());
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException("UTF-8 unavailable", e);
        }
    }
}
