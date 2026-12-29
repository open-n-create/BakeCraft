package bakecraft.shim;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.security.InvalidKeyException;
import java.security.Key;
import java.security.KeyFactorySpi;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.PublicKey;
import java.security.SignatureException;
import java.security.SignatureSpi;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.KeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;

/**
 * Pure-Java RSA KeyFactory + SHA1/SHA256/MD5withRSA verify.
 *
 * The MobiVM runtime registers its security providers by class name,
 * so AOT tree-shaking strips them (same trap as MessageDigest in
 * Step 3 and the placeholder TLS provider). On the XR,
 * KeyFactory.getInstance("RSA") therefore threw inside
 * YggdrasilMinecraftSessionService.<init>, which authlib catches and
 * rethrows as Error("Missing/invalid yggdrasil public key!") - that
 * stopped Minecraft.<init> at the session service (Step 7 round 5
 * log), even though yggdrasil_session_pubkey.der is in the fat jar.
 *
 * This provider parses the X.509 SubjectPublicKeyInfo DER authlib
 * ships and verifies PKCS#1 v1.5 signatures with BigInteger.modPow
 * plus the pure-Java Digests hashes. Signing is refused: there is no
 * private key on device and inventing one would be wrong.
 */
public final class BakeRsaProvider extends Provider {
    private static final long serialVersionUID = 1L;

    public BakeRsaProvider() {
        super("BakeCraftRSA", 1.0,
              "Pure-Java RSA key factory + PKCS#1 v1.5 verify");
        put("KeyFactory.RSA", "bakecraft.shim.BakeRsaProvider$KeyFactorySpiImpl");
        put("Signature.SHA1withRSA", "bakecraft.shim.BakeRsaProvider$Sha1Spi");
        put("Signature.SHA256withRSA", "bakecraft.shim.BakeRsaProvider$Sha256Spi");
        put("Signature.MD5withRSA", "bakecraft.shim.BakeRsaProvider$Md5Spi");
    }

    // ---- RSA public key ----
    public static final class RsaPublicKey implements RSAPublicKey {
        private static final long serialVersionUID = 1L;
        private final BigInteger modulus;
        private final BigInteger exponent;
        private final byte[] encoded;

        RsaPublicKey(BigInteger modulus, BigInteger exponent, byte[] encoded) {
            this.modulus = modulus;
            this.exponent = exponent;
            this.encoded = encoded;
        }

        public String getAlgorithm() { return "RSA"; }
        public String getFormat() { return "X.509"; }
        public byte[] getEncoded() {
            return encoded == null ? encodeSpki(modulus, exponent)
                                   : encoded.clone();
        }
        public BigInteger getModulus() { return modulus; }
        public BigInteger getPublicExponent() { return exponent; }
    }

    // ---- minimal DER reader (SEQUENCE / INTEGER / BIT STRING / OID) ----
    private static final class Der {
        private final byte[] buf;
        private int pos;
        Der(byte[] buf) { this.buf = buf; }

        private int readByte() throws InvalidKeySpecException {
            if (pos >= buf.length) throw new InvalidKeySpecException("truncated DER");
            return buf[pos++] & 0xFF;
        }
        private int readLength() throws InvalidKeySpecException {
            int first = readByte();
            if ((first & 0x80) == 0) return first;
            int n = first & 0x7F;
            if (n == 0 || n > 4) throw new InvalidKeySpecException("bad DER length");
            int len = 0;
            for (int i = 0; i < n; i++) len = (len << 8) | readByte();
            return len;
        }
        /** Reads one TLV, returns content bytes; tag checked by caller via lastTag. */
        int lastTag;
        byte[] readTlv() throws InvalidKeySpecException {
            lastTag = readByte();
            int len = readLength();
            if (pos + len > buf.length) throw new InvalidKeySpecException("truncated DER value");
            byte[] out = Arrays.copyOfRange(buf, pos, pos + len);
            pos += len;
            return out;
        }
    }

