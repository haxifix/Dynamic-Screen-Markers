package com.dynamicmarkers;

import com.google.gson.Gson;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.widgets.Widget;
import org.junit.Test;
import static org.junit.Assert.*;

public class MarkerGroupTest {
    private ScreenMarker marker(long id,boolean visible){
        return new ScreenMarker(id,"Marker "+id,2,Color.GREEN,new Color(0,true),visible,false);
    }

    @Test public void inventoryConditionRequiresSelectedTabAndVisibleWidget(){
        AtomicReference<GameState> state=new AtomicReference<>(GameState.LOGGED_IN);
        AtomicInteger selected=new AtomicInteger(3);
        AtomicBoolean hidden=new AtomicBoolean(false);
        AtomicBoolean present=new AtomicBoolean(true);
        Widget widget=(Widget)Proxy.newProxyInstance(Widget.class.getClassLoader(),new Class<?>[]{Widget.class},(p,m,args)->{
            if(m.getName().equals("isHidden"))return hidden.get();return null;
        });
        Client client=(Client)Proxy.newProxyInstance(Client.class.getClassLoader(),new Class<?>[]{Client.class},(p,m,args)->{
            if(m.getName().equals("getGameState"))return state.get();
            if(m.getName().equals("getVarcIntValue")){assertEquals(VarClientID.TOPLEVEL_PANEL,args[0]);return selected.get();}
            if(m.getName().equals("getWidget"))return present.get()&&args[0].equals(InterfaceID.Inventory.ITEMS)?widget:null;
            return null;
        });
        assertEquals(GroupCondition.INVENTORY,GroupCondition.read(client));
        hidden.set(true);assertNull(GroupCondition.read(client));
        hidden.set(false);selected.set(6);assertNull(GroupCondition.read(client));
        selected.set(3);present.set(false);assertNull(GroupCondition.read(client));
        present.set(true);state.set(GameState.LOGIN_SCREEN);assertNull(GroupCondition.read(client));
    }

    @Test public void independentConditionsAndManualOverride(){
        MarkerGroup inventory=new MarkerGroup(10,"Inventory");inventory.setCondition(GroupCondition.INVENTORY);
        MarkerGroup magic=new MarkerGroup(20,"Magic");magic.setCondition(GroupCondition.MAGIC);
        assertTrue(inventory.isActive(GroupCondition.INVENTORY));assertFalse(magic.isActive(GroupCondition.INVENTORY));
        assertFalse(inventory.isActive(GroupCondition.MAGIC));assertTrue(magic.isActive(GroupCondition.MAGIC));
        inventory.setEnabled(false);assertFalse(inventory.isActive(GroupCondition.INVENTORY));
        inventory.setEnabled(true);assertFalse(inventory.isActive(null));
        inventory.setCondition(GroupCondition.ALWAYS);assertTrue(inventory.isActive(null));
    }

    @Test public void suppressingGroupDoesNotOverwriteIndividualStateOrPreview(){
        ScreenMarker first=marker(1,true), second=marker(2,false);
        first.setRuntimeFill(Color.RED);second.setRuntimeVisibility(true);
        first.setGroupSuppressed(true);second.setGroupSuppressed(true);first.setPreview(true);
        assertFalse(first.isRendered());assertFalse(second.isRendered());
        assertTrue(first.isRuntimeVisible());assertTrue(second.isRuntimeVisible());
        first.setGroupSuppressed(false);second.setGroupSuppressed(false);
        assertTrue(first.isRendered());assertTrue(second.isRendered());assertEquals(Color.RED,first.getRuntimeFill());
        second.setPreview(false);second.resetRuntime();assertFalse(second.isRendered());
    }

    @Test public void groupGateClearsHitBoundsAndRestoresRendering(){
        ScreenMarker m=marker(1,true);ScreenMarkerOverlay o=new ScreenMarkerOverlay(m,null);o.setPreferredSize(new Dimension(30,30));
        Graphics2D g=new BufferedImage(40,40,BufferedImage.TYPE_INT_ARGB).createGraphics();
        try{
            assertNotNull(o.render(g));assertFalse(o.getRenderedBounds().isEmpty());
            m.setGroupSuppressed(true);assertNull(o.render(g));assertTrue(o.getRenderedBounds().isEmpty());
            m.setGroupSuppressed(false);assertNotNull(o.render(g));assertFalse(o.getRenderedBounds().isEmpty());
        }finally{g.dispose();}
    }

