package org.lwjgl;
import org.lwjgl.system.CustomBuffer;
public class PointerBuffer extends CustomBuffer<PointerBuffer> {
    private final long[] data;
    public PointerBuffer(int capacity){super(capacity);data=new long[capacity];}
    public long get(){return data[position++];}
    public long get(int i){return data[i];}
    public PointerBuffer put(long v){data[position++]=v;return this;}
    public PointerBuffer put(int i,long v){data[i]=v;return this;}
}
