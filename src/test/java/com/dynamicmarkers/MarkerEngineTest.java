package com.dynamicmarkers;

import com.google.gson.Gson;
import java.awt.Rectangle;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class MarkerEngineTest {
    private MarkerEngine model = new MarkerEngine();
    private MarkerEngine.Marker a = model.add("First", new Rectangle(10,10,20,20));
    private MarkerEngine.Marker b = model.add("Second", new Rectangle(50,10,20,20));
    private MarkerEngine.Rule rule(MarkerEngine.Marker source, MarkerEngine.Trigger trigger) {
        MarkerEngine.Rule r = new MarkerEngine.Rule(); r.trigger = trigger; source.rules.add(r); return r;
    }
    private MarkerEngine.Effect effect(MarkerEngine.Rule r, MarkerEngine.EffectType type, MarkerEngine.Marker target) {
        MarkerEngine.Effect e = new MarkerEngine.Effect(); e.type=type; e.target=target.id; r.effects.add(e); return e;
    }
    @Test public void clickSequence() {
        b.initialVisible=false; b.reset();
        MarkerEngine.Rule r=rule(a,MarkerEngine.Trigger.CLICK);
        effect(r,MarkerEngine.EffectType.HIDE,a); effect(r,MarkerEngine.EffectType.SHOW,b);
        assertFalse(model.click(0,0)); assertTrue(model.click(15,15)); assertFalse(a.visible); assertTrue(b.visible);
        assertFalse(model.click(15,15));
    }
    @Test public void xpFiltersAndHiddenOwner() {
        a.visible=false;
        MarkerEngine.Rule r=rule(a,MarkerEngine.Trigger.XP);
        r.skill="MAGIC"; r.minXp=50; effect(r,MarkerEngine.EffectType.HIDE,b);
        assertFalse(model.event(MarkerEngine.Trigger.XP,"MAGIC",49));
        assertFalse(model.event(MarkerEngine.Trigger.XP,"ATTACK",100));
        assertTrue(model.event(MarkerEngine.Trigger.XP,"MAGIC",50)); assertFalse(b.visible);
    }
    @Test public void effectsAreOrderedWithoutRecursion() {
        MarkerEngine.Rule r=rule(a,MarkerEngine.Trigger.CLICK);
        effect(r,MarkerEngine.EffectType.HIDE,b); effect(r,MarkerEngine.EffectType.TOGGLE,b);
        effect(r,MarkerEngine.EffectType.COLOR,b).color=0xffff0000;
        MarkerEngine.Rule other=rule(b,MarkerEngine.Trigger.CLICK); effect(other,MarkerEngine.EffectType.HIDE,a);
        assertTrue(model.click(15,15)); assertTrue(a.visible); assertTrue(b.visible); assertEquals(0xffff0000,b.runtimeBorder);
    }
    @Test public void topmostOnlyAndDisabled() {
        b.x=a.x; b.y=a.y;
        MarkerEngine.Rule r=rule(a,MarkerEngine.Trigger.CLICK); effect(r,MarkerEngine.EffectType.HIDE,a);
        assertFalse(model.click(15,15)); b.visible=false; r.enabled=false;
        assertFalse(model.click(15,15)); r.enabled=true; assertTrue(model.click(15,15));
    }
    @Test public void deletedTargetIsRemoved() {
        MarkerEngine.Rule r=rule(a,MarkerEngine.Trigger.CLICK); effect(r,MarkerEngine.EffectType.HIDE,b);
        model.remove(b); assertTrue(r.effects.isEmpty()); assertNull(model.find(b.id));
    }
    @Test public void configRoundTripsWithoutRuntimeState() {
        MarkerEngine.Rule r=rule(a,MarkerEngine.Trigger.CLICK); effect(r,MarkerEngine.EffectType.HIDE,b);
        a.visible=false; b.name="Renamed"; b.runtimeBorder=0xff000000;
        Gson gson=new Gson(); MarkerEngine loaded=gson.fromJson(gson.toJson(model),MarkerEngine.class); loaded.validate();
        assertTrue(loaded.find(a.id).visible); assertEquals(b.border,loaded.find(b.id).runtimeBorder);
        assertEquals("Renamed",loaded.find(b.id).name); assertTrue(loaded.click(15,15)); assertFalse(loaded.find(b.id).visible);
    }
    @Test public void loginAndReset() {
        MarkerEngine.Rule r=rule(a,MarkerEngine.Trigger.LOGIN); effect(r,MarkerEngine.EffectType.HIDE,b);
        assertTrue(model.event(MarkerEngine.Trigger.LOGIN,"",0)); assertFalse(b.visible);
        MarkerEngine.Rule reset=new MarkerEngine.Rule(); effect(reset,MarkerEngine.EffectType.RESET,b);
        assertTrue(model.apply(Collections.singletonList(reset))); assertTrue(b.visible);
    }
}
