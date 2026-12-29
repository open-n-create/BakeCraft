package org.lwjgl.util.tinyfd;
public final class TinyFileDialogs {
    private TinyFileDialogs() {}
    public static boolean tinyfd_messageBox(CharSequence title, CharSequence message,
            CharSequence dialogType, CharSequence iconType, boolean defaultButton) {
        System.out.println("[tinyfd] " + title + ": " + message);
        return defaultButton;
    }
}
