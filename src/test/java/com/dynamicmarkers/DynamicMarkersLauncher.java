package com.dynamicmarkers;
import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;
public final class DynamicMarkersLauncher {
    public static void main(String[] args) throws Exception {
        ExternalPluginManager.loadBuiltin(DynamicMarkersPlugin.class);
        RuneLite.main(args);
    }
}