    static RsaPublicKey parseSpki(byte[] der) throws InvalidKeySpecException {
        Der outer = new Der(der);
        byte[] spki = outer.readTlv();
        if (outer.lastTag != 0x30) throw new InvalidKeySpecException("SPKI not a SEQUENCE");
        Der in = new Der(spki);
        byte[] algId = in.readTlv();
        if (in.lastTag != 0x30) throw new InvalidKeySpecException("algId not a SEQUENCE");
        Der alg = new Der(algId);
        byte[] oid = alg.readTlv();
        // rsaEncryption OID 1.2.840.113549.1.1.1
        byte[] rsaOid = {0x2A, (byte) 0x86, 0x48, (byte) 0x86, (byte) 0xF7,
                         0x0D, 0x01, 0x01, 0x01};
        if (alg.lastTag != 0x06 || !Arrays.equals(oid, rsaOid)) {
            throw new InvalidKeySpecException("not an RSA public key");
        }
        byte[] bitString = in.readTlv();
        if (in.lastTag != 0x03 || bitString.length == 0 || bitString[0] != 0) {
            throw new InvalidKeySpecException("bad SPKI BIT STRING");
        }
        Der keyDer = new Der(Arrays.copyOfRange(bitString, 1, bitString.length));
        byte[] keySeq = keyDer.readTlv();
        if (keyDer.lastTag != 0x30) throw new InvalidKeySpecException("RSA key not a SEQUENCE");
        Der ints = new Der(keySeq);
        byte[] modBytes = ints.readTlv();
        if (ints.lastTag != 0x02) throw new InvalidKeySpecException("modulus not INTEGER");
        byte[] expBytes = ints.readTlv();
        if (ints.lastTag != 0x02) throw new InvalidKeySpecException("exponent not INTEGER");
        return new RsaPublicKey(new BigInteger(modBytes),
                                new BigInteger(expBytes), der.clone());
    }

