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
}
