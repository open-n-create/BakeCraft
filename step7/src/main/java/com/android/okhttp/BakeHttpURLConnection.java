package com.android.okhttp;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Socket;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal real HTTP/1.1 client over a plain socket, behind the
 * com.android.okhttp.HttpHandler name libcore loads. Enough for
 * vanilla's http callers (Snooper POST, plain GETs): request
 * headers, POST body, status line, response headers,
 * Content-Length / chunked / close-delimited bodies. No redirects
 * following beyond HttpURLConnection defaults being off here, no
 * proxy, no TLS (https has its own honest-failure handler).
 */
final class BakeHttpURLConnection extends HttpURLConnection {
    private Socket socket;
    private InputStream responseStream;
    private OutputStream requestStream;
    private final ByteArrayOutputStream requestBody =
            new ByteArrayOutputStream();
    private boolean requestSent;
    private boolean responseRead;
    private final Map<String, List<String>> headers =
            new HashMap<String, List<String>>();
    private final List<String> headerKeys = new ArrayList<String>();

    BakeHttpURLConnection(URL url) {
        super(url);
    }

    public void connect() throws IOException {
        if (connected) return;
        // Connection is deferred until the request is actually sent
        // (getOutputStream/getInputStream), matching how callers set
        // headers/method after openConnection.
        connected = true;
    }

    public void disconnect() {
        connected = false;
        if (socket != null) {
            try { socket.close(); } catch (IOException ignored) {}
            socket = null;
        }
    }

    public boolean usingProxy() {
        return false;
    }

    public OutputStream getOutputStream() throws IOException {
        if (!doOutput) {
            throw new IOException("doOutput not set for " + url);
        }
        connect();
        if (requestStream == null) requestStream = requestBody;
        return requestStream;
    }

    private void sendRequest() throws IOException {
        if (requestSent) return;
        requestSent = true;
        connect();
        String host = url.getHost();
        int port = url.getPort() >= 0 ? url.getPort() : 80;
        socket = new Socket(host, port);
        if (getConnectTimeout() > 0) {
            socket.setSoTimeout(getConnectTimeout());
        }
        if (getReadTimeout() > 0) socket.setSoTimeout(getReadTimeout());
        String path = url.getFile();
        if (path == null || path.isEmpty()) path = "/";
        StringBuilder head = new StringBuilder();
        head.append(method).append(' ').append(path)
                .append(" HTTP/1.1\r\n");
        head.append("Host: ").append(host);
        if (port != 80) head.append(':').append(port);
        head.append("\r\n");
        head.append("Connection: close\r\n");
        boolean hasContentLength = false;
        Map<String, List<String>> props = getRequestProperties();
        for (Map.Entry<String, List<String>> e : props.entrySet()) {
            for (String value : e.getValue()) {
                head.append(e.getKey()).append(": ").append(value)
                        .append("\r\n");
                if ("Content-Length".equalsIgnoreCase(e.getKey())) {
                    hasContentLength = true;
                }
            }
        }
        byte[] body = requestBody.toByteArray();
        if (doOutput && !hasContentLength) {
            head.append("Content-Length: ").append(body.length)
                    .append("\r\n");
        }
        head.append("\r\n");
        OutputStream out = socket.getOutputStream();
        out.write(head.toString().getBytes("ISO-8859-1"));
        if (body.length > 0) out.write(body);
        out.flush();
    }

    private void readResponseHead() throws IOException {
        if (responseRead) return;
        sendRequest();
        responseRead = true;
        InputStream in = new BufferedInputStream(socket.getInputStream());
        String statusLine = readLine(in);
        if (statusLine == null) {
            throw new IOException("no HTTP response from " + url);
        }
        // HTTP/1.1 200 OK
        String[] parts = statusLine.split(" ", 3);
        if (parts.length >= 2) {
            try {
                responseCode = Integer.parseInt(parts[1]);
            } catch (NumberFormatException ignored) {
                responseCode = -1;
            }
            responseMessage = parts.length >= 3 ? parts[2] : "";
        }
        addHeader(null, statusLine);
        String line;
        while ((line = readLine(in)) != null && !line.isEmpty()) {
            int colon = line.indexOf(':');
            if (colon > 0) {
                addHeader(line.substring(0, colon).trim(),
                        line.substring(colon + 1).trim());
            }
        }
        responseStream = bodyStream(in);
    }

