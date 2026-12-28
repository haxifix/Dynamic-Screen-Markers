package com.dynamicmarkers;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonSerializer;
import java.awt.Color;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import net.runelite.api.Player;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.dynamicmarkers.PlayerIdleTracker.State.*;

public class PlayerIdleTest {
    private static class Avatar {
        int x=448,worldX=3203,animation=-1,pose=808,idlePose=808;
        boolean interacting;
        final Player player=(Player)Proxy.newProxyInstance(Player.class.getClassLoader(),new Class<?>[]{Player.class},(p,m,a)->{
            switch(m.getName()){
                case "getLocalLocation":return new LocalPoint(x,448,-1);
                case "getWorldLocation":return new WorldPoint(worldX,3203,0);
                case "getAnimation":return animation;
                case "getPoseAnimation":return pose;
                case "getIdlePoseAnimation":return idlePose;
                case "isInteracting":return interacting;
                default:return null;
            }
        });
    }

    @Test public void activityBetweenTicksResetsIdleAndMissingPlayerNeverCounts(){
        Avatar a=new Avatar();PlayerIdleTracker tracker=new PlayerIdleTracker();
        assertEquals(UNKNOWN,tracker.onGameTick(a.player)); // Establish a baseline.
        assertEquals(IDLE,tracker.onGameTick(a.player));
        a.x++;tracker.observe(a.player);
        assertEquals(ACTIVE,tracker.onGameTick(a.player));assertEquals(IDLE,tracker.onGameTick(a.player));
        a.animation=123;tracker.observe(a.player);a.animation=-1;
        assertEquals(ACTIVE,tracker.onGameTick(a.player));assertEquals(IDLE,tracker.onGameTick(a.player));
        a.pose=819;assertEquals(ACTIVE,tracker.onGameTick(a.player));
        a.pose=808;assertEquals(IDLE,tracker.onGameTick(a.player));
        a.interacting=true;assertEquals(ACTIVE,tracker.onGameTick(a.player));
        a.interacting=false;assertEquals(IDLE,tracker.onGameTick(a.player));
        a.worldX++;assertEquals(ACTIVE,tracker.onGameTick(a.player));
        assertEquals(UNKNOWN,tracker.onGameTick(null));assertEquals(UNKNOWN,tracker.onGameTick(null));
        assertEquals(UNKNOWN,tracker.onGameTick(a.player));assertEquals(IDLE,tracker.onGameTick(a.player));
        tracker.clear();assertEquals(UNKNOWN,tracker.onGameTick(a.player));
    }

