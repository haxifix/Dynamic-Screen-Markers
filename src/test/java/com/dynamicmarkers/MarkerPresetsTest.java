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

    @Test public void groupEffectsPersistButRuntimeEnableStateDoesNotAndInvalidTargetsAreRejected() throws Exception {
        TestPlugin plugin=new TestPlugin(new HashMap<>());
        MarkerGroup group=plugin.createGroup("Effects");
        ScreenMarker owner=marker(1,"Owner");owner.setGroupId(group.getId());
        TriggerEngine.Rule rule=new TriggerEngine.Rule();TriggerEngine.Effect disable=new TriggerEngine.Effect();
        disable.type=TriggerEngine.EffectType.DISABLE_GROUP;disable.target=group.getId();rule.effects.add(disable);owner.getRules().add(rule);
        plugin.getScreenMarkers().add(new ScreenMarkerOverlay(owner,null));
        plugin.savePreset("Group effects",false);
        plugin.testRule(rule);assertFalse(group.isRuntimeEnabled());assertTrue(group.isEnabled());
        assertFalse(plugin.hasUnsavedPresetChanges());
        java.nio.file.Path file=java.nio.file.Files.createTempFile("groups-",".json");
        try{
            plugin.exportConfiguration(file,true);
            TestPlugin destination=new TestPlugin(new HashMap<>());
            String imported=destination.importConfiguration(file);destination.loadPreset(imported);
            MarkerGroup restored=destination.getMarkerGroups().get(0);
            assertTrue(restored.isRuntimeEnabled());
            TriggerEngine.Effect restoredEffect=destination.find(1).getRules().get(0).effects.get(0);
            assertEquals(TriggerEngine.EffectType.DISABLE_GROUP,restoredEffect.type);assertEquals(restored.getId(),restoredEffect.target);
            destination.testRule(destination.find(1).getRules().get(0));assertFalse(restored.isRuntimeEnabled());
            plugin.loadPreset("Group effects");assertTrue(plugin.getMarkerGroups().get(0).isRuntimeEnabled());
            plugin.find(1).getRules().get(0).effects.get(0).target=1; // A marker ID is not a group ID.
            plugin.exportConfiguration(file,true);
            try{destination.importConfiguration(file);fail("Expected invalid group target rejection");}
            catch(IllegalArgumentException expected){}
        }finally{java.nio.file.Files.deleteIfExists(file);}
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
        seq.start(Collections.singletonList(r),plugin::applyRuntimeEffect);assertEquals(1,seq.pendingCount());
        plugin.loadPreset("One");assertEquals(0,seq.pendingCount());seq.onTick(plugin::applyRuntimeEffect);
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

    @Test public void exportedCurrentWorkspaceImportsAsIndependentPresetAndRestoresEverything() throws Exception {
        java.nio.file.Path dir=java.nio.file.Files.createTempDirectory("dsm-share");
        java.nio.file.Path file=dir.resolve("bank.json");
        try{
            TestPlugin source=new TestPlugin(new HashMap<>());
            MarkerGroup bank=source.createGroup("Bank");bank.setCondition(GroupCondition.BANK);
            ScreenMarker first=marker(1,"Saved first"),second=marker(2,"Second");
            first.setGroupId(bank.getId());first.setAnchorItemId(4151);first.setAnchorItemSlot(5);
            second.setAnchorWidget(123);second.setAnchorChild(4);
            second.setFallbackWidth(30);second.setFallbackHeight(40);second.setVisible(false);
            TriggerEngine.Rule rule=new TriggerEngine.Rule();rule.trigger=TriggerEngine.Trigger.TAB_OPEN;
            TriggerEngine.Effect wait=new TriggerEngine.Effect();wait.type=TriggerEngine.EffectType.WAIT;wait.ticks=3;
            TriggerEngine.Effect show=new TriggerEngine.Effect();show.type=TriggerEngine.EffectType.SHOW;show.target=2;
            rule.effects.add(wait);rule.effects.add(show);first.getRules().add(rule);
            source.getScreenMarkers().add(new ScreenMarkerOverlay(first,null));source.getScreenMarkers().add(new ScreenMarkerOverlay(second,null));
            source.putGeometry("_preferredLocation","-15:25");source.putGeometry("_preferredSize","40x50");
            source.putGeometry("_origin","MANUAL");source.putGeometry("_originX","RIGHT");source.putGeometry("_originY","BOTTOM");
            source.putGeometry("_preferredPosition","TOP_LEFT");
            source.savePreset("Banking",false);
            first.setName("Unsaved edit");first.setRuntimeFill(Color.RED);
            source.exportConfiguration(file,false);
            String exported=java.nio.file.Files.readString(file);
            assertTrue(exported.contains("dynamic-screen-markers"));
            assertTrue(exported.contains("Unsaved edit"));assertFalse(exported.contains("runtimeFill"));
            assertTrue(source.hasUnsavedPresetChanges());
            try{source.exportConfiguration(file,false);fail("Expected file collision");}catch(java.nio.file.FileAlreadyExistsException expected){}
            assertEquals(exported,java.nio.file.Files.readString(file));
            source.exportConfiguration(file,true);

            TestPlugin destination=new TestPlugin(new HashMap<>());
            destination.getScreenMarkers().add(new ScreenMarkerOverlay(marker(1,"Existing"),null));
            destination.putGeometry("_preferredLocation","1:2");
            destination.savePreset("Banking",false);
            String imported=destination.importConfiguration(file);
            assertEquals("Banking (2)",imported);
            assertEquals("Banking",destination.getActivePreset());assertEquals("Existing",destination.find(1).getName());
            assertEquals("1:2",destination.readSetting("runelite","dynamicmarker1_preferredLocation"));
            assertEquals("Banking (3)",destination.importConfiguration(file));
            TestPlugin restarted=new TestPlugin(destination.settings);
            restarted.loadProfile();restarted.loadPresets();
            assertTrue(restarted.getPresetNames().contains(imported));assertEquals("Banking",restarted.getActivePreset());
            restarted.loadPreset(imported);
            assertEquals("Unsaved edit",restarted.find(1).getName());
            assertEquals(Integer.valueOf(4151),restarted.find(1).getAnchorItemId());
            assertEquals(Integer.valueOf(5),restarted.find(1).getAnchorItemSlot());
            assertEquals(new Color(0x55123456,true),restarted.find(1).getRuntimeFill());
            assertEquals(GroupCondition.BANK,restarted.getMarkerGroups().get(0).getCondition());
            assertEquals(Long.valueOf(bank.getId()),restarted.find(1).getGroupId());
            assertEquals(TriggerEngine.Trigger.TAB_OPEN,restarted.find(1).getRules().get(0).trigger);
            assertEquals(3,restarted.find(1).getRules().get(0).effects.get(0).ticks);
            assertEquals(2,restarted.find(1).getRules().get(0).effects.get(1).target);
            assertEquals(Integer.valueOf(123),restarted.find(2).getAnchorWidget());
            assertEquals(4,restarted.find(2).getAnchorChild());
            assertFalse(restarted.find(2).isRuntimeVisible());
            assertEquals("-15:25",restarted.readSetting("runelite","dynamicmarker1_preferredLocation"));
            assertEquals("40x50",restarted.readSetting("runelite","dynamicmarker1_preferredSize"));
            assertEquals("MANUAL",restarted.readSetting("runelite","dynamicmarker1_origin"));
            assertEquals("RIGHT",restarted.readSetting("runelite","dynamicmarker1_originX"));
            assertEquals("BOTTOM",restarted.readSetting("runelite","dynamicmarker1_originY"));
            assertEquals("TOP_LEFT",restarted.readSetting("runelite","dynamicmarker1_preferredPosition"));
            assertFalse(restarted.hasUnsavedPresetChanges());
            restarted.loadPreset("Banking");assertEquals("Existing",restarted.find(1).getName());
        }finally{java.nio.file.Files.deleteIfExists(file);java.nio.file.Files.deleteIfExists(dir);}
    }

    @Test public void invalidImportsDoNotAlterWorkspaceOrPresetStore() throws Exception {
        java.nio.file.Path dir=java.nio.file.Files.createTempDirectory("dsm-invalid");
        java.nio.file.Path file=dir.resolve("bad.json");
        try{
            TestPlugin plugin=new TestPlugin(new HashMap<>());
            ScreenMarker m=marker(1,"Keep");plugin.getScreenMarkers().add(new ScreenMarkerOverlay(m,null));
            plugin.putGeometry("_preferredSize","20x30");plugin.savePreset("Keep",false);plugin.exportConfiguration(file,false);
            String valid=java.nio.file.Files.readString(file);
            String[] invalid={"[]",valid.replace("\"version\": 1","\"version\": 99"),
                valid.replace("dynamicmarker1_preferredSize","unrelatedSetting"),valid.replace("20x30","-20x30"),
                valid.replace("\"id\": 1","\"id\": -1")};
            for(String text:invalid){
                java.nio.file.Files.writeString(file,text);
                try{plugin.importConfiguration(file);fail("Invalid import accepted");}catch(IllegalArgumentException expected){}
                assertEquals(Collections.singletonList("Keep"),plugin.getPresetNames());
                assertSame(m,plugin.find(1));assertEquals("Keep",plugin.getActivePreset());
            }
        }finally{java.nio.file.Files.deleteIfExists(file);java.nio.file.Files.deleteIfExists(dir);}
    }
}