    @Test public void movingAndDeletingGroupsKeepsMarkersAndTheirRules(){
        DynamicMarkersPlugin plugin=new DynamicMarkersPlugin(){@Override public void updateConfig(){}};
        ScreenMarker m=marker(1,true);m.getRules().add(new TriggerEngine.Rule());
        plugin.getScreenMarkers().add(new ScreenMarkerOverlay(m,null));
        MarkerGroup group=plugin.createGroup("Inventory");group.setCondition(GroupCondition.INVENTORY);
        plugin.moveMarkers(Collections.singletonList(m),group.getId());
        assertEquals(Long.valueOf(group.getId()),m.getGroupId());
        assertFalse(m.isGroupActive());assertTrue(m.isRuntimeVisible());
        group.setCondition(GroupCondition.ALWAYS);plugin.groupSettingsChanged();assertTrue(m.isGroupActive());
        group.setEnabled(false);plugin.groupSettingsChanged();assertFalse(m.isGroupActive());
        plugin.deleteGroup(group);assertTrue(m.isGroupActive());assertNull(m.getGroupId());
        assertEquals(1,plugin.getScreenMarkers().size());assertEquals(1,m.getRules().size());
    }

    @Test public void switchingContextsHidesAndRevealsGroupsWithoutResettingMarkerState(){
        DynamicMarkersPlugin plugin=new DynamicMarkersPlugin(){@Override public void updateConfig(){}};
        ScreenMarker inventory=marker(1,true), magic=marker(2,true), hidden=marker(3,false);
        for(ScreenMarker m:new ScreenMarker[]{inventory,magic,hidden})plugin.getScreenMarkers().add(new ScreenMarkerOverlay(m,null));
        MarkerGroup a=plugin.createGroup("Inventory");a.setCondition(GroupCondition.INVENTORY);
        MarkerGroup b=plugin.createGroup("Magic");b.setCondition(GroupCondition.MAGIC);
        plugin.moveMarkers(java.util.Arrays.asList(inventory,hidden),a.getId());
        plugin.moveMarkers(Collections.singletonList(magic),b.getId());
        plugin.applyContext(GroupCondition.INVENTORY);
        assertTrue(inventory.isRendered());assertFalse(hidden.isRendered());assertFalse(magic.isRendered());
        inventory.setRuntimeFill(Color.RED);
        plugin.applyContext(GroupCondition.MAGIC);
        assertFalse(inventory.isRendered());assertFalse(hidden.isRendered());assertTrue(magic.isRendered());
        plugin.applyContext(GroupCondition.INVENTORY);
        assertTrue(inventory.isRendered());assertFalse(hidden.isRendered());assertFalse(magic.isRendered());
        assertEquals(Color.RED,inventory.getRuntimeFill());
        a.setEnabled(false);plugin.groupSettingsChanged();assertFalse(inventory.isRendered());
        a.setEnabled(true);plugin.groupSettingsChanged();assertTrue(inventory.isRendered());
        plugin.applyContext(null);assertFalse(inventory.isRendered());
    }

    @Test public void persistedGroupAndOldConfigCompatibility(){
        Gson gson=new com.google.gson.GsonBuilder().registerTypeAdapter(Color.class,(com.google.gson.JsonDeserializer<Color>)(json,type,context)->Color.GREEN).create();
        MarkerGroup group=new MarkerGroup(55,"Inventory");group.setCondition(GroupCondition.INVENTORY);group.setEnabled(false);
        List<MarkerGroup> loaded=DynamicMarkersPlugin.readGroups(gson,gson.toJson(Collections.singletonList(group)));
        assertEquals(55,loaded.get(0).getId());assertEquals("Inventory",loaded.get(0).getName());
        assertEquals(GroupCondition.INVENTORY,loaded.get(0).getCondition());assertFalse(loaded.get(0).isEnabled());
        assertTrue(DynamicMarkersPlugin.readGroups(gson,null).isEmpty());
        // No Color members in this fixture: verifies membership and transient gating using plain Gson.
        // Gson's Color adapter isn't needed when serializing through this lightweight JSON fixture.
        assertEquals(Long.valueOf(55),gson.fromJson("{\"id\":1,\"groupId\":55}",ScreenMarker.class).getGroupId());
        assertNull(gson.fromJson("{\"id\":1}",ScreenMarker.class).getGroupId());
        assertTrue(gson.fromJson("{\"id\":1,\"groupId\":55,\"groupSuppressed\":true}",ScreenMarker.class).isGroupActive());
    }

