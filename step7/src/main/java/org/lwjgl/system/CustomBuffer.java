package org.lwjgl.system;
public abstract class CustomBuffer<T extends CustomBuffer<T>> {
    protected int position; protected int limit; protected final int capacity;
    protected CustomBuffer(int capacity){this.capacity=capacity;this.limit=capacity;}
    public T position(int p){position=p;return (T)this;}
    public int position(){return position;}
    public T limit(int l){limit=l;return (T)this;}
    public int limit(){return limit;}
    public int capacity(){return capacity;}
    public int remaining(){return limit-position;}
    public boolean hasRemaining(){return position<limit;}
}
