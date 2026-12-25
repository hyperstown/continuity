package eu.toldi.infinityforlemmy.utils;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;

import java.net.InetSocketAddress;
import java.net.Proxy;

import okhttp3.OkHttpClient;

/** Applies the user's proxy settings to the app's HTTP clients. Changes take effect after a restart. */
public final class ProxySettings {
    private ProxySettings() {}

    public static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(SharedPreferencesUtils.PROXY_SHARED_PREFERENCES_FILE, Context.MODE_PRIVATE);
    }

    public static OkHttpClient.Builder apply(OkHttpClient.Builder builder, SharedPreferences preferences) {
        Proxy proxy = proxy(preferences);
        if (proxy != null) {
            builder.proxy(proxy);
        }
        return builder;
    }

    /**
     * The configured proxy, {@link Proxy#NO_PROXY} for Direct, or null when the proxy is off or its settings
     * are invalid. The address is left unresolved so that building a client never performs a DNS lookup.
     */
    @Nullable
    public static Proxy proxy(SharedPreferences preferences) {
        if (!preferences.getBoolean(SharedPreferencesUtils.PROXY_ENABLED, false)) {
            return null;
        }
        Proxy.Type type;
        try {
            type = Proxy.Type.valueOf(preferences.getString(SharedPreferencesUtils.PROXY_TYPE, "HTTP"));
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (type == Proxy.Type.DIRECT) {
            return Proxy.NO_PROXY;
        }
        String host = preferences.getString(SharedPreferencesUtils.PROXY_HOSTNAME, "127.0.0.1");
        int port = parsePort(preferences.getString(SharedPreferencesUtils.PROXY_PORT, "1080"));
        if (host == null || host.trim().isEmpty() || port < 0) {
            return null;
        }
        return new Proxy(type, InetSocketAddress.createUnresolved(host.trim(), port));
    }

    /** The address of a proxy as {@link androidx.webkit.ProxyConfig} wants to have it. */
    public static String address(Proxy proxy) {
        InetSocketAddress address = (InetSocketAddress) proxy.address();
        String host = address.getHostString();
        return (proxy.type() == Proxy.Type.SOCKS ? "socks" : "http") + "://"
                + (host.contains(":") && !host.startsWith("[") ? "[" + host + "]" : host) + ":" + address.getPort();
    }

    /** The port number, or -1 when the text is not a port between 0 and 65535. */
    public static int parsePort(@Nullable String text) {
        try {
            int port = Integer.parseInt(text == null ? "" : text.trim());
            return port >= 0 && port <= 65535 ? port : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
