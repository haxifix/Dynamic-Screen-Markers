package com.dynamicmarkers;

import com.google.gson.Gson;
import java.awt.Color;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class TabTriggerTest {
    private DynamicMarkersPlugin plugin=new DynamicMarkersPlugin(){@Override public void updateConfig(){}};
    private ScreenMarker marker(long id,MarkerGroup group,boolean visible){
        ScreenMarker m=new ScreenMarker(id,"Marker "+id,3,Color.GREEN,Color.BLUE,visible,false);
        if(group!=null)m.setGroupId(group.getId());
        plugin.getScreenMarkers().add(new ScreenMarkerOverlay(m,null));return m;
    }
    private MarkerGroup group(String name,GroupCondition condition){
        MarkerGroup g=plugin.createGroup(name);g.setCondition(condition);return g;
    }
    private TriggerEngine.Rule rule(ScreenMarker owner,TriggerEngine.Trigger type,TriggerEngine.EffectType effect,long target){
        TriggerEngine.Rule r=new TriggerEngine.Rule();r.trigger=type;
        TriggerEngine.Effect e=new TriggerEngine.Effect();e.type=effect;e.target=target;r.effects.add(e);
        owner.getRules().add(r);return r;
    }
    @Test public void hiddenOwnerFiresOnceOnEachActualOpenAndClose(){
        MarkerGroup inventory=group("Inventory",GroupCondition.INVENTORY);
        ScreenMarker owner=marker(1,inventory,false),target=marker(2,null,false);
        rule(owner,TriggerEngine.Trigger.TAB_OPEN,TriggerEngine.EffectType.TOGGLE,2);
        rule(owner,TriggerEngine.Trigger.TAB_CLOSED,TriggerEngine.EffectType.TOGGLE,2);
        plugin.applyContext(null);assertFalse(target.isRuntimeVisible());
        plugin.applyContext(GroupCondition.INVENTORY);assertTrue(target.isRuntimeVisible());
        assertFalse(owner.isRuntimeVisible());
        plugin.applyContext(GroupCondition.INVENTORY);assertTrue(target.isRuntimeVisible());
        plugin.applyContext(GroupCondition.MAGIC);assertFalse(target.isRuntimeVisible());
        assertFalse(owner.isGroupActive());
        plugin.applyContext(GroupCondition.MAGIC);assertFalse(target.isRuntimeVisible());
        plugin.applyContext(GroupCondition.INVENTORY);assertTrue(target.isRuntimeVisible());
        plugin.applyContext(GroupCondition.BANK);assertFalse(target.isRuntimeVisible());
    }
    @Test public void departingContextRunsBeforeArrivingContextAndBankIsSupported(){
        MarkerGroup inv=group("Inventory",GroupCondition.INVENTORY),bank=group("Bank",GroupCondition.BANK);
        ScreenMarker inventory=marker(1,inv,true),bankMarker=marker(2,bank,true),target=marker(3,null,false);
        rule(inventory,TriggerEngine.Trigger.TAB_CLOSED,TriggerEngine.EffectType.HIDE,3);
        rule(bankMarker,TriggerEngine.Trigger.TAB_OPEN,TriggerEngine.EffectType.SHOW,3);
        rule(bankMarker,TriggerEngine.Trigger.TAB_CLOSED,TriggerEngine.EffectType.HIDE,3);
        plugin.applyContext(GroupCondition.INVENTORY);
        plugin.applyContext(GroupCondition.BANK);assertTrue(target.isRuntimeVisible());
        plugin.applyContext(GroupCondition.INVENTORY);assertFalse(target.isRuntimeVisible());
    }
    @Test public void disabledGroupsAndRulesAndUngroupedOrAlwaysNeverFire(){
        MarkerGroup inv=group("Inventory",GroupCondition.INVENTORY),always=group("Always",GroupCondition.ALWAYS);
        ScreenMarker owner=marker(1,inv,true),target=marker(2,null,false);
        TriggerEngine.Rule open=rule(owner,TriggerEngine.Trigger.TAB_OPEN,TriggerEngine.EffectType.SHOW,2);
        rule(owner,TriggerEngine.Trigger.TAB_CLOSED,TriggerEngine.EffectType.SHOW,2);
        rule(marker(3,null,true),TriggerEngine.Trigger.TAB_OPEN,TriggerEngine.EffectType.SHOW,2);
        rule(marker(4,always,true),TriggerEngine.Trigger.TAB_CLOSED,TriggerEngine.EffectType.SHOW,2);
        plugin.applyContext(null);
        inv.setEnabled(false);plugin.groupSettingsChanged();
        plugin.applyContext(GroupCondition.INVENTORY);plugin.applyContext(null);assertFalse(target.isRuntimeVisible());
        inv.setEnabled(true);plugin.groupSettingsChanged();open.enabled=false;
        plugin.applyContext(GroupCondition.INVENTORY);assertFalse(target.isRuntimeVisible());
        plugin.moveMarkers(Collections.singletonList(owner),null);
        assertFalse(plugin.canUseTabTriggers(owner));
        plugin.applyContext(null);assertFalse(target.isRuntimeVisible());
        plugin.testRule(open);assertFalse(target.isRuntimeVisible());
        plugin.moveMarkers(Collections.singletonList(owner),always.getId());
        assertFalse(plugin.canUseTabTriggers(owner));
        open.enabled=true;
        plugin.applyContext(GroupCondition.INVENTORY);assertFalse(target.isRuntimeVisible());
        assertEquals(2,owner.getRules().size());
        inv.setCondition(GroupCondition.MAGIC);
        plugin.moveMarkers(Collections.singletonList(owner),inv.getId());
        assertTrue(plugin.canUseTabTriggers(owner));
        plugin.applyContext(GroupCondition.MAGIC);assertTrue(target.isRuntimeVisible());
    }
    @Test public void initialBaselineAndLogoutNeverSynthesizeTabEvents(){
        MarkerGroup inv=group("Inventory",GroupCondition.INVENTORY);
        ScreenMarker owner=marker(1,inv,true),target=marker(2,null,false);
        rule(owner,TriggerEngine.Trigger.TAB_OPEN,TriggerEngine.EffectType.SHOW,2);
        rule(owner,TriggerEngine.Trigger.TAB_CLOSED,TriggerEngine.EffectType.SHOW,2);
        plugin.applyContext(GroupCondition.INVENTORY);assertFalse(target.isRuntimeVisible());
        plugin.clearObservedContext();assertFalse(target.isRuntimeVisible());
        plugin.applyContext(GroupCondition.INVENTORY);assertFalse(target.isRuntimeVisible());
        plugin.applyContext(null);assertTrue(target.isRuntimeVisible());
    }
    @Test public void removedOptionsAreMigratedFromActiveWorkspaceAndSavedPresets(){
        Gson gson=new com.google.gson.GsonBuilder().registerTypeAdapter(Color.class,(com.google.gson.JsonDeserializer<Color>)(json,type,context)->Color.GREEN).create();
        String json="[{\"id\":1,\"name\":\"LOGIN\",\"rules\":[{\"trigger\":\"LOGIN\",\"effects\":[{\"type\":\"SHOW\",\"target\":1}]},"
            +"{\"trigger\":\"CLICK\",\"effects\":[{\"type\":\"HIDE\",\"target\":1},{\"type\":\"RESET\",\"target\":1},{\"type\":\"WAIT\",\"ticks\":3}]},"
            +"{\"trigger\":\"TAB_OPEN\",\"effects\":[{\"type\":\"SHOW\",\"target\":1}]}]}]";
        List<ScreenMarker> markers=DynamicMarkersPlugin.readMarkers(gson,json);
        assertEquals("LOGIN",markers.get(0).getName());
        assertEquals(2,markers.get(0).getRules().size());
        assertEquals(2,markers.get(0).getRules().get(0).effects.size());
        assertEquals(TriggerEngine.EffectType.WAIT,markers.get(0).getRules().get(0).effects.get(1).type);
        MarkerPresets presets=new MarkerPresets();
        presets.save("Old",new MarkerPresets.Snapshot("[]",json,Collections.emptyMap()));
        MarkerPresets restored=MarkerPresets.read(gson,gson.toJson(presets));
        assertEquals(2,restored.get("Old").markers(gson).get(0).getRules().size());
        assertEquals(TriggerEngine.Trigger.TAB_OPEN,restored.get("Old").markers(gson).get(0).getRules().get(1).trigger);
        assertEquals(4,TriggerEngine.Trigger.options(false).length);
        assertEquals(6,TriggerEngine.Trigger.options(true).length);
        assertEquals(8,TriggerEngine.EffectType.values().length);
        assertFalse(gson.toJson(restored).contains("\\\"RESET\\\""));
    }
}
