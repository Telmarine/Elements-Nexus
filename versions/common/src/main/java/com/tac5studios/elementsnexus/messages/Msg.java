package com.tac5studios.elementsnexus.messages;

/**
 * Player-facing text. Every line can be changed in messages.toml under its key;
 * servers whose file doesn't have a key get the default written here.
 * Placeholders are given as name/value pairs: Msg.get("homes.deleted", "&aHome {home} deleted.", "home", name).
 */
public final class Msg {

    private Msg() {}

    public static String get(String key, String def, Object... pairs) {
        String s = Messages.raw(key, def);
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            s = s.replace("{" + pairs[i] + "}", String.valueOf(pairs[i + 1]));
        }
        return s;
    }
}