    private static byte[] derTlv(int tag, byte[] content) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(tag);
        int len = content.length;
        if (len < 128) {
            out.write(len);
        } else {
            int n = 0;
            for (int v = len; v > 0; v >>= 8) n++;
            out.write(0x80 | n);
            for (int i = n - 1; i >= 0; i--) out.write((len >> (8 * i)) & 0xFF);
        }
        out.write(content, 0, content.length);
        return out.toByteArray();
    }

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] p : parts) out.write(p, 0, p.length);
        return out.toByteArray();
    }

    static byte[] encodeSpki(BigInteger modulus, BigInteger exponent) {
        byte[] algId = derTlv(0x30, concat(
                derTlv(0x06, new byte[]{0x2A, (byte) 0x86, 0x48, (byte) 0x86,
                                        (byte) 0xF7, 0x0D, 0x01, 0x01, 0x01}),
                derTlv(0x05, new byte[0])));
        byte[] keySeq = derTlv(0x30, concat(
                derTlv(0x02, modulus.toByteArray()),
                derTlv(0x02, exponent.toByteArray())));
        byte[] bitString = derTlv(0x03, concat(new byte[]{0}, keySeq));
        return derTlv(0x30, concat(algId, bitString));
    }

    // ---- KeyFactory SPI ----
    public static final class KeyFactorySpiImpl extends KeyFactorySpi {
        protected PublicKey engineGeneratePublic(KeySpec keySpec)
                throws InvalidKeySpecException {
            if (keySpec instanceof X509EncodedKeySpec) {
                return parseSpki(((X509EncodedKeySpec) keySpec).getEncoded());
            }
            if (keySpec instanceof RSAPublicKeySpec) {
                RSAPublicKeySpec spec = (RSAPublicKeySpec) keySpec;
                return new RsaPublicKey(spec.getModulus(),
                                        spec.getPublicExponent(), null);
            }
            throw new InvalidKeySpecException(
                    "unsupported key spec: " + keySpec);
        }

        protected PrivateKey engineGeneratePrivate(KeySpec keySpec)
                throws InvalidKeySpecException {
            throw new InvalidKeySpecException(
                    "BakeCraft RSA provider has no private keys");
        }

        @SuppressWarnings("unchecked")
        protected <T extends KeySpec> T engineGetKeySpec(Key key, Class<T> keySpec)
                throws InvalidKeySpecException {
            if (key instanceof RSAPublicKey) {
                RSAPublicKey rsa = (RSAPublicKey) key;
                if (keySpec == X509EncodedKeySpec.class) {
                    return (T) new X509EncodedKeySpec(rsa.getEncoded());
                }
                if (keySpec == RSAPublicKeySpec.class) {
                    return (T) new RSAPublicKeySpec(rsa.getModulus(),
                                                     rsa.getPublicExponent());
                }
            }
            throw new InvalidKeySpecException("unsupported key spec: " + keySpec);
        }

        protected Key engineTranslateKey(Key key) throws InvalidKeyException {
            if (key instanceof RSAPublicKey) {
                RSAPublicKey rsa = (RSAPublicKey) key;
                return new RsaPublicKey(rsa.getModulus(),
                                        rsa.getPublicExponent(),
                                        rsa.getEncoded());
            }
            throw new InvalidKeyException("not an RSA public key: " + key);
        }
    }

    // ---- Signature SPI (verify only) ----
    public abstract static class RsaVerifySpi extends SignatureSpi {
        private RSAPublicKey key;
        private MessageDigest digest;

        abstract String hashAlgorithm();
        abstract byte[] digestInfoPrefix();

        protected void engineInitVerify(PublicKey publicKey)
                throws InvalidKeyException {
            if (!(publicKey instanceof RSAPublicKey)) {
                throw new InvalidKeyException("not an RSA public key");
            }
            key = (RSAPublicKey) publicKey;
            try {
                digest = Digests.getInstance(hashAlgorithm());
            } catch (NoSuchAlgorithmException e) {
                throw new InvalidKeyException(e);
            }
        }

        protected void engineInitSign(PrivateKey privateKey)
                throws InvalidKeyException {
            throw new InvalidKeyException(
                    "BakeCraft RSA provider cannot sign (no private keys)");
        }

        protected void engineUpdate(byte b) { digest.update(b); }
        protected void engineUpdate(byte[] b, int off, int len) {
            digest.update(b, off, len);
        }

        protected byte[] engineSign() throws SignatureException {
            throw new SignatureException(
                    "BakeCraft RSA provider cannot sign (no private keys)");
        }

        protected boolean engineVerify(byte[] signature)
                throws SignatureException {
            if (key == null) throw new SignatureException("not initialised");
            byte[] hash = digest.digest();
            BigInteger modulus = key.getModulus();
            int k = (modulus.bitLength() + 7) / 8;
            if (signature.length != k) return false;
            BigInteger s = new BigInteger(1, signature);
            if (s.compareTo(modulus) >= 0) return false;
            byte[] em = s.modPow(key.getPublicExponent(), modulus).toByteArray();
            // Left-pad to k bytes (toByteArray may add a sign byte).
            byte[] padded = new byte[k];
            int srcPos = Math.max(0, em.length - k);
            int count = Math.min(em.length, k);
            System.arraycopy(em, srcPos, padded, k - count, count);
            // PKCS#1 v1.5: 00 01 FF...FF 00 DigestInfo||hash
            byte[] prefix = digestInfoPrefix();
            int tLen = prefix.length + hash.length;
            if (k < tLen + 11) return false;
            if (padded[0] != 0 || padded[1] != 1) return false;
            int sep = k - tLen - 1;
            for (int i = 2; i < sep; i++) {
                if (padded[i] != (byte) 0xFF) return false;
            }
            if (padded[sep] != 0) return false;
            for (int i = 0; i < prefix.length; i++) {
                if (padded[sep + 1 + i] != prefix[i]) return false;
            }
            for (int i = 0; i < hash.length; i++) {
                if (padded[sep + 1 + prefix.length + i] != hash[i]) return false;
            }
            return true;
        }

        @Deprecated
        protected void engineSetParameter(String param, Object value) {}
        @Deprecated
        protected Object engineGetParameter(String param) { return null; }
    }

    public static final class Sha1Spi extends RsaVerifySpi {
        String hashAlgorithm() { return "SHA-1"; }
        byte[] digestInfoPrefix() {
            return new byte[]{0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2B, 0x0E,
                              0x03, 0x02, 0x1A, 0x05, 0x00, 0x04, 0x14};
        }
    }

    public static final class Sha256Spi extends RsaVerifySpi {
        String hashAlgorithm() { return "SHA-256"; }
        byte[] digestInfoPrefix() {
            return new byte[]{0x30, 0x31, 0x30, 0x0D, 0x06, 0x09, 0x60, (byte) 0x86,
                              0x48, 0x01, 0x65, 0x03, 0x04, 0x02, 0x01, 0x05,
                              0x00, 0x04, 0x20};
        }
    }

    public static final class Md5Spi extends RsaVerifySpi {
        String hashAlgorithm() { return "MD5"; }
        byte[] digestInfoPrefix() {
            return new byte[]{0x30, 0x20, 0x30, 0x0C, 0x06, 0x08, 0x2A, (byte) 0x86,
                              0x48, (byte) 0x86, (byte) 0xF7, 0x0D, 0x02, 0x05,
                              0x05, 0x00, 0x04, 0x10};
        }
    }
}
