package com.dynamicmarkers;

import com.google.gson.Gson;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.*;
import javax.swing.JPanel;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.widgets.Widget;
import org.junit.Test;
import static org.junit.Assert.*;

public class InventoryItemAnchorTest {
    private static final int ITEM=4151,OTHER=995;
    private static final class Inventory {
        final int[] ids=new int[28], widgetIds=new int[28];
        boolean hidden,available=true,loggedIn=true;
        final Widget[] slots=new Widget[28];
        final Widget root;
        final Client client;
        Inventory(){
            Arrays.fill(ids,-1);Arrays.fill(widgetIds,-1);
            for(int i=0;i<28;i++){
                final int slot=i;
                slots[i]=(Widget)Proxy.newProxyInstance(Widget.class.getClassLoader(),new Class<?>[]{Widget.class},(p,m,args)->{
                    switch(m.getName()){
                        case "getItemId":return widgetIds[slot];
                        case "isHidden":return hidden;
                        case "getBounds":return bounds(slot);
                        default:return null;
                    }
                });
            }
            root=(Widget)Proxy.newProxyInstance(Widget.class.getClassLoader(),new Class<?>[]{Widget.class},(p,m,args)->{
                if(m.getName().equals("isHidden"))return hidden;
                if(m.getName().equals("getChild"))return slots[(Integer)args[0]];
                return null;
            });
            ItemContainer container=(ItemContainer)Proxy.newProxyInstance(ItemContainer.class.getClassLoader(),new Class<?>[]{ItemContainer.class},(p,m,args)->{
                if(m.getName().equals("getItems")){
                    Item[] items=new Item[ids.length];
                    for(int i=0;i<ids.length;i++)items[i]=new Item(ids[i],ids[i]<0?0:1);
                    return items;
                }
                return null;
            });
            client=(Client)Proxy.newProxyInstance(Client.class.getClassLoader(),new Class<?>[]{Client.class},(p,m,args)->{
                if(m.getName().equals("getGameState"))return loggedIn?GameState.LOGGED_IN:GameState.LOGIN_SCREEN;
                if(m.getName().equals("getItemContainer"))return available&&args[0].equals(InventoryID.INV)?container:null;
                if(m.getName().equals("getWidget"))return args[0].equals(InterfaceID.Inventory.ITEMS)?root:null;
                return null;
            });
        }
        static Rectangle bounds(int slot){return new Rectangle(50+(slot%4)*40,30+(slot/4)*36,32,32);}
        void set(int slot,int id){ids[slot]=id;widgetIds[slot]=id;}
        Point center(int slot){Rectangle b=bounds(slot);return new Point(b.x+16,b.y+16);}
    }
    private ScreenMarker marker(){
        ScreenMarker m=new ScreenMarker(1,"Item",3,Color.GREEN,new Color(0,true),true,false);
        m.setAnchorItemId(ITEM);m.setAnchorItemSlot(2);return m;
    }