    private void addHeader(String key, String value) {
        List<String> values = headers.get(key);
        if (values == null) {
            values = new ArrayList<String>();
            headers.put(key, values);
            headerKeys.add(key);
        }
        values.add(value);
    }

    private InputStream bodyStream(InputStream in) throws IOException {
        String encoding = getHeaderField("Transfer-Encoding");
        if (encoding != null
                && encoding.toLowerCase().indexOf("chunked") >= 0) {
            return new ByteArrayInputStream(readChunked(in));
        }
        String length = getHeaderField("Content-Length");
        if (length != null) {
            try {
                int n = Integer.parseInt(length.trim());
                byte[] data = new byte[n];
                int off = 0;
                while (off < n) {
                    int read = in.read(data, off, n - off);
                    if (read < 0) break;
                    off += read;
                }
                if (off < n) {
                    byte[] trimmed = new byte[off];
                    System.arraycopy(data, 0, trimmed, 0, off);
                    data = trimmed;
                }
                return new ByteArrayInputStream(data);
            } catch (NumberFormatException ignored) {
                // fall through to close-delimited
            }
        }
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) all.write(buf, 0, n);
        return new ByteArrayInputStream(all.toByteArray());
    }

    private byte[] readChunked(InputStream in) throws IOException {
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        while (true) {
            String sizeLine = readLine(in);
            if (sizeLine == null) break;
            int semi = sizeLine.indexOf(';');
            if (semi >= 0) sizeLine = sizeLine.substring(0, semi);
            int size;
            try {
                size = Integer.parseInt(sizeLine.trim(), 16);
            } catch (NumberFormatException e) {
                break;
            }
            if (size <= 0) {
                // Trailer headers until empty line.
                String line;
                while ((line = readLine(in)) != null && !line.isEmpty()) {
                    // discard
                }
                break;
            }
            byte[] chunk = new byte[size];
            int off = 0;
            while (off < size) {
                int read = in.read(chunk, off, size - off);
                if (read < 0) break;
                off += read;
            }
            all.write(chunk, 0, off);
            readLine(in); // trailing CRLF
        }
        return all.toByteArray();
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream line = new ByteArrayOutputStream();
        int c;
        boolean any = false;
        while ((c = in.read()) >= 0) {
            any = true;
            if (c == '\n') break;
            if (c != '\r') line.write(c);
        }
        if (!any) return null;
        return new String(line.toByteArray(), "ISO-8859-1");
    }

    public InputStream getInputStream() throws IOException {
        readResponseHead();
        if (responseCode >= 400) {
            throw new IOException("HTTP " + responseCode + " for " + url);
        }
        return responseStream;
    }

    public InputStream getErrorStream() {
        try {
            readResponseHead();
            return responseStream;
        } catch (IOException e) {
            return null;
        }
    }

    public int getResponseCode() throws IOException {
        readResponseHead();
        return responseCode;
    }

    public String getResponseMessage() throws IOException {
        readResponseHead();
        return responseMessage;
    }

    public String getHeaderField(String name) {
        // Headers are only known after the response head; callers
        // asking earlier (bodyStream) already triggered the read.
        List<String> values = headers.get(name);
        if (values == null && name != null) {
            for (Map.Entry<String, List<String>> e : headers.entrySet()) {
                if (e.getKey() != null
                        && e.getKey().equalsIgnoreCase(name)) {
                    values = e.getValue();
                    break;
                }
            }
        }
        return values == null || values.isEmpty() ? null : values.get(0);
    }

    public Map<String, List<String>> getHeaderFields() {
        try {
            readResponseHead();
        } catch (IOException ignored) {
        }
        return headers;
    }

    public String getHeaderFieldKey(int n) {
        try {
            readResponseHead();
        } catch (IOException ignored) {
        }
        return n >= 0 && n < headerKeys.size() ? headerKeys.get(n) : null;
    }

    public String getHeaderField(int n) {
        String key = getHeaderFieldKey(n);
        List<String> values = headers.get(key);
        return values == null || values.isEmpty() ? null : values.get(0);
    }
}
