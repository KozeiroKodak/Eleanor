package io.github.kozeirokodak.eleanor;

import android.content.Context;
import java.util.Locale;

/** Validates Auth0 configuration loaded strictly from Android string resources. */
final class Auth0Config {
    static final String PREF_ACTIVE = "auth0.session.active";
    static final String PREF_USER_SUB = "auth0.session.sub";
    static final String PREF_USER_EMAIL = "auth0.session.email";
    static final String DEFAULT_SCOPE = "openid profile email offline_access";

    private Auth0Config() {}

    static boolean isPlaceholder(String value) {
        if (value == null) return true;
        String trimmed = value.trim();
        return trimmed.isEmpty() || trimmed.toUpperCase(Locale.ROOT).startsWith("YOUR_AUTH0_");
    }

    static boolean isValidDomain(String domain) {
        if (isPlaceholder(domain)) return false;
        String d = domain.trim();
        return !d.contains("://") && !d.contains("/") && !d.contains("@")
            && !d.matches(".*\\s.*") && d.matches("[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    }

    static boolean isValidScheme(String scheme) {
        if (scheme == null) return false;
        String s = scheme.trim();
        return !s.isEmpty() && s.matches("[a-z][a-z0-9+.-]{1,31}");
    }

    static boolean isValidAudience(String audience) {
        if (audience == null) return false;
        String a = audience.trim();
        return a.startsWith("https://") && a.length() > 10 && !a.matches(".*\\s.*");
    }

    static boolean isConfigured(String domain, String clientId, String scheme) {
        return isValidDomain(domain) && !isPlaceholder(clientId) && isValidScheme(scheme);
    }

    static String problem(String domain, String clientId, String scheme) {
        if (isPlaceholder(domain) || isPlaceholder(clientId)) {
            return "Auth0 ainda não configurado neste build (defina com_auth0_domain e com_auth0_client_id em strings.xml).";
        }
        if (!isValidDomain(domain)) {
            return "Domínio Auth0 inválido (use apenas o hostname, sem https://).";
        }
        if (!isValidScheme(scheme)) {
            return "Esquema de callback Auth0 inválido (use apenas letras minúsculas).";
        }
        return "";
    }

    static String domain(Context ctx) { return ctx.getString(R.string.com_auth0_domain).trim(); }
    static String clientId(Context ctx) { return ctx.getString(R.string.com_auth0_client_id).trim(); }
    static String scheme(Context ctx) { return ctx.getString(R.string.com_auth0_scheme).trim(); }
    static String audience(Context ctx) { return ctx.getString(R.string.com_auth0_audience).trim(); }

    static boolean isConfigured(Context ctx) {
        return isConfigured(domain(ctx), clientId(ctx), scheme(ctx));
    }

    static String problem(Context ctx) {
        return problem(domain(ctx), clientId(ctx), scheme(ctx));
    }
}
