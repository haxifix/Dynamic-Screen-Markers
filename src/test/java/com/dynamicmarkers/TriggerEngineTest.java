package com.dynamicmarkers;

import com.google.gson.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import net.runelite.api.Client;
import net.runelite.api.widgets.Widget;
import java.lang.reflect.Proxy;
import org.junit.Test;
import static org.junit.Assert.*;

public class TriggerEngineTest {
    private final ScreenMarker a=new ScreenMarker(1,"First",3,Color.GREEN,new Color(0,true),true,true);
    private final ScreenMarker b=new ScreenMarker(2,"Second",2,Color.RED,new Color(0,true),false,false);
    private ScreenMarker find(long id){return id==1?a:id==2?b:null;}
    private TriggerEngine.Effect effect(TriggerEngine.EffectType type,long target){
        TriggerEngine.Effect e=new TriggerEngine.Effect();e.type=type;e.target=target;return e;
    }
    @Test public void clickRuleSwitchesWithoutChangingNativePreferences(){
        TriggerEngine.Rule r=new TriggerEngine.Rule();
        r.effects.add(effect(TriggerEngine.EffectType.HIDE,1));
        r.effects.add(effect(TriggerEngine.EffectType.SHOW,2));
        assertTrue(new EffectSequencer().start(Collections.singletonList(r),this::find));
        assertFalse(a.isRuntimeVisible());assertTrue(b.isRuntimeVisible());
        assertTrue(a.isVisible());assertFalse(b.isVisible());
        a.resetRuntime();b.resetRuntime();assertTrue(a.isRuntimeVisible());assertFalse(b.isRuntimeVisible());
    }
    @Test public void xpSkillAndThreshold(){
        TriggerEngine.Rule r=new TriggerEngine.Rule();r.trigger=TriggerEngine.Trigger.XP;r.skill="MAGIC";r.minXp=50;
        assertFalse(TriggerEngine.matches(r,TriggerEngine.Trigger.XP,"MAGIC",49));
        assertFalse(TriggerEngine.matches(r,TriggerEngine.Trigger.XP,"RANGED",50));
        assertTrue(TriggerEngine.matches(r,TriggerEngine.Trigger.XP,"MAGIC",50));
        r.enabled=false;assertFalse(TriggerEngine.matches(r,TriggerEngine.Trigger.XP,"MAGIC",50));
    }
    @Test public void orderAndResetAndMissingTargets(){
        TriggerEngine.Rule r=new TriggerEngine.Rule();
        r.effects.add(effect(TriggerEngine.EffectType.SHOW,2));r.effects.add(effect(TriggerEngine.EffectType.TOGGLE,2));
        TriggerEngine.Effect color=effect(TriggerEngine.EffectType.COLOR,1);color.color=0xffff0000;r.effects.add(color);
        r.effects.add(effect(TriggerEngine.EffectType.HIDE,99));
        assertTrue(new EffectSequencer().start(Collections.singletonList(r),this::find));
        assertFalse(b.isRuntimeVisible());assertEquals(Color.RED,a.getRuntimeColor());assertEquals(Color.GREEN,a.getColor());
        r.effects.clear();r.effects.add(effect(TriggerEngine.EffectType.RESET,1));
        new EffectSequencer().start(Collections.singletonList(r),this::find);assertEquals(Color.GREEN,a.getRuntimeColor());
    }
    @Test public void ordinaryOverlayUsesItsOwnIdAndBounds(){
        ScreenMarkerOverlay o=new ScreenMarkerOverlay(a,null);
        o.setPreferredSize(new Dimension(20,30));o.getBounds().setLocation(5,8);
        Graphics2D g=new BufferedImage(80,80,BufferedImage.TYPE_INT_ARGB).createGraphics();
        try{
            assertEquals(new Dimension(20,30),o.render(g));
            assertEquals(new Rectangle(5,8,20,30),o.getRenderedBounds());
            assertEquals("dynamicmarker1",o.getName());a.setRuntimeVisibility(false);assertNull(o.render(g));assertTrue(o.getRenderedBounds().isEmpty());
        }finally{g.dispose();}
    }
    @Test public void anchoredOverlayFollowsWidgetAndHidesWhenUnavailable(){
        final Rectangle[] bounds={new Rectangle(50,60,25,30)};final boolean[] hidden={false};
        Widget w=(Widget)Proxy.newProxyInstance(Widget.class.getClassLoader(),new Class<?>[]{Widget.class},(p,m,args)->{
            if(m.getName().equals("getBounds"))return new Rectangle(bounds[0]);
            if(m.getName().equals("isHidden"))return hidden[0];
            return null;
        });
        Client c=(Client)Proxy.newProxyInstance(Client.class.getClassLoader(),new Class<?>[]{Client.class},(p,m,args)->m.getName().equals("getWidget")?w:null);
        a.setAnchorWidget(123);ScreenMarkerOverlay o=new ScreenMarkerOverlay(a,c);
        Graphics2D g=new BufferedImage(300,300,BufferedImage.TYPE_INT_ARGB).createGraphics();
        try{
            assertEquals(new Dimension(25,30),o.render(g));assertEquals(bounds[0],o.getRenderedBounds());
            bounds[0]=new Rectangle(100,120,30,40);
            assertEquals(new Dimension(30,40),o.render(g));assertEquals(bounds[0],o.getRenderedBounds());
            hidden[0]=true;assertNull(o.render(g));assertTrue(o.getRenderedBounds().isEmpty());
        }finally{g.dispose();}
    }
    @Test public void importCopiesNativeStyleAndAllPlacementKeysWithoutMutatingSource(){
        ScreenMarker copied=DynamicMarkersPlugin.copyNativeMarker(a,50);
        assertEquals(50,copied.getId());assertEquals(Long.valueOf(1),copied.getImportedFrom());
        assertEquals(a.getName(),copied.getName());assertEquals(a.getColor(),copied.getColor());
        assertEquals(a.getFill(),copied.getFill());assertEquals(a.getBorderThickness(),copied.getBorderThickness());
        assertEquals(a.isLabelled(),copied.isLabelled());assertEquals(a.isVisible(),copied.isVisible());
        Map<String,String> configs=new HashMap<>();
        for(String suffix:DynamicMarkersPlugin.GEOMETRY_SUFFIXES)configs.put("marker1"+suffix,"value"+suffix);
        DynamicMarkersPlugin.copyPlacement("marker1","dynamicmarker50",configs::get,configs::put);
        for(String suffix:DynamicMarkersPlugin.GEOMETRY_SUFFIXES){
            assertEquals("value"+suffix,configs.get("marker1"+suffix));
            assertEquals("value"+suffix,configs.get("dynamicmarker50"+suffix));
        }
        copied.setVisible(false);assertTrue(a.isVisible());
    }
    @Test public void nativeFormatAndRuleRoundTrip(){
        Gson gson=new GsonBuilder().registerTypeAdapter(Color.class,new JsonSerializer<Color>(){
            public JsonElement serialize(Color c,java.lang.reflect.Type t,JsonSerializationContext ctx){return new JsonPrimitive(c.getRGB());}
        }).registerTypeAdapter(Color.class,new JsonDeserializer<Color>(){
            public Color deserialize(JsonElement json,java.lang.reflect.Type t,JsonDeserializationContext ctx){return new Color(json.getAsInt(),true);}
        }).create();
        String nativeJson="[{\"id\":80,\"name\":\"Native\",\"borderThickness\":3,\"color\":-16711936,\"fill\":0,\"visible\":false,\"labelled\":true}]";
        ScreenMarker m=DynamicMarkersPlugin.readMarkers(gson,nativeJson).get(0);
        assertEquals(80,m.getId());assertEquals("Native",m.getName());assertEquals(Color.GREEN,m.getColor());assertTrue(m.isLabelled());assertFalse(m.isVisible());
        assertTrue(m.getRules().isEmpty());m.setImportedFrom(80L);m.setAnchorWidget(123);
        TriggerEngine.Rule r=new TriggerEngine.Rule();r.effects.add(effect(TriggerEngine.EffectType.SHOW,80));m.getRules().add(r);
        m.setRuntimeVisibility(true);
        ScreenMarker loaded=DynamicMarkersPlugin.readMarkers(gson,gson.toJson(Collections.singletonList(m))).get(0);
        assertEquals(Long.valueOf(80),loaded.getImportedFrom());assertEquals(Integer.valueOf(123),loaded.getAnchorWidget());
        assertEquals(80,loaded.getRules().get(0).effects.get(0).target);assertFalse(loaded.isRuntimeVisible());
    }
}
