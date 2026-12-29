package bakecraft.shim;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.Provider;

/**
 * Pure-Java MessageDigest replacements. The MobiVM runtime registers its
 * security providers by class name (OpenSSL/BouncyCastle), so AOT
 * tree-shaking strips them and MessageDigest.getInstance("SHA-256")
 * throws NoSuchAlgorithmException on device (Step 3 XR screenshot).
 * Build-time rewriting points every MessageDigest.getInstance call at
 * here instead; SHA-256/SHA-1/MD5 are implemented directly, anything
 * else falls through to the platform.
 */
public final class Digests {
    private Digests() {}

    public static MessageDigest getInstance(String algorithm)
            throws NoSuchAlgorithmException {
        String a = algorithm == null ? "" : algorithm.replace("-", "")
                .replace("_", "").toUpperCase();
        if (a.equals("SHA256")) return new Sha256();
        if (a.equals("SHA1") || a.equals("SHA")) return new Sha1();
        if (a.equals("MD5")) return new Md5();
        return MessageDigest.getInstance(algorithm);
    }

    public static MessageDigest getInstance(String algorithm, String provider)
            throws NoSuchAlgorithmException {
        return getInstance(algorithm);
    }

    public static MessageDigest getInstance(String algorithm, Provider provider)
            throws NoSuchAlgorithmException {
        return getInstance(algorithm);
    }

    private abstract static class Base extends MessageDigest {
        final byte[] block = new byte[64];
        int blockLen;
        long total;
        Base(String name) { super(name); }
        abstract void compress(byte[] b, int off);
        abstract byte[] finish(long bitLen);
        abstract void resetState();
        public void engineUpdate(byte input) {
            block[blockLen++] = input; total++;
            if (blockLen == 64) { compress(block, 0); blockLen = 0; }
        }
        public void engineUpdate(byte[] input, int offset, int len) {
            total += len;
            while (len > 0) {
                int take = Math.min(len, 64 - blockLen);
                System.arraycopy(input, offset, block, blockLen, take);
                blockLen += take; offset += take; len -= take;
                if (blockLen == 64) { compress(block, 0); blockLen = 0; }
            }
        }
        public byte[] engineDigest() {
            long bitLen = total * 8;
            engineUpdate((byte) 0x80);
            while (blockLen != 56) engineUpdate((byte) 0);
            // append length manually (total already polluted by padding)
            for (int i = 7; i >= 0; i--) block[blockLen++] = (byte) (bitLen >>> (i * 8));
            compress(block, 0);
            byte[] out = finish(bitLen);
            engineReset();
            return out;
        }
        public void engineReset() { blockLen = 0; total = 0; resetState(); }
    }

    private static int rotr(int x, int n) { return (x >>> n) | (x << (32 - n)); }
    private static int rotl(int x, int n) { return (x << n) | (x >>> (32 - n)); }

    private static final class Sha256 extends Base {
        private static final int[] K = {
            0x428a2f98,0x71374491,0xb5c0fbcf,0xe9b5dba5,0x3956c25b,0x59f111f1,0x923f82a4,0xab1c5ed5,
            0xd807aa98,0x12835b01,0x243185be,0x550c7dc3,0x72be5d74,0x80deb1fe,0x9bdc06a7,0xc19bf174,
            0xe49b69c1,0xefbe4786,0x0fc19dc6,0x240ca1cc,0x2de92c6f,0x4a7484aa,0x5cb0a9dc,0x76f988da,
            0x983e5152,0xa831c66d,0xb00327c8,0xbf597fc7,0xc6e00bf3,0xd5a79147,0x06ca6351,0x14292967,
            0x27b70a85,0x2e1b2138,0x4d2c6dfc,0x53380d13,0x650a7354,0x766a0abb,0x81c2c92e,0x92722c85,
            0xa2bfe8a1,0xa81a664b,0xc24b8b70,0xc76c51a3,0xd192e819,0xd6990624,0xf40e3585,0x106aa070,
            0x19a4c116,0x1e376c08,0x2748774c,0x34b0bcb5,0x391c0cb3,0x4ed8aa4a,0x5b9cca4f,0x682e6ff3,
            0x748f82ee,0x78a5636f,0x84c87814,0x8cc70208,0x90befffa,0xa4506ceb,0xbef9a3f7,0xc67178f2};
        private final int[] h = new int[8];
        private final int[] w = new int[64];
        Sha256() { super("SHA-256"); resetState(); }
        void resetState() {
            h[0]=0x6a09e667; h[1]=0xbb67ae85; h[2]=0x3c6ef372; h[3]=0xa54ff53a;
            h[4]=0x510e527f; h[5]=0x9b05688c; h[6]=0x1f83d9ab; h[7]=0x5be0cd19;
        }
        void compress(byte[] b, int off) {
            for (int i = 0; i < 16; i++)
                w[i] = ((b[off+i*4]&0xff)<<24)|((b[off+i*4+1]&0xff)<<16)
                     | ((b[off+i*4+2]&0xff)<<8)|(b[off+i*4+3]&0xff);
            for (int i = 16; i < 64; i++) {
                int s0 = rotr(w[i-15],7) ^ rotr(w[i-15],18) ^ (w[i-15]>>>3);
                int s1 = rotr(w[i-2],17) ^ rotr(w[i-2],19) ^ (w[i-2]>>>10);
                w[i] = w[i-16] + s0 + w[i-7] + s1;
            }
            int a=h[0],bb=h[1],c=h[2],d=h[3],e=h[4],f=h[5],g=h[6],hh=h[7];
            for (int i = 0; i < 64; i++) {
                int s1 = rotr(e,6) ^ rotr(e,11) ^ rotr(e,25);
                int ch = (e & f) ^ (~e & g);
                int t1 = hh + s1 + ch + K[i] + w[i];
                int s0 = rotr(a,2) ^ rotr(a,13) ^ rotr(a,22);
                int maj = (a & bb) ^ (a & c) ^ (bb & c);
                int t2 = s0 + maj;
                hh=g; g=f; f=e; e=d+t1; d=c; c=bb; bb=a; a=t1+t2;
            }
            h[0]+=a; h[1]+=bb; h[2]+=c; h[3]+=d; h[4]+=e; h[5]+=f; h[6]+=g; h[7]+=hh;
        }
        byte[] finish(long bitLen) {
            byte[] out = new byte[32];
            for (int i = 0; i < 8; i++)
                for (int j = 0; j < 4; j++) out[i*4+j] = (byte) (h[i] >>> (24 - j*8));
            return out;
        }
    }