    @Test public void bankContextTakesPriorityAndFollowsActualWidgetVisibility(){
        AtomicReference<GameState> state=new AtomicReference<>(GameState.LOGGED_IN);
        AtomicInteger selected=new AtomicInteger(3);
        AtomicBoolean bankPresent=new AtomicBoolean(false), bankHidden=new AtomicBoolean(false);
        Widget bank=(Widget)Proxy.newProxyInstance(Widget.class.getClassLoader(),new Class<?>[]{Widget.class},(p,m,args)->{
            if(m.getName().equals("isHidden"))return bankHidden.get();return null;
        });
        Widget inventory=(Widget)Proxy.newProxyInstance(Widget.class.getClassLoader(),new Class<?>[]{Widget.class},(p,m,args)->{
            if(m.getName().equals("isHidden"))return false;return null;
        });
        Client client=(Client)Proxy.newProxyInstance(Client.class.getClassLoader(),new Class<?>[]{Client.class},(p,m,args)->{
            if(m.getName().equals("getGameState"))return state.get();
            if(m.getName().equals("getVarcIntValue"))return selected.get();
            if(m.getName().equals("getWidget")){
                if(args[0].equals(InterfaceID.Bankmain.UNIVERSE))return bankPresent.get()?bank:null;
                if(args[0].equals(InterfaceID.Inventory.ITEMS))return inventory;
            }
            return null;
        });
        assertEquals(GroupCondition.INVENTORY,GroupCondition.read(client));
        bankPresent.set(true);assertEquals(GroupCondition.BANK,GroupCondition.read(client));
        selected.set(6);assertEquals(GroupCondition.BANK,GroupCondition.read(client));
        bankHidden.set(true);selected.set(3);assertEquals(GroupCondition.INVENTORY,GroupCondition.read(client));
        bankHidden.set(false);bankPresent.set(false);assertEquals(GroupCondition.INVENTORY,GroupCondition.read(client));
        selected.set(1);assertNull(GroupCondition.read(client));
        selected.set(2);assertNull(GroupCondition.read(client));
        bankPresent.set(true);state.set(GameState.LOGIN_SCREEN);assertNull(GroupCondition.read(client));
    }

    @Test public void removedConditionsAreMigratedWithoutActivatingOldMarkers(){
        Gson gson=new Gson();
        String json="[{\"id\":1,\"name\":\"Skills\",\"condition\":\"SKILLS\",\"enabled\":true},"
            +"{\"id\":2,\"name\":\"Quests\",\"condition\":\"QUESTS\",\"enabled\":false},"
            +"{\"id\":3,\"name\":\"Bank\",\"condition\":\"BANK\",\"enabled\":true}]";
        List<MarkerGroup> groups=DynamicMarkersPlugin.readGroups(gson,json);
        assertEquals(3,groups.size());
        for(int i=0;i<2;i++){
            assertEquals(i+1,groups.get(i).getId());
            assertEquals(GroupCondition.ALWAYS,groups.get(i).getCondition());
            assertFalse(groups.get(i).isEnabled());
            assertFalse(groups.get(i).isActive(GroupCondition.BANK));
        }
        MarkerGroup bank=groups.get(2);
        assertEquals(GroupCondition.BANK,bank.getCondition());assertTrue(bank.isActive(GroupCondition.BANK));
        assertFalse(bank.isActive(GroupCondition.INVENTORY));assertFalse(bank.isActive(null));
        assertEquals(GroupCondition.BANK,DynamicMarkersPlugin.readGroups(gson,gson.toJson(groups)).get(2).getCondition());
    }
}
