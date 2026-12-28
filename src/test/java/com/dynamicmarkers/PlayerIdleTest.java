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
        assertFalse(tracker.onGameTick(a.player)); // Establish a baseline.
        assertTrue(tracker.onGameTick(a.player));
        a.x++;tracker.observe(a.player);
        assertFalse(tracker.onGameTick(a.player));assertTrue(tracker.onGameTick(a.player));
        a.animation=123;tracker.observe(a.player);a.animation=-1;
        assertFalse(tracker.onGameTick(a.player));assertTrue(tracker.onGameTick(a.player));
        a.pose=819;assertFalse(tracker.onGameTick(a.player));
        a.pose=808;assertTrue(tracker.onGameTick(a.player));
        a.interacting=true;assertFalse(tracker.onGameTick(a.player));
        a.interacting=false;assertTrue(tracker.onGameTick(a.player));
        a.worldX++;assertFalse(tracker.onGameTick(a.player));
        assertFalse(tracker.onGameTick(null));assertFalse(tracker.onGameTick(null));
        assertFalse(tracker.onGameTick(a.player));assertTrue(tracker.onGameTick(a.player));
        tracker.clear();assertFalse(tracker.onGameTick(a.player));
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
        plugin.advanceGameTick(true);assertFalse(a.isRuntimeVisible());assertFalse(b.isRuntimeVisible());
        plugin.advanceGameTick(true);assertTrue(a.isRuntimeVisible());assertFalse(b.isRuntimeVisible());
        plugin.advanceGameTick(true);assertTrue(b.isRuntimeVisible());
        plugin.advanceGameTick(true);assertTrue(a.isRuntimeVisible());assertTrue(b.isRuntimeVisible());
        plugin.advanceGameTick(false);
        plugin.advanceGameTick(true);assertTrue(a.isRuntimeVisible());assertTrue(b.isRuntimeVisible());
        plugin.advanceGameTick(true);assertFalse(a.isRuntimeVisible());assertTrue(b.isRuntimeVisible());
        plugin.advanceGameTick(true);assertFalse(b.isRuntimeVisible());
    }
    @Test public void contextGateDisableAndThresholdEditRestartCounting(){
        ScreenMarker owner=marker(1,false),target=marker(2,false);
        MarkerGroup group=plugin.createGroup("Inventory");group.setCondition(GroupCondition.INVENTORY);
        plugin.moveMarkers(Collections.singletonList(owner),group.getId());
        TriggerEngine.Rule r=rule(owner,2,target,TriggerEngine.EffectType.TOGGLE);
        plugin.applyContext(GroupCondition.INVENTORY);plugin.advanceGameTick(true);
        plugin.applyContext(GroupCondition.BANK);plugin.advanceGameTick(true);
        plugin.applyContext(GroupCondition.INVENTORY);plugin.advanceGameTick(true);assertFalse(target.isRuntimeVisible());
        r.enabled=false;plugin.cancelRule(r);
        r.enabled=true;plugin.advanceGameTick(true);assertFalse(target.isRuntimeVisible());
        r.idleTicks=3;plugin.resetIdleRule(r);
        plugin.advanceGameTick(true);plugin.advanceGameTick(true);assertFalse(target.isRuntimeVisible());
        plugin.advanceGameTick(true);assertTrue(target.isRuntimeVisible());
        plugin.advanceGameTick(true);assertTrue(target.isRuntimeVisible());
    }
    @Test public void idleRuleWaitUsesSubsequentTicksAndContinuesOnActivity(){
        ScreenMarker owner=marker(1,true),target=marker(2,false);
        TriggerEngine.Rule r=rule(owner,1,target,TriggerEngine.EffectType.SHOW);
        TriggerEngine.Effect wait=new TriggerEngine.Effect();wait.type=TriggerEngine.EffectType.WAIT;wait.ticks=2;r.effects.add(0,wait);
        plugin.advanceGameTick(true);assertFalse(target.isRuntimeVisible());
        plugin.advanceGameTick(false);assertFalse(target.isRuntimeVisible());
        plugin.advanceGameTick(false);assertTrue(target.isRuntimeVisible());
    }
    @Test public void idleThresholdPersistsThroughPortableConfigurationAndLegacyDefault()throws Exception{
        Gson gson=new GsonBuilder().registerTypeAdapter(Color.class,(JsonSerializer<Color>)(c,t,ctx)->new JsonPrimitive(c.getRGB()))
            .registerTypeAdapter(Color.class,(JsonDeserializer<Color>)(j,t,ctx)->new Color(j.getAsInt(),true)).create();
        ScreenMarker owner=marker(1,true);rule(owner,7,owner,TriggerEngine.EffectType.HIDE);
        MarkerPresets.Snapshot snapshot=MarkerPresets.Snapshot.capture(gson,new java.util.ArrayList<>(),plugin.getScreenMarkers(),key->null);
        Path file=Files.createTempFile("idle-markers-",".json");
        try{
            new MarkerConfigurationFile("Idle",snapshot).write(gson,file,true);
            TriggerEngine.Rule restored=MarkerConfigurationFile.read(gson,file).snapshot.markers(gson).get(0).getRules().get(0);
            assertEquals(TriggerEngine.Trigger.PLAYER_IDLE,restored.trigger);assertEquals(7,restored.getIdleTicks());
        }finally{Files.deleteIfExists(file);}
        assertEquals(1,gson.fromJson("{\"trigger\":\"CLICK\"}",TriggerEngine.Rule.class).getIdleTicks());
    }
}
