package de.stellantisapp;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

/** Accept a raw one-time code or the manufacturer's complete redirect URL. */
public final class OAuthInput {
    private OAuthInput() {}

    public static String parameter(String query, String name) {
        if (query == null) return null;
        for (String item : query.split("&")) {
            String[] pair = item.split("=", 2);
            if (decode(pair[0]).equals(name)) return pair.length == 2 ? decode(pair[1]) : "";
        }
        return null;
    }

    public static String code(String text) {
        String value = text.trim();
        if (value.contains("://")) {
            try {
                URI uri = URI.create(value);
                if (parameter(uri.getRawQuery(), "error") != null)
                    throw new IllegalArgumentException();
                value = parameter(uri.getRawQuery(), "code");
            } catch (RuntimeException e) {
                throw new IllegalArgumentException(AppText.text("Die Rückleitung enthält keinen gültigen OAuth-Code."));
            }
        }
        if (value == null || value.isEmpty() || value.length() > 8192
                || value.chars().anyMatch(Character::isWhitespace))
            throw new IllegalArgumentException(AppText.text("Bitte einen frischen OAuth-Code oder die vollständige Rückleitungs-URL einfügen."));
        return value;
    }

    public static String callback(String url, String redirect, String state) {
        try {
            URI target = URI.create(url), expected = URI.create(redirect);
            if (!expected.getScheme().equals(target.getScheme())
                    || !expected.getRawAuthority().equals(target.getRawAuthority())
                    || !expected.getPath().equals(target.getPath())
                    || state == null || !state.equals(parameter(target.getRawQuery(), "state")))
                throw new IllegalArgumentException();
            return code(url);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException(AppText.text("Die Rückleitung gehört nicht zu dieser Anmeldung."));
        }
    }

    private static String decode(String value) {
        try { return URLDecoder.decode(value, "UTF-8"); }
        catch (java.io.UnsupportedEncodingException impossible) { throw new AssertionError(impossible); }
    }
}
