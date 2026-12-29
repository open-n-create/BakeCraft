package bakecraft.shim;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.security.Provider;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.Enumeration;

import javax.net.ssl.KeyManager;
import javax.net.ssl.SSLContextSpi;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLServerSocketFactory;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSessionContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;

/**
 * Placeholder TLS provider. The MobiVM runtime registers its JSSE
 * provider (Conscrypt) by class name, so AOT tree-shaking strips it and
 * SSLContext.getInstance("TLS") throws NoSuchAlgorithmException on
 * device (Step 3 XR screenshot: httpclient builder init). Vanilla and
 * httpclient create an SSLContext during startup even before any
 * network use, so that call must not crash.
 *
 * This provider makes context creation succeed; actually opening a TLS
 * socket still fails loudly. Real TLS has to come from iOS
 * (SecureTransport / Network.framework) in a later step - this is not
 * a TLS implementation and must never be mistaken for one.
 */
public final class BakeTlsProvider extends Provider {
    private static final long serialVersionUID = 1L;

    public BakeTlsProvider() {
        super("BakeCraftTLS", 1.0,
              "Placeholder SSLContext (no TLS yet; iOS SecureTransport later)");
        String spi = "bakecraft.shim.BakeTlsProvider$Spi";
        put("SSLContext.TLS", spi);
        put("SSLContext.SSL", spi);
        put("SSLContext.TLSv1", spi);
        put("SSLContext.TLSv1.1", spi);
        put("SSLContext.TLSv1.2", spi);
        put("SSLContext.TLSv1.3", spi);
        put("SSLContext.Default", spi);
    }

    private static IOException noTls() {
        return new IOException(
            "BakeCraft: TLS not implemented yet (placeholder SSLContext)");
    }

    public static final class Spi extends SSLContextSpi {
        protected void engineInit(KeyManager[] km, TrustManager[] tm,
                                  SecureRandom random) {
            // Nothing to initialise until real TLS lands.
        }

        protected SSLSocketFactory engineGetSocketFactory() {
            return new SocketFactoryImpl();
        }

        protected SSLServerSocketFactory engineGetServerSocketFactory() {
            return new ServerSocketFactoryImpl();
        }

        protected SSLEngine engineCreateSSLEngine() {
            throw new UnsupportedOperationException(
                "BakeCraft: TLS not implemented yet (placeholder SSLContext)");
        }

        protected SSLEngine engineCreateSSLEngine(String host, int port) {
            throw new UnsupportedOperationException(
                "BakeCraft: TLS not implemented yet (placeholder SSLContext)");
        }

        protected SSLSessionContext engineGetServerSessionContext() {
            return new SessionContextImpl();
        }

        protected SSLSessionContext engineGetClientSessionContext() {
            return new SessionContextImpl();
        }
    }

    private static final class SocketFactoryImpl extends SSLSocketFactory {
        public String[] getDefaultCipherSuites() { return new String[0]; }
        public String[] getSupportedCipherSuites() { return new String[0]; }

        public Socket createSocket(Socket s, String host, int port,
                                   boolean autoClose) throws IOException {
            throw noTls();
        }
        public Socket createSocket() throws IOException { throw noTls(); }
        public Socket createSocket(String host, int port) throws IOException {
            throw noTls();
        }
        public Socket createSocket(String host, int port,
                                   InetAddress localHost, int localPort)
                throws IOException {
            throw noTls();
        }
        public Socket createSocket(InetAddress host, int port)
                throws IOException {
            throw noTls();
        }
        public Socket createSocket(InetAddress address, int port,
                                   InetAddress localAddress, int localPort)
                throws IOException {
            throw noTls();
        }
    }

    private static final class ServerSocketFactoryImpl
            extends SSLServerSocketFactory {
        public String[] getDefaultCipherSuites() { return new String[0]; }
        public String[] getSupportedCipherSuites() { return new String[0]; }

        public ServerSocket createServerSocket() throws IOException {
            throw noTls();
        }
        public ServerSocket createServerSocket(int port) throws IOException {
            throw noTls();
        }
        public ServerSocket createServerSocket(int port, int backlog)
                throws IOException {
            throw noTls();
        }
        public ServerSocket createServerSocket(int port, int backlog,
                                               InetAddress ifAddress)
                throws IOException {
            throw noTls();
        }
    }

    private static final class SessionContextImpl implements SSLSessionContext {
        private int cacheSize;
        private int timeout;

        public Enumeration<byte[]> getIds() {
            return Collections.enumeration(Collections.<byte[]>emptyList());
        }
        public SSLSession getSession(byte[] sessionId) { return null; }
        public void setSessionCacheSize(int size) { cacheSize = size; }
        public int getSessionCacheSize() { return cacheSize; }
        public void setSessionTimeout(int seconds) { timeout = seconds; }
        public int getSessionTimeout() { return timeout; }
    }
}
