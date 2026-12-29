package org.lwjgl;
public final class Version {
    private Version(){}
    public static String getVersion(){return "3.2.2-bakecraft-shim";}
    public static void main(String[] a){System.out.println(getVersion());}
}
