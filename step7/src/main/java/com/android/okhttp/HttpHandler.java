package com.android.okhttp;

import java.io.IOException;
import java.net.Proxy;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;

/**
 * BakeCraft URL handler for http:.
 *
 * RoboVM's runtime is old Android libcore: URL.setupStreamHandler
 * loads com.android.okhttp.HttpHandler by class name for http URLs,
 * but that class is not in the runtime / is tree-shaken, so merely
 * constructing a URL throws AssertionError(ClassNotFoundException)
 * (XR Step 7: Snooper.<init> new URL(...) stopped
 * Minecraft.<init>). Providing the class under the exact name
 * libcore asks for, force-linked in robovm.xml because it is only
 * reached by name, makes URL construction work. The connection is
 * a real socket HTTP/1.1 client (see BakeHttpURLConnection);
 * https is separate and still placeholder-TLS honest.
 */
public class HttpHandler extends URLStreamHandler {
    protected URLConnection openConnection(URL url) throws IOException {
        return new BakeHttpURLConnection(url);
    }

    protected URLConnection openConnection(URL url, Proxy proxy)
            throws IOException {
        return new BakeHttpURLConnection(url);
    }

    protected int getDefaultPort() {
        return 80;
    }
}
