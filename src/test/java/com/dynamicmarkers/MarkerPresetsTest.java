package com.dynamicmarkers;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonSerializer;
import com.google.gson.JsonDeserializer;
import java.awt.Color;
import java.lang.reflect.Field;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class MarkerPresetsTest {
    private static final String PLUGIN="dynamicscreenmarkers";
    private static final Gson GSON=new GsonBuilder()
        .registerTypeAdapter(Color.class,(JsonSerializer<Color>)(src,t,c)->new JsonPrimitive(src.getRGB()))
        .registerTypeAdapter(Color.class,(JsonDeserializer<Color>)(json,t,c)->new Color(json.getAsInt(),true)).create();
    private static final class TestPlugin extends DynamicMarkersPlugin {
        final Map<String,String> settings;
        final List<ScreenMarkerOverlay> registered=new ArrayList<>();
        boolean failNextRegistration;
        TestPlugin(Map<String,String> settings) throws Exception {
            this.settings=settings;
            Field field=DynamicMarkersPlugin.class.getDeclaredField("gson");
            field.setAccessible(true);field.set(this,GSON);
        }
        @Override String readSetting(String group,String key){return settings.get(group+"."+key);}
        @Override void writeSetting(String group,String key,String value){
            String k=group+"."+key;if(value==null)settings.remove(k);else settings.put(k,value);
        }
        @Override void unregisterMarkerOverlays(){registered.clear();}
        @Override void registerMarkerOverlay(ScreenMarkerOverlay o){
            if(failNextRegistration){failNextRegistration=false;throw new IllegalStateException("Test registration failure");}
            registered.add(o);
        }
        void putGeometry(String suffix,String value){writeSetting("runelite","dynamicmarker1"+suffix,value);}
    }
    private static ScreenMarker marker(long id,String name){
        return new ScreenMarker(id,name,3,Color.GREEN,new Color(0x55123456,true),true,false);
    }

    @Test public void fullConfigurationSwitchRestoresPlacementMembershipRulesAndBaseState() throws Exception {
        Map<String,String> settings=new HashMap<>();
        TestPlugin plugin=new TestPlugin(settings);
        MarkerGroup group=plugin.createGroup("Inventory");group.setCondition(GroupCondition.INVENTORY);
        ScreenMarker a=marker(1,"First"),b=marker(2,"Second");
        a.setGroupId(group.getId());b.setVisible(false);b.setAnchorWidget(12345);b.setAnchorChild(3);
        b.setFallbackX(15);b.setFallbackY(27);b.setFallbackWidth(40);b.setFallbackHeight(32);
        b.setImportedFrom(456L);
        TriggerEngine.Rule rule=new TriggerEngine.Rule();TriggerEngine.Effect wait=new TriggerEngine.Effect();
        wait.type=TriggerEngine.EffectType.WAIT;wait.ticks=3;
        TriggerEngine.Effect show=new TriggerEngine.Effect();show.type=TriggerEngine.EffectType.SHOW;show.target=2;
        rule.effects.add(wait);rule.effects.add(show);a.getRules().add(rule);
        plugin.getScreenMarkers().add(new ScreenMarkerOverlay(a,null));
        plugin.getScreenMarkers().add(new ScreenMarkerOverlay(b,null));
        plugin.putGeometry("_preferredLocation","11:22");plugin.putGeometry("_preferredSize","30x40");
        plugin.putGeometry("_origin","MANUAL");plugin.putGeometry("_originX","RIGHT");plugin.putGeometry("_originY","BOTTOM");
        plugin.savePreset("Inventory",false);
        assertFalse(plugin.hasUnsavedPresetChanges());
        a.setRuntimeVisibility(false);a.setRuntimeFill(Color.RED);
        assertFalse(plugin.hasUnsavedPresetChanges()); // live effect state is not saved
        a.setName("Bank first");group.setCondition(GroupCondition.BANK);
        a.getRules().get(0).effects.get(0).ticks=9;
        plugin.putGeometry("_preferredLocation","88:99");plugin.putGeometry("_originX",null);
        plugin.putGeometry("_originY",null);plugin.putGeometry("_origin",null);
        plugin.putGeometry("_preferredPosition","TOP_LEFT");
        assertTrue(plugin.hasUnsavedPresetChanges());
        plugin.savePreset("Bank",false);
        plugin.loadPreset("Inventory");
        assertEquals("Inventory",plugin.getActivePreset());
        assertEquals(2,plugin.getScreenMarkers().size());assertEquals(2,plugin.registered.size());
        assertNotSame(a,plugin.find(1));
        assertEquals("First",plugin.find(1).getName());assertTrue(plugin.find(1).isRuntimeVisible());
        assertEquals(new Color(0x55123456,true),plugin.find(1).getRuntimeFill());
        assertEquals(GroupCondition.INVENTORY,plugin.getMarkerGroups().get(0).getCondition());
        assertEquals(Long.valueOf(group.getId()),plugin.find(1).getGroupId());
        assertEquals(3,plugin.find(1).getRules().get(0).effects.get(0).ticks);
        assertEquals(2,plugin.find(1).getRules().get(0).effects.get(1).target);
        assertEquals(Integer.valueOf(12345),plugin.find(2).getAnchorWidget());
        assertEquals(3,plugin.find(2).getAnchorChild());assertEquals(40,plugin.find(2).getFallbackWidth());
        assertEquals(Long.valueOf(456),plugin.find(2).getImportedFrom());
        assertEquals("11:22",plugin.readSetting("runelite","dynamicmarker1_preferredLocation"));
        assertEquals("RIGHT",plugin.readSetting("runelite","dynamicmarker1_originX"));
        assertNull(plugin.readSetting("runelite","dynamicmarker1_preferredPosition"));
        assertFalse(plugin.hasUnsavedPresetChanges());
        plugin.loadPreset("Bank");
        assertEquals("Bank first",plugin.find(1).getName());
        assertEquals(GroupCondition.BANK,plugin.getMarkerGroups().get(0).getCondition());
        assertEquals(9,plugin.find(1).getRules().get(0).effects.get(0).ticks);
        assertEquals("88:99",plugin.readSetting("runelite","dynamicmarker1_preferredLocation"));
        assertEquals("TOP_LEFT",plugin.readSetting("runelite","dynamicmarker1_preferredPosition"));
        assertNull(plugin.readSetting("runelite","dynamicmarker1_originX"));
        assertFalse(plugin.hasUnsavedPresetChanges());

        // The editable workspace and selected preset survive a client restart.
        TestPlugin restarted=new TestPlugin(settings);
        restarted.loadProfile();restarted.loadPresets();
        assertEquals("Bank",restarted.getActivePreset());
        assertEquals(Arrays.asList("Inventory","Bank"),restarted.getPresetNames());
        assertEquals("Bank first",restarted.find(1).getName());
        assertFalse(restarted.hasUnsavedPresetChanges());
        restarted.loadPreset("Inventory");
        assertEquals("First",restarted.find(1).getName());
        assertEquals("11:22",restarted.readSetting("runelite","dynamicmarker1_preferredLocation"));
    }

    @Test public void newAndDeleteKeepSavedSnapshotsIndependent() throws Exception {
        TestPlugin plugin=new TestPlugin(new HashMap<>());
        ScreenMarker m=marker(1,"One");plugin.getScreenMarkers().add(new ScreenMarkerOverlay(m,null));
        plugin.putGeometry("_preferredSize","20x20");
        plugin.savePreset("One",false);
        m.setName("Changed");
        try {plugin.savePreset("One",false);fail("Expected duplicate rejection");}catch(IllegalArgumentException expected){}
        assertTrue(plugin.hasUnsavedPresetChanges());
        plugin.loadPreset(null);
        assertNull(plugin.getActivePreset());assertTrue(plugin.getScreenMarkers().isEmpty());
        assertTrue(plugin.getMarkerGroups().isEmpty());assertFalse(plugin.hasUnsavedPresetChanges());
        assertEquals(Collections.singletonList("One"),plugin.getPresetNames());
        plugin.savePreset("Empty",false);
        plugin.loadPreset("One");assertEquals("One",plugin.find(1).getName());
        plugin.deletePreset("One");
        assertNull(plugin.getActivePreset());assertEquals("One",plugin.find(1).getName());
        assertEquals(Collections.singletonList("Empty"),plugin.getPresetNames());
        assertTrue(plugin.hasUnsavedPresetChanges());
    }

    @Test public void switchCancelsPendingEffectsEvenWhenNewPresetReusesIds() throws Exception {
        TestPlugin plugin=new TestPlugin(new HashMap<>());
        ScreenMarker m=marker(1,"One");plugin.getScreenMarkers().add(new ScreenMarkerOverlay(m,null));
        plugin.savePreset("One",false);m.setName("Two");plugin.savePreset("Two",false);
        Field f=DynamicMarkersPlugin.class.getDeclaredField("sequencer");
        f.setAccessible(true);EffectSequencer seq=(EffectSequencer)f.get(plugin);
        TriggerEngine.Rule r=new TriggerEngine.Rule();
        TriggerEngine.Effect w=new TriggerEngine.Effect();w.type=TriggerEngine.EffectType.WAIT;w.ticks=1;r.effects.add(w);
        TriggerEngine.Effect hide=new TriggerEngine.Effect();hide.type=TriggerEngine.EffectType.HIDE;hide.target=1;r.effects.add(hide);
        seq.start(Collections.singletonList(r),plugin::find);assertEquals(1,seq.pendingCount());
        plugin.loadPreset("One");assertEquals(0,seq.pendingCount());seq.onTick(plugin::find);
        assertTrue(plugin.find(1).isRuntimeVisible());
    }

    @Test public void badPresetAndFailedSwitchLeaveCurrentConfigurationIntact() throws Exception {
        TestPlugin plugin=new TestPlugin(new HashMap<>());
        ScreenMarker m=marker(1,"One");plugin.getScreenMarkers().add(new ScreenMarkerOverlay(m,null));
        plugin.putGeometry("_preferredLocation","10:20");plugin.savePreset("One",false);
        m.setName("Two");plugin.putGeometry("_preferredLocation","50:60");plugin.savePreset("Two",false);
        plugin.failNextRegistration=true;
        try{plugin.loadPreset("One");fail("Expected registration failure");}catch(IllegalStateException expected){}
        assertEquals("Two",plugin.getActivePreset());assertEquals("Two",plugin.find(1).getName());
        assertEquals("50:60",plugin.readSetting("runelite","dynamicmarker1_preferredLocation"));
        assertFalse(plugin.hasUnsavedPresetChanges());
        // Corrupt preset JSON is never overwritten; current workspace is untouched.
        plugin.writeSetting(PLUGIN,"presetsV1","{broken");
        plugin.loadPresets();assertNotNull(plugin.getPresetError());assertFalse(plugin.canManagePresets());
        try{plugin.savePreset("New",false);fail("Expected preset protection");}catch(IllegalStateException expected){}
        assertEquals("{broken",plugin.readSetting(PLUGIN,"presetsV1"));assertEquals("Two",plugin.find(1).getName());
    }

    @Test public void presetControlsAreBlockedDuringMarkerDrawing() throws Exception {
        TestPlugin plugin=new TestPlugin(new HashMap<>());
        assertTrue(plugin.beginMarkerCreation(null));assertFalse(plugin.canManagePresets());
        try{plugin.loadPreset(null);fail("Expected creation guard");}catch(IllegalStateException expected){}
        plugin.finishCreation(true);assertTrue(plugin.canManagePresets());
    }
}
