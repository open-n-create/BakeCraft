package com.android.okhttp;

import java.io.IOException;
import java.net.Proxy;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.security.Principal;
import java.security.cert.Certificate;

import javax.net.ssl.HttpsURLConnection;

/**
 * BakeCraft URL handler for https:. Same libcore by-name loading
 * trap as HttpHandler. URL construction must succeed (auth/social
 * code builds https URLs during Minecraft.<init>); connecting
 * fails loudly because real TLS (iOS SecureTransport) is not wired
 * yet - the Step 3 placeholder TLS provider cannot open sockets.
 * Faking a successful https connection would be worse.
 */
public class HttpsHandler extends URLStreamHandler {
    protected URLConnection openConnection(URL url) throws IOException {
        return new BakeHttpsURLConnection(url);
    }

    protected URLConnection openConnection(URL url, Proxy proxy)
            throws IOException {
        return new BakeHttpsURLConnection(url);
    }

    protected int getDefaultPort() {
        return 443;
    }

    static final class BakeHttpsURLConnection extends HttpsURLConnection {
        BakeHttpsURLConnection(URL url) {
            super(url);
        }

        public String getCipherSuite() {
            return "TLS_NULL_WITH_NULL_NULL";
        }

        public Certificate[] getLocalCertificates() {
            return null;
        }

        public Certificate[] getServerCertificates() {
            return new Certificate[0];
        }

        public Principal getPeerPrincipal() {
            return null;
        }

        public Principal getLocalPrincipal() {
            return null;
        }

        public void disconnect() {
        }

        public boolean usingProxy() {
            return false;
        }

        public void connect() throws IOException {
            throw new IOException("BakeCraft: https not wired yet "
                    + "(placeholder TLS, no SecureTransport): " + url);
        }
    }
}