    private final DynamicMarkersPlugin plugin=new DynamicMarkersPlugin(){@Override public void updateConfig(){}};
    private ScreenMarker marker(long id,boolean visible){
        ScreenMarker m=new ScreenMarker(id,"Marker "+id,3,Color.GREEN,Color.BLUE,visible,false);
        plugin.getScreenMarkers().add(new ScreenMarkerOverlay(m,null));return m;
    }
    private TriggerEngine.Rule rule(ScreenMarker owner,int ticks,ScreenMarker target,TriggerEngine.EffectType type){
        TriggerEngine.Rule r=new TriggerEngine.Rule();r.trigger=TriggerEngine.Trigger.PLAYER_IDLE;r.idleTicks=ticks;
        TriggerEngine.Effect e=new TriggerEngine.Effect();e.type=type;e.target=target.getId();r.effects.add(e);
        owner.getRules().add(r);return r;
    }
    @Test public void independentThresholdsFireOnceAndRearmAfterActivityEvenWhenSourceHidden(){
        ScreenMarker owner=marker(1,false),a=marker(2,false),b=marker(3,false);
        rule(owner,2,a,TriggerEngine.EffectType.TOGGLE);
        rule(owner,3,b,TriggerEngine.EffectType.TOGGLE);
        plugin.advanceGameTick(IDLE);assertFalse(a.isRuntimeVisible());assertFalse(b.isRuntimeVisible());
        plugin.advanceGameTick(IDLE);assertTrue(a.isRuntimeVisible());assertFalse(b.isRuntimeVisible());
        plugin.advanceGameTick(IDLE);assertTrue(b.isRuntimeVisible());
        plugin.advanceGameTick(IDLE);assertTrue(a.isRuntimeVisible());assertTrue(b.isRuntimeVisible());
        plugin.advanceGameTick(ACTIVE);
        plugin.advanceGameTick(IDLE);assertTrue(a.isRuntimeVisible());assertTrue(b.isRuntimeVisible());
        plugin.advanceGameTick(IDLE);assertFalse(a.isRuntimeVisible());assertTrue(b.isRuntimeVisible());
        plugin.advanceGameTick(IDLE);assertFalse(b.isRuntimeVisible());
    }
    @Test public void contextGateDisableAndThresholdEditRestartCounting(){
        ScreenMarker owner=marker(1,false),target=marker(2,false);
        MarkerGroup group=plugin.createGroup("Inventory");group.setCondition(GroupCondition.INVENTORY);
        plugin.moveMarkers(Collections.singletonList(owner),group.getId());
        TriggerEngine.Rule r=rule(owner,2,target,TriggerEngine.EffectType.TOGGLE);
        plugin.applyContext(GroupCondition.INVENTORY);plugin.advanceGameTick(IDLE);
        plugin.applyContext(GroupCondition.BANK);plugin.advanceGameTick(IDLE);
        plugin.applyContext(GroupCondition.INVENTORY);plugin.advanceGameTick(IDLE);assertFalse(target.isRuntimeVisible());
        r.enabled=false;plugin.cancelRule(r);
        r.enabled=true;plugin.advanceGameTick(IDLE);assertFalse(target.isRuntimeVisible());
        r.idleTicks=3;plugin.resetIdleRule(r);
        plugin.advanceGameTick(IDLE);plugin.advanceGameTick(IDLE);assertFalse(target.isRuntimeVisible());
        plugin.advanceGameTick(IDLE);assertTrue(target.isRuntimeVisible());
        plugin.advanceGameTick(IDLE);assertTrue(target.isRuntimeVisible());
    }
    @Test public void idleRuleWaitUsesSubsequentTicksAndContinuesOnActivity(){
        ScreenMarker owner=marker(1,true),target=marker(2,false);
        TriggerEngine.Rule r=rule(owner,1,target,TriggerEngine.EffectType.SHOW);
        TriggerEngine.Effect wait=new TriggerEngine.Effect();wait.type=TriggerEngine.EffectType.WAIT;wait.ticks=2;r.effects.add(0,wait);
        plugin.advanceGameTick(IDLE);assertFalse(target.isRuntimeVisible());
        plugin.advanceGameTick(ACTIVE);assertFalse(target.isRuntimeVisible());
        plugin.advanceGameTick(ACTIVE);assertTrue(target.isRuntimeVisible());
    }
    @Test public void activeRuleFiresOncePerIdleToActiveTransitionEvenBeforeIdleThreshold(){
        ScreenMarker owner=marker(1,false),target=marker(2,false),idleTarget=marker(3,false);
        TriggerEngine.Rule active=rule(owner,1,target,TriggerEngine.EffectType.TOGGLE);
        active.trigger=TriggerEngine.Trigger.PLAYER_ACTIVE;
        rule(owner,5,idleTarget,TriggerEngine.EffectType.SHOW);
        plugin.advanceGameTick(UNKNOWN);
        plugin.advanceGameTick(ACTIVE);assertFalse(target.isRuntimeVisible());
        plugin.advanceGameTick(IDLE);assertFalse(idleTarget.isRuntimeVisible());
        plugin.advanceGameTick(ACTIVE);assertTrue(target.isRuntimeVisible());
        plugin.advanceGameTick(ACTIVE);assertTrue(target.isRuntimeVisible());
        plugin.advanceGameTick(IDLE);plugin.advanceGameTick(ACTIVE);assertFalse(target.isRuntimeVisible());
    }