    @Test public void movingItemFollowsActualBoundsAndHidesWhenUnavailable(){
        Inventory inv=new Inventory();inv.set(2,ITEM);inv.set(5,OTHER);
        ScreenMarker m=marker();ScreenMarkerOverlay overlay=new ScreenMarkerOverlay(m,inv.client);
        assertFalse(overlay.isMovable());assertFalse(overlay.isResizable());
        Graphics2D g=new BufferedImage(400,400,BufferedImage.TYPE_INT_ARGB).createGraphics();
        try{
            assertEquals(new Dimension(32,32),overlay.render(g));assertEquals(Inventory.bounds(2),overlay.getRenderedBounds());
            inv.set(2,OTHER);inv.set(5,ITEM);
            assertNotNull(overlay.render(g));assertEquals(Inventory.bounds(5),overlay.getRenderedBounds());
            // Stale widget sprite is not the item selected from the container.
            inv.widgetIds[5]=OTHER;assertNull(overlay.render(g));assertTrue(overlay.getRenderedBounds().isEmpty());
            inv.widgetIds[5]=ITEM;inv.hidden=true;assertNull(overlay.render(g));
            inv.set(5,-1);inv.set(12,ITEM);assertNull(overlay.render(g));
            inv.hidden=false;assertNotNull(overlay.render(g));assertEquals(Inventory.bounds(12),overlay.getRenderedBounds());
            inv.set(12,-1);assertNull(overlay.render(g));assertTrue(overlay.getRenderedBounds().isEmpty());
            inv.set(8,ITEM);assertNotNull(overlay.render(g));assertEquals(Inventory.bounds(8),overlay.getRenderedBounds());
            inv.loggedIn=false;assertNull(overlay.render(g));assertTrue(overlay.getRenderedBounds().isEmpty());
            assertEquals(Integer.valueOf(2),m.getAnchorItemSlot()); // runtime movement does not dirty a preset
        }finally{g.dispose();}
    }
    @Test public void duplicateTrackingPrefersSelectedThenNewMatchingSlot(){
        Inventory inv=new Inventory();inv.set(0,ITEM);inv.set(2,ITEM);
        InventoryItemAnchor.Tracker tracker=new InventoryItemAnchor.Tracker(2);
        assertEquals(2,tracker.resolve(InventoryItemAnchor.readIds(inv.client),ITEM));
        inv.set(2,OTHER);inv.set(11,ITEM);
        assertEquals(11,tracker.resolve(InventoryItemAnchor.readIds(inv.client),ITEM));
        inv.set(7,ITEM);assertEquals(11,tracker.resolve(InventoryItemAnchor.readIds(inv.client),ITEM));
        inv.set(11,-1);assertEquals(0,tracker.resolve(InventoryItemAnchor.readIds(inv.client),ITEM));
    }
    @Test public void clickSnapshotHitsOnlyOccupiedVisibleSlots(){
        Inventory inv=new Inventory();inv.set(3,ITEM);inv.set(8,OTHER);
        java.util.List<InventoryItemAnchor.Selection> snapshot=InventoryItemAnchor.visibleSelections(inv.client);
        assertEquals(2,snapshot.size());
        assertEquals(ITEM,InventoryItemAnchor.at(snapshot,inv.center(3)).itemId);
        assertEquals(8,InventoryItemAnchor.at(snapshot,inv.center(8)).slot);
        assertNull(InventoryItemAnchor.at(snapshot,inv.center(0)));
        inv.hidden=true;assertTrue(InventoryItemAnchor.visibleSelections(inv.client).isEmpty());
    }
    @Test public void rightClickSelectsItemButLeftClickStillCreatesOrdinaryMarker() throws Exception {
        DynamicMarkersPlugin plugin=new DynamicMarkersPlugin(){@Override public void updateConfig(){}};
        Constructor<ScreenMarkerCreationOverlay> ctor=ScreenMarkerCreationOverlay.class.getDeclaredConstructor(DynamicMarkersPlugin.class);
        ctor.setAccessible(true);
        Field f=DynamicMarkersPlugin.class.getDeclaredField("overlay");f.setAccessible(true);f.set(plugin,ctor.newInstance(plugin));
        assertTrue(plugin.beginMarkerCreation(null));
        Inventory inv=new Inventory();inv.set(2,ITEM);
        plugin.setInventorySelections(InventoryItemAnchor.visibleSelections(inv.client));
        ScreenMarkerMouseListener listener=new ScreenMarkerMouseListener(plugin);
        Point p=inv.center(2);
        MouseEvent right=new MouseEvent(new JPanel(),MouseEvent.MOUSE_PRESSED,1,0,p.x,p.y,1,false,MouseEvent.BUTTON3);
        listener.mousePressed(right);
        assertTrue(right.isConsumed());assertTrue(plugin.isCreatingScreenMarker());assertNotNull(plugin.getCurrentMarker());
        assertEquals(Integer.valueOf(ITEM),plugin.getCurrentMarker().getAnchorItemId());
        assertEquals(Integer.valueOf(2),plugin.getCurrentMarker().getAnchorItemSlot());
        assertEquals(Inventory.bounds(2).x,plugin.getCurrentMarker().getFallbackX());
        plugin.setSelectedWidgetBounds(Inventory.bounds(2));
        plugin.setSelectedWidgetId(InterfaceID.Inventory.ITEMS);plugin.setSelectedWidgetChild(2);
        MouseEvent left=new MouseEvent(new JPanel(),MouseEvent.MOUSE_PRESSED,2,0,p.x,p.y,1,false,MouseEvent.BUTTON1);
        listener.mousePressed(left);
        assertTrue(left.isConsumed());assertNull(plugin.getCurrentMarker().getAnchorItemId());
        assertTrue(plugin.isCreatingScreenMarker());
        MouseEvent outside=new MouseEvent(new JPanel(),MouseEvent.MOUSE_PRESSED,3,0,1,1,1,false,MouseEvent.BUTTON3);
        listener.mousePressed(outside);assertFalse(plugin.isCreatingScreenMarker());
    }
    private DynamicMarkersPlugin attachmentPlugin() throws Exception {
        DynamicMarkersPlugin plugin=new DynamicMarkersPlugin(){
            @Override public void updateConfig(){}
        };
        Constructor<ScreenMarkerCreationOverlay> ctor=ScreenMarkerCreationOverlay.class.getDeclaredConstructor(DynamicMarkersPlugin.class);
        ctor.setAccessible(true);
        Field f=DynamicMarkersPlugin.class.getDeclaredField("overlay");f.setAccessible(true);f.set(plugin,ctor.newInstance(plugin));
        return plugin;
    }
    private ScreenMarkerOverlay fixedMarker(DynamicMarkersPlugin plugin,Inventory inv){
        ScreenMarker m=new ScreenMarker(777,"Existing",3,Color.CYAN,new Color(0,true),true,true);
        m.getRules().add(new TriggerEngine.Rule());
        ScreenMarkerOverlay o=new ScreenMarkerOverlay(m,inv.client);
        o.setPreferredLocation(new Point(12,22));o.setPreferredSize(new Dimension(44,55));
        plugin.getScreenMarkers().add(o);
        return o;
    }
    private void selectInventory(DynamicMarkersPlugin plugin,Inventory inv,int slot){
        plugin.setInventorySelections(InventoryItemAnchor.visibleSelections(inv.client));
        plugin.setSelectedWidgetBounds(Inventory.bounds(slot));
        plugin.setSelectedWidgetId(InterfaceID.Inventory.ITEMS);
        plugin.setSelectedWidgetChild(slot);
    }
    private MouseEvent press(int button,int modifiers,Point p){
        return new MouseEvent(new JPanel(),MouseEvent.MOUSE_PRESSED,1,modifiers,p.x,p.y,1,false,button);
    }

