package org.moboxmc.MoBoxGame.Tab.Integration;

import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;

/**
 * PlaceholderAPI 可选适配器。
 */
public final class PlaceholderApiHook {
    private final Method setPlaceholdersMethod;

    private PlaceholderApiHook(Method setPlaceholdersMethod) {
        this.setPlaceholdersMethod = setPlaceholdersMethod;
    }

    public static PlaceholderApiHook create(Plugin placeholderApi) {
        if (placeholderApi == null) {
            return null;
        }
        try {
            ClassLoader loader = placeholderApi.getClass().getClassLoader();
            Class<?> apiClass = Class.forName("me.clip.placeholderapi.PlaceholderAPI",true,loader);
            Method method = apiClass.getMethod("setPlaceholders",Player.class,String.class);
            return new PlaceholderApiHook(method);
        } catch (Exception ignored) {
            return null;
        }
    }

    public String resolve(Player player,String text) {
        if (text == null || text.indexOf('%') < 0) {
            return text;
        }
        try {
            Object value = setPlaceholdersMethod.invoke(null,player,text);
            return value == null ? text : String.valueOf(value);
        } catch (Exception ignored) {
            return text;
        }
    }
}