    @Test public void unknownPlayerAndReloadBaselineNeverCauseActiveTrigger(){
        ScreenMarker owner=marker(1,true),target=marker(2,false);
        rule(owner,1,target,TriggerEngine.EffectType.SHOW).trigger=TriggerEngine.Trigger.PLAYER_ACTIVE;
        Avatar a=new Avatar();PlayerIdleTracker tracker=new PlayerIdleTracker();
        plugin.advanceGameTick(tracker.onGameTick(a.player));
        plugin.advanceGameTick(tracker.onGameTick(a.player)); // Idle.
        tracker.observe(null); // Player disappeared briefly, then reappeared moving.
        a.x++;
        plugin.advanceGameTick(tracker.onGameTick(a.player));assertFalse(target.isRuntimeVisible());
        a.x++;
        plugin.advanceGameTick(tracker.onGameTick(a.player));assertFalse(target.isRuntimeVisible());
        plugin.advanceGameTick(tracker.onGameTick(a.player)); // Idle again.
        tracker.clear();
        plugin.advanceGameTick(tracker.onGameTick(a.player));assertFalse(target.isRuntimeVisible());
        plugin.advanceGameTick(tracker.onGameTick(a.player));
        a.animation=42;tracker.observe(a.player);a.animation=-1;
        plugin.advanceGameTick(tracker.onGameTick(a.player));assertTrue(target.isRuntimeVisible());
    }

    @Test public void activeRuleRespectsGroupAndEnabledStateAndSupportsWait(){
        ScreenMarker owner=marker(1,false),target=marker(2,false);
        MarkerGroup group=plugin.createGroup("Inventory");group.setCondition(GroupCondition.INVENTORY);
        plugin.moveMarkers(Collections.singletonList(owner),group.getId());
        TriggerEngine.Rule active=rule(owner,1,target,TriggerEngine.EffectType.TOGGLE);
        active.trigger=TriggerEngine.Trigger.PLAYER_ACTIVE;
        TriggerEngine.Effect wait=new TriggerEngine.Effect();wait.type=TriggerEngine.EffectType.WAIT;wait.ticks=2;active.effects.add(0,wait);
        plugin.applyContext(GroupCondition.BANK);
        plugin.advanceGameTick(IDLE);plugin.advanceGameTick(ACTIVE);
        plugin.applyContext(GroupCondition.INVENTORY);
        plugin.advanceGameTick(ACTIVE);assertFalse(target.isRuntimeVisible());
        active.enabled=false;
        plugin.advanceGameTick(IDLE);plugin.advanceGameTick(ACTIVE);
        active.enabled=true;
        plugin.advanceGameTick(ACTIVE);assertFalse(target.isRuntimeVisible());
        plugin.advanceGameTick(IDLE);plugin.advanceGameTick(ACTIVE);assertFalse(target.isRuntimeVisible());
        plugin.advanceGameTick(ACTIVE);assertFalse(target.isRuntimeVisible());
        plugin.advanceGameTick(ACTIVE);assertTrue(target.isRuntimeVisible());
        plugin.advanceGameTick(ACTIVE);assertTrue(target.isRuntimeVisible());
    }
    @Test public void idleThresholdPersistsThroughPortableConfigurationAndLegacyDefault()throws Exception{
        Gson gson=new GsonBuilder().registerTypeAdapter(Color.class,(JsonSerializer<Color>)(c,t,ctx)->new JsonPrimitive(c.getRGB()))
            .registerTypeAdapter(Color.class,(JsonDeserializer<Color>)(j,t,ctx)->new Color(j.getAsInt(),true)).create();
        ScreenMarker owner=marker(1,true);rule(owner,7,owner,TriggerEngine.EffectType.HIDE);
        rule(owner,1,owner,TriggerEngine.EffectType.SHOW).trigger=TriggerEngine.Trigger.PLAYER_ACTIVE;
        MarkerPresets.Snapshot snapshot=MarkerPresets.Snapshot.capture(gson,new java.util.ArrayList<>(),plugin.getScreenMarkers(),key->null);
        Path file=Files.createTempFile("idle-markers-",".json");
        try{
            new MarkerConfigurationFile("Idle",snapshot).write(gson,file,true);
            TriggerEngine.Rule restored=MarkerConfigurationFile.read(gson,file).snapshot.markers(gson).get(0).getRules().get(0);
            assertEquals(TriggerEngine.Trigger.PLAYER_IDLE,restored.trigger);assertEquals(7,restored.getIdleTicks());
            assertEquals(TriggerEngine.Trigger.PLAYER_ACTIVE,MarkerConfigurationFile.read(gson,file).snapshot.markers(gson).get(0).getRules().get(1).trigger);
        }finally{Files.deleteIfExists(file);}
        assertEquals(1,gson.fromJson("{\"trigger\":\"CLICK\"}",TriggerEngine.Rule.class).getIdleTicks());
    }
}
