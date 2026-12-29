package org.lwjgl.stb;
public class STBTTFontinfo {
    private final long address;
    public STBTTFontinfo() { this.address = 0; }
    public STBTTFontinfo(long address) { this.address = address; }
    public long address() { return address; }
}