    private static final class Sha1 extends Base {
        private final int[] h = new int[5];
        private final int[] w = new int[80];
        Sha1() { super("SHA-1"); resetState(); }
        void resetState() {
            h[0]=0x67452301; h[1]=0xefcdab89; h[2]=0x98badcfe;
            h[3]=0x10325476; h[4]=0xc3d2e1f0;
        }
        void compress(byte[] b, int off) {
            for (int i = 0; i < 16; i++)
                w[i] = ((b[off+i*4]&0xff)<<24)|((b[off+i*4+1]&0xff)<<16)
                     | ((b[off+i*4+2]&0xff)<<8)|(b[off+i*4+3]&0xff);
            for (int i = 16; i < 80; i++) w[i] = rotl(w[i-3]^w[i-8]^w[i-14]^w[i-16], 1);
            int a=h[0],bb=h[1],c=h[2],d=h[3],e=h[4];
            for (int i = 0; i < 80; i++) {
                int f,k;
                if (i < 20)      { f = (bb & c) | (~bb & d);          k = 0x5a827999; }
                else if (i < 40) { f = bb ^ c ^ d;                    k = 0x6ed9eba1; }
                else if (i < 60) { f = (bb&c)|(bb&d)|(c&d);           k = 0x8f1bbcdc; }
                else             { f = bb ^ c ^ d;                    k = 0xca62c1d6; }
                int t = rotl(a,5) + f + e + k + w[i];
                e=d; d=c; c=rotl(bb,30); bb=a; a=t;
            }
            h[0]+=a; h[1]+=bb; h[2]+=c; h[3]+=d; h[4]+=e;
        }
        byte[] finish(long bitLen) {
            byte[] out = new byte[20];
            for (int i = 0; i < 5; i++)
                for (int j = 0; j < 4; j++) out[i*4+j] = (byte) (h[i] >>> (24 - j*8));
            return out;
        }
    }

    private static final class Md5 extends Base {
        private static final int[] S = {
            7,12,17,22,7,12,17,22,7,12,17,22,7,12,17,22,
            5,9,14,20,5,9,14,20,5,9,14,20,5,9,14,20,
            4,11,16,23,4,11,16,23,4,11,16,23,4,11,16,23,
            6,10,15,21,6,10,15,21,6,10,15,21,6,10,15,21};
        private static final int[] K = new int[64];
        static {
            for (int i = 0; i < 64; i++)
                K[i] = (int) (long) (Math.abs(Math.sin(i + 1)) * 4294967296.0);
        }
        private int a0,b0,c0,d0;
        Md5() { super("MD5"); resetState(); }
        void resetState() {
            a0=0x67452301; b0=0xefcdab89; c0=0x98badcfe; d0=0x10325476;
        }
        void compress(byte[] b, int off) {
            int[] m = new int[16];
            for (int i = 0; i < 16; i++)
                m[i] = (b[off+i*4]&0xff)|((b[off+i*4+1]&0xff)<<8)
                     | ((b[off+i*4+2]&0xff)<<16)|((b[off+i*4+3]&0xff)<<24);
            int a=a0,bb=b0,c=c0,d=d0;
            for (int i = 0; i < 64; i++) {
                int f,g;
                if (i < 16)      { f = (bb & c) | (~bb & d); g = i; }
                else if (i < 32) { f = (d & bb) | (~d & c);  g = (5*i + 1) % 16; }
                else if (i < 48) { f = bb ^ c ^ d;           g = (3*i + 5) % 16; }
                else             { f = c ^ (bb | ~d);        g = (7*i) % 16; }
                f = f + a + K[i] + m[g];
                a=d; d=c; c=bb;
                bb = bb + rotl(f, S[i]);
            }
            a0+=a; b0+=bb; c0+=c; d0+=d;
        }
        byte[] finish(long bitLen) {
            // MD5 length field is little-endian; Base appended big-endian,
            // but finish() runs after that final compress, so the length
            // bytes were already consumed wrong for MD5. Handled by
            // overriding engineDigest below instead.
            throw new IllegalStateException("unreachable");
        }
        public byte[] engineDigest() {
            long bitLen = total * 8;
            engineUpdate((byte) 0x80);
            while (blockLen != 56) engineUpdate((byte) 0);
            for (int i = 0; i < 8; i++) block[blockLen++] = (byte) (bitLen >>> (i * 8));
            compress(block, 0);
            byte[] out = new byte[16];
            int[] hs = {a0,b0,c0,d0};
            for (int i = 0; i < 4; i++)
                for (int j = 0; j < 4; j++) out[i*4+j] = (byte) (hs[i] >>> (j*8));
            engineReset();
            return out;
        }
    }
}