    @Test public void leftAttachTracksSelectedItemNotSlotEvenWithDuplicateItems() throws Exception {
        DynamicMarkersPlugin plugin=attachmentPlugin();Inventory inv=new Inventory();
        inv.set(0,ITEM);inv.set(2,ITEM);inv.set(5,OTHER);
        ScreenMarkerOverlay o=fixedMarker(plugin,inv);ScreenMarker marker=o.getMarker();
        TriggerEngine.Rule rule=marker.getRules().get(0);
        assertTrue(plugin.beginWidgetAttachment(o));selectInventory(plugin,inv,2);
        MouseEvent click=press(MouseEvent.BUTTON1,0,inv.center(2));
        new ScreenMarkerMouseListener(plugin).mousePressed(click);
        assertTrue(click.isConsumed());assertFalse(marker.isAnchored()); // confirmation required
        plugin.finishCreation(false);
        assertEquals(1,plugin.getScreenMarkers().size());assertSame(o,plugin.getScreenMarkers().get(0));
        assertSame(rule,marker.getRules().get(0));assertEquals(777,marker.getId());assertTrue(marker.isLabelled());
        assertEquals(Integer.valueOf(ITEM),marker.getAnchorItemId());assertEquals(Integer.valueOf(2),marker.getAnchorItemSlot());
        assertNull(marker.getAnchorWidget());assertEquals(-1,marker.getAnchorChild());assertTrue(marker.hasValidItemAnchor());
        assertFalse(o.isMovable());assertFalse(o.isResizable());
        assertEquals(12,marker.getFallbackX());assertEquals(22,marker.getFallbackY());
        assertEquals(44,marker.getFallbackWidth());assertEquals(55,marker.getFallbackHeight());
        Graphics2D g=new BufferedImage(400,400,BufferedImage.TYPE_INT_ARGB).createGraphics();
        try{
            assertNotNull(o.render(g));assertEquals(Inventory.bounds(2),o.getRenderedBounds());
            inv.set(2,OTHER);inv.set(5,ITEM);
            assertNotNull(o.render(g));assertEquals(Inventory.bounds(5),o.getRenderedBounds());
            inv.hidden=true;assertNull(o.render(g));inv.hidden=false;
            inv.set(5,-1);inv.set(10,ITEM);
            assertNotNull(o.render(g));assertEquals(Inventory.bounds(10),o.getRenderedBounds());
            assertEquals(Integer.valueOf(2),marker.getAnchorItemSlot()); // saved selection, not runtime slot
        }finally{g.dispose();}
        Gson gson=new com.google.gson.GsonBuilder()
            .registerTypeAdapter(Color.class,(com.google.gson.JsonSerializer<Color>)(c,t,ctx)->new com.google.gson.JsonPrimitive(c.getRGB()))
            .registerTypeAdapter(Color.class,(com.google.gson.JsonDeserializer<Color>)(j,t,ctx)->new Color(j.getAsInt(),true)).create();
        ScreenMarker restored=gson.fromJson(gson.toJson(marker),ScreenMarker.class);
        assertEquals(Integer.valueOf(ITEM),restored.getAnchorItemId());
        assertEquals(Integer.valueOf(2),restored.getAnchorItemSlot());assertTrue(restored.hasValidItemAnchor());
    }

