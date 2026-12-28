package com.dynamicmarkers;

import com.google.gson.Gson;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class EffectSequencerTest {
    private final ScreenMarker a=new ScreenMarker(1,"First",2,Color.GREEN,new Color(0,true),true,false);
    private final ScreenMarker b=new ScreenMarker(2,"Second",2,Color.RED,new Color(0,true),false,false);
    private final EffectSequencer scheduler=new EffectSequencer();
    private ScreenMarker find(long id){return id==1?a:id==2?b:null;}
    private TriggerEngine.Effect effect(TriggerEngine.EffectType type,long target){
        TriggerEngine.Effect e=new TriggerEngine.Effect();e.type=type;e.target=target;return e;
    }
    private TriggerEngine.Effect waitTicks(int ticks){
        TriggerEngine.Effect e=effect(TriggerEngine.EffectType.WAIT,0);e.ticks=ticks;return e;
    }
    private TriggerEngine.Rule rule(TriggerEngine.Effect... effects){
        TriggerEngine.Rule r=new TriggerEngine.Rule();r.effects.addAll(Arrays.asList(effects));return r;
    }
    private boolean start(TriggerEngine.Rule... rules){return scheduler.start(Arrays.asList(rules),e->TriggerEngine.applyEffect(e,this::find));}
    private boolean tick(){return scheduler.onTick(e->TriggerEngine.applyEffect(e,this::find));}

    @Test public void hidesImmediatelyAndShowsOnThirdSubsequentTick(){
        assertTrue(start(rule(effect(TriggerEngine.EffectType.HIDE,1),waitTicks(3),effect(TriggerEngine.EffectType.SHOW,2))));
        assertFalse(a.isRuntimeVisible());assertFalse(b.isRuntimeVisible());assertEquals(1,scheduler.pendingCount());
        assertFalse(tick());assertFalse(b.isRuntimeVisible());
        assertFalse(tick());assertFalse(b.isRuntimeVisible());
        assertTrue(tick());assertTrue(b.isRuntimeVisible());assertEquals(0,scheduler.pendingCount());
        assertFalse(tick());
    }
    @Test public void multipleWaitsKeepEffectOrder(){
        start(rule(waitTicks(2),effect(TriggerEngine.EffectType.SHOW,2),waitTicks(3),effect(TriggerEngine.EffectType.HIDE,2)));
        tick();assertFalse(b.isRuntimeVisible());tick();assertTrue(b.isRuntimeVisible());
        tick();tick();assertTrue(b.isRuntimeVisible());tick();assertFalse(b.isRuntimeVisible());
    }
    @Test public void independentRulesContinueWhileAnotherWaits(){
        start(rule(waitTicks(3),effect(TriggerEngine.EffectType.SHOW,2)),
            rule(effect(TriggerEngine.EffectType.HIDE,1)));
        assertFalse(a.isRuntimeVisible());assertFalse(b.isRuntimeVisible());
        start(rule(waitTicks(1),effect(TriggerEngine.EffectType.SHOW,1)));
        tick();assertTrue(a.isRuntimeVisible());assertFalse(b.isRuntimeVisible());
        tick();assertFalse(b.isRuntimeVisible());tick();assertTrue(b.isRuntimeVisible());
    }
    @Test public void repeatedActivationsAreIndependentAndUseCapturedEffects(){
        TriggerEngine.Effect toggle=effect(TriggerEngine.EffectType.TOGGLE,2);
        TriggerEngine.Rule r=rule(waitTicks(2),toggle);
        start(r);tick();start(r);toggle.type=TriggerEngine.EffectType.HIDE;
        tick();assertTrue(b.isRuntimeVisible());tick();assertFalse(b.isRuntimeVisible());
        assertEquals(0,scheduler.pendingCount());
    }
    @Test public void cancelRuleAndClearStopWaitingSequences(){
        TriggerEngine.Rule r=rule(waitTicks(2),effect(TriggerEngine.EffectType.SHOW,2));
        TriggerEngine.Rule other=rule(waitTicks(2),effect(TriggerEngine.EffectType.HIDE,1));
        start(r,other);scheduler.cancel(r);tick();tick();assertFalse(b.isRuntimeVisible());assertFalse(a.isRuntimeVisible());
        start(r);scheduler.clear();tick();tick();assertFalse(b.isRuntimeVisible());assertEquals(0,scheduler.pendingCount());
    }
    @Test public void missingTargetsDoNotStopLaterEffectsAndWaitNeedsNoTarget(){
        start(rule(effect(TriggerEngine.EffectType.HIDE,999),waitTicks(1),effect(TriggerEngine.EffectType.SHOW,2)));
        assertFalse(b.isRuntimeVisible());tick();assertTrue(b.isRuntimeVisible());
        assertFalse(TriggerEngine.EffectType.WAIT.requiresTarget());
    }
    @Test public void nonPositiveWaitIsNormalizedAndTrailingWaitHasNoPendingWork(){
        start(rule(waitTicks(0),effect(TriggerEngine.EffectType.SHOW,2),waitTicks(3)));
        assertFalse(b.isRuntimeVisible());tick();assertTrue(b.isRuntimeVisible());assertEquals(0,scheduler.pendingCount());
    }
    @Test public void fillEffectChangesRenderingWithoutChangingSavedPreferenceAndResetWorks(){
        TriggerEngine.Effect fill=effect(TriggerEngine.EffectType.FILL_COLOR,1);fill.color=0x80ff9900;
        start(rule(fill));assertEquals(new Color(0x80ff9900,true),a.getRuntimeFill());
        assertEquals(new Color(0,true),a.getFill());assertEquals(Color.GREEN,a.getRuntimeColor());
        ScreenMarkerOverlay overlay=new ScreenMarkerOverlay(a,null);overlay.setPreferredSize(new Dimension(25,25));
        BufferedImage image=new BufferedImage(30,30,BufferedImage.TYPE_INT_ARGB);Graphics2D g=image.createGraphics();
        try{overlay.render(g);}finally{g.dispose();}
        assertEquals(0x80ff9900,image.getRGB(12,12));
        a.resetRuntime();assertEquals(a.getFill(),a.getRuntimeFill());
        start(rule(fill));a.setFill(Color.BLUE);assertEquals(Color.BLUE,a.getRuntimeFill());
    }
    @Test public void ruleJsonRoundTripPreservesWaitAndFillParameters(){
        TriggerEngine.Effect fill=effect(TriggerEngine.EffectType.FILL_COLOR,1);fill.color=0x7f123456;
        TriggerEngine.Rule r=rule(waitTicks(3),fill);
        Gson gson=new Gson();
        TriggerEngine.Rule loaded=gson.fromJson(gson.toJson(r),TriggerEngine.Rule.class);
        assertEquals(TriggerEngine.EffectType.WAIT,loaded.effects.get(0).type);
        assertEquals(3,loaded.effects.get(0).ticks);
        assertEquals(0,loaded.effects.get(0).target);
        assertEquals(0x7f123456,loaded.effects.get(1).color);
        assertEquals(1,loaded.effects.get(1).target);
        start(loaded);tick();tick();assertEquals(a.getFill(),a.getRuntimeFill());tick();assertEquals(new Color(0x7f123456,true),a.getRuntimeFill());
    }
}
