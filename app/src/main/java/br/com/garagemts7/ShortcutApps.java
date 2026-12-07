package br.com.garagemts7;

import java.text.Normalizer;
import java.util.Locale;

final class ShortcutApps {
    static final String MUSIC = "music_v3";
    static final String PHONE = "phone_v3";

    static boolean isNavigation(String packageName, String label) {
        String name = normalize(label);
        return packageName.equals("com.google.android.apps.maps") || packageName.equals("com.waze")
                || packageName.equals("com.here.app.maps") || packageName.equals("com.tomtom.gplay.navapp")
                || name.equals("maps") || name.equals("mapas") || name.equals("waze")
                || name.startsWith("google maps") || name.startsWith("mapas google");
    }

    static boolean isMusic(String packageName, String label, boolean declaresMusic) {
        String name = normalize(label);
        return !isNavigation(packageName, label) && (declaresMusic
                || packageName.equals("com.spotify.music") || packageName.equals("com.google.android.apps.youtube.music")
                || packageName.equals("org.videolan.vlc") || name.contains("musica") || name.contains("music")
                || name.startsWith("radio") || name.equals("deezer") || name.equals("vlc"));
    }

    static boolean isPhoneConnection(String label) {
        String name = normalize(label).replaceAll("[^a-z0-9]", "");
        return name.contains("carplay") || name.equals("androidauto")
                || name.startsWith("zlink") || name.startsWith("tlink")
                || name.startsWith("autokit") || name.startsWith("phonelink")
                || name.startsWith("carletter") || name.startsWith("easyconnection")
                || name.startsWith("speedplay") || name.startsWith("carbitlink")
                || name.startsWith("iwaylink") || name.startsWith("mirrorlink")
                || name.startsWith("espelhamento");
    }

    private static String normalize(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT).trim();
    }
}