    @Test public void rightAttachUsesItemTrackingAndOutsideRightClickCancels() throws Exception {
        DynamicMarkersPlugin plugin=attachmentPlugin();Inventory inv=new Inventory();
        inv.set(4,ITEM);ScreenMarkerOverlay o=fixedMarker(plugin,inv);
        ScreenMarkerMouseListener listener=new ScreenMarkerMouseListener(plugin);
        assertTrue(plugin.beginWidgetAttachment(o));selectInventory(plugin,inv,4);
        MouseEvent click=press(MouseEvent.BUTTON3,0,inv.center(4));listener.mousePressed(click);
        assertTrue(click.isConsumed());assertTrue(plugin.isAttachingWidget());assertFalse(o.getMarker().isAnchored());
        listener.mousePressed(press(MouseEvent.BUTTON3,0,new Point(1,1)));
        assertFalse(plugin.isCreatingScreenMarker());assertFalse(o.getMarker().isAnchored());
        assertTrue(plugin.beginWidgetAttachment(o));selectInventory(plugin,inv,4);
        listener.mousePressed(press(MouseEvent.BUTTON3,0,inv.center(4)));plugin.finishCreation(false);
        assertEquals(Integer.valueOf(ITEM),o.getMarker().getAnchorItemId());assertEquals(Integer.valueOf(4),o.getMarker().getAnchorItemSlot());
    }

    @Test public void shiftAttachPreservesExplicitSlotFollowing() throws Exception {
        DynamicMarkersPlugin plugin=attachmentPlugin();Inventory inv=new Inventory();
        inv.set(2,ITEM);ScreenMarkerOverlay o=fixedMarker(plugin,inv);
        assertTrue(plugin.beginWidgetAttachment(o));selectInventory(plugin,inv,2);
        ScreenMarkerMouseListener listener=new ScreenMarkerMouseListener(plugin);
        listener.mousePressed(press(MouseEvent.BUTTON1,0,inv.center(2)));
        listener.mousePressed(press(MouseEvent.BUTTON1,MouseEvent.SHIFT_DOWN_MASK,inv.center(2)));
        plugin.finishCreation(false);
        assertNull(o.getMarker().getAnchorItemId());
        assertEquals(Integer.valueOf(InterfaceID.Inventory.ITEMS),o.getMarker().getAnchorWidget());
        assertEquals(2,o.getMarker().getAnchorChild());
        Graphics2D g=new BufferedImage(400,400,BufferedImage.TYPE_INT_ARGB).createGraphics();
        try{
            assertNotNull(o.render(g));assertEquals(Inventory.bounds(2),o.getRenderedBounds());
            inv.set(2,-1);inv.set(5,ITEM);
            assertNotNull(o.render(g));assertEquals(Inventory.bounds(2),o.getRenderedBounds());
        }finally{g.dispose();}
    }

    @Test public void reattachingSameItemTypeReseedsTrackerToNewSelectedCopy() throws Exception {
        DynamicMarkersPlugin plugin=attachmentPlugin();Inventory inv=new Inventory();
        inv.set(2,ITEM);inv.set(7,ITEM);ScreenMarkerOverlay o=fixedMarker(plugin,inv);
        assertTrue(plugin.beginWidgetAttachment(o));selectInventory(plugin,inv,2);
        assertTrue(plugin.pickItemForAttachment(inv.center(2)));plugin.finishCreation(false);
        Graphics2D g=new BufferedImage(400,400,BufferedImage.TYPE_INT_ARGB).createGraphics();
        try{
            assertNotNull(o.render(g));assertEquals(Inventory.bounds(2),o.getRenderedBounds());
            // Simulate detach without requiring the RuneLite OverlayManager.
            o.getMarker().setAnchorItemId(null);o.getMarker().setAnchorItemSlot(null);o.enableManualPlacement();
            assertTrue(plugin.beginWidgetAttachment(o));selectInventory(plugin,inv,7);
            assertTrue(plugin.pickItemForAttachment(inv.center(7)));plugin.finishCreation(false);
            assertNotNull(o.render(g));assertEquals(Inventory.bounds(7),o.getRenderedBounds());
        }finally{g.dispose();}
    }

}
