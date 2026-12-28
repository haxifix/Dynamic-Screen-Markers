package com.dynamicmarkers;

import java.awt.Color;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class GroupEffectTest {
    private final DynamicMarkersPlugin plugin=new DynamicMarkersPlugin(){
        @Override public void updateConfig(){}
        @Override void removeMarkerOverlay(ScreenMarkerOverlay marker){}
    };
    private ScreenMarker marker(long id,MarkerGroup group,boolean visible){
        ScreenMarker m=new ScreenMarker(id,"Marker "+id,3,Color.GREEN,Color.BLUE,visible,false);
        ScreenMarkerOverlay overlay=new ScreenMarkerOverlay(m,null);plugin.getScreenMarkers().add(overlay);
        if(group!=null)plugin.moveMarkers(Collections.singletonList(m),group.getId());
        return m;
    }
    private TriggerEngine.Effect effect(TriggerEngine.EffectType type,long target){
        TriggerEngine.Effect e=new TriggerEngine.Effect();e.type=type;e.target=target;return e;
    }
    private TriggerEngine.Rule rule(ScreenMarker source,TriggerEngine.Effect... effects){
        TriggerEngine.Rule rule=new TriggerEngine.Rule();rule.effects.addAll(Arrays.asList(effects));source.getRules().add(rule);return rule;
    }
    @Test public void groupEffectsPreserveMarkerVisibilityAndTabGate(){
        MarkerGroup group=plugin.createGroup("Inventory");group.setCondition(GroupCondition.INVENTORY);
        ScreenMarker a=marker(1,group,true),b=marker(2,group,false),source=marker(3,null,true);
        b.setRuntimeFill(Color.RED);
        plugin.applyContext(GroupCondition.INVENTORY);assertTrue(a.isRendered());assertFalse(b.isRendered());
        plugin.testRule(rule(source,effect(TriggerEngine.EffectType.DISABLE_GROUP,group.getId())));
        assertTrue(group.isEnabled());assertFalse(group.isRuntimeEnabled());assertFalse(a.isRendered());assertFalse(b.isRendered());
        assertTrue(a.isRuntimeVisible());assertFalse(b.isRuntimeVisible());assertEquals(Color.RED,b.getRuntimeFill());
        plugin.applyContext(GroupCondition.BANK);
        plugin.testRule(rule(source,effect(TriggerEngine.EffectType.ENABLE_GROUP,group.getId())));
        assertTrue(group.isRuntimeEnabled());assertFalse(a.isRendered());
        plugin.applyContext(GroupCondition.INVENTORY);assertTrue(a.isRendered());assertFalse(b.isRendered());
        group.setEnabled(false);plugin.groupSettingsChanged();
        assertFalse(group.isRuntimeEnabled());assertFalse(a.isRendered());
        plugin.testRule(rule(source,effect(TriggerEngine.EffectType.ENABLE_GROUP,group.getId())));
        assertFalse(group.isEnabled());assertTrue(group.isRuntimeEnabled());assertTrue(a.isRendered());
    }
    @Test public void idleAndActiveRulesCanControlGroupAndDisabledGroupCannotFireTabRules(){
        MarkerGroup group=plugin.createGroup("Inventory");group.setCondition(GroupCondition.INVENTORY);
        ScreenMarker member=marker(1,group,true),source=marker(2,null,true),indicator=marker(3,null,false);
        rule(source,effect(TriggerEngine.EffectType.DISABLE_GROUP,group.getId())).trigger=TriggerEngine.Trigger.PLAYER_IDLE;
        rule(source,effect(TriggerEngine.EffectType.ENABLE_GROUP,group.getId())).trigger=TriggerEngine.Trigger.PLAYER_ACTIVE;
        rule(member,effect(TriggerEngine.EffectType.SHOW,indicator.getId())).trigger=TriggerEngine.Trigger.TAB_CLOSED;
        plugin.applyContext(GroupCondition.INVENTORY);
        plugin.advanceGameTick(PlayerIdleTracker.State.IDLE);
        assertFalse(member.isRendered());
        plugin.applyContext(GroupCondition.BANK);assertFalse(indicator.isRuntimeVisible());
        plugin.advanceGameTick(PlayerIdleTracker.State.ACTIVE);assertTrue(group.isRuntimeEnabled());assertFalse(member.isRendered());
        plugin.applyContext(GroupCondition.INVENTORY);assertTrue(member.isRendered());
        plugin.applyContext(GroupCondition.BANK);assertTrue(indicator.isRuntimeVisible());
    }
    @Test public void selfDisabledGroupSequenceStillResumesAfterWait(){
        MarkerGroup group=plugin.createGroup("Group");
        ScreenMarker owner=marker(1,group,true);
        TriggerEngine.Effect wait=effect(TriggerEngine.EffectType.WAIT,0);wait.ticks=2;
        plugin.testRule(rule(owner,effect(TriggerEngine.EffectType.DISABLE_GROUP,group.getId()),wait,
            effect(TriggerEngine.EffectType.ENABLE_GROUP,group.getId())));
        assertFalse(owner.isRendered());plugin.advanceGameTick(PlayerIdleTracker.State.ACTIVE);assertFalse(owner.isRendered());
        plugin.advanceGameTick(PlayerIdleTracker.State.ACTIVE);assertTrue(owner.isRendered());
    }
    @Test public void deleteGroupRemovesOnlyGroupReferencesAndPendingEffectsSkipMissingGroup(){
        MarkerGroup group=plugin.createGroup("Group");
        ScreenMarker owner=marker(1,group,true),sameId=marker(group.getId(),null,true);
        TriggerEngine.Effect wait=effect(TriggerEngine.EffectType.WAIT,0);wait.ticks=1;
        TriggerEngine.Rule rule=rule(owner,wait,effect(TriggerEngine.EffectType.DISABLE_GROUP,group.getId()),
            effect(TriggerEngine.EffectType.HIDE,sameId.getId()));
        plugin.testRule(rule);plugin.deleteGroup(group);
        assertNull(owner.getGroupId());assertEquals(2,rule.effects.size());
        assertEquals(TriggerEngine.EffectType.HIDE,rule.effects.get(1).type);
        plugin.advanceGameTick(PlayerIdleTracker.State.ACTIVE);assertFalse(sameId.isRuntimeVisible());
        assertTrue(owner.isRendered());
        assertFalse(plugin.applyRuntimeEffect(effect(TriggerEngine.EffectType.ENABLE_GROUP,group.getId())));
    }
    @Test public void deleteMarkerWithSameIdKeepsGroupEffect(){
        MarkerGroup group=plugin.createGroup("Group");
        ScreenMarker owner=marker(1,null,true),sameId=marker(group.getId(),null,true);
        TriggerEngine.Rule rule=rule(owner,effect(TriggerEngine.EffectType.DISABLE_GROUP,group.getId()),effect(TriggerEngine.EffectType.HIDE,sameId.getId()));
        plugin.deleteMarker(plugin.getScreenMarkers().get(1));
        assertEquals(1,rule.effects.size());assertEquals(TriggerEngine.EffectType.DISABLE_GROUP,rule.effects.get(0).type);
        plugin.testRule(rule);assertFalse(group.isRuntimeEnabled());
    }
}
