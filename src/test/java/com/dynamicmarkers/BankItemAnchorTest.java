package com.dynamicmarkers;

import com.dynamicmarkers.ui.DynamicMarkersPluginPanel;
import com.google.gson.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.awt.event.MouseEvent;
import java.lang.reflect.*;
import java.util.Arrays;
import javax.swing.*;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.widgets.Widget;
import org.junit.Test;
import static org.junit.Assert.*;

public class BankItemAnchorTest {
    private static final int ITEM=4151,OTHER=995;
    private static class Bank {
        final int[] ids=new int[120],sprites=new int[120],inv=new int[28];
        final boolean[] filtered=new boolean[120];
        final Rectangle[] bankBounds=new Rectangle[120];
        final Rectangle viewport=new Rectangle(40,50,250,160);
        boolean open=true;
        int scroll;
        Point mouse;
        final Client client;
        Bank(){
            Arrays.fill(ids,-1);Arrays.fill(sprites,-1);Arrays.fill(inv,-1);
            for(int i=0;i<bankBounds.length;i++) bankBounds[i]=new Rectangle(60+(i%8)*28,70+(i/8)*30,24,24);
            Widget[] bankSlots=new Widget[ids.length],normalSlots=new Widget[28],sideSlots=new Widget[28];
            for(int i=0;i<ids.length;i++){
                final int slot=i;
                bankSlots[i]=widget((p,m,a)->{
                    switch(m.getName()){
                        case "isHidden":return !open||filtered[slot];
                        case "getItemId":return sprites[slot];
                        case "getBounds":return bankBox(slot);
                        default:return null;
                    }
                });
            }
            for(int i=0;i<28;i++){
                final int slot=i;
                normalSlots[i]=widget((p,m,a)->{
                    switch(m.getName()){
                        case "isHidden":return open;
                        case "getItemId":return inv[slot];
                        case "getBounds":return invBox(slot,false);
                        default:return null;
                    }
                });
                sideSlots[i]=widget((p,m,a)->{
                    switch(m.getName()){
                        case "isHidden":return !open;
                        case "getItemId":return inv[slot];
                        case "getBounds":return invBox(slot,true);
                        default:return null;
                    }
                });
            }
            Widget bankRoot=widget((p,m,a)->{
                switch(m.getName()){
                    case "isHidden":return !open;
                    case "getBounds":return new Rectangle(viewport);
                    case "getChild":return bankSlots[(Integer)a[0]];
                    default:return null;
                }
            });
            Widget outer=widget((p,m,a)->m.getName().equals("isHidden")?!open:m.getName().equals("getBounds")?new Rectangle(viewport):null);
            Widget normal=widget((p,m,a)->m.getName().equals("isHidden")?open:m.getName().equals("getChild")?normalSlots[(Integer)a[0]]:null);
            Widget side=widget((p,m,a)->m.getName().equals("isHidden")?!open:m.getName().equals("getChild")?sideSlots[(Integer)a[0]]:null);
            ItemContainer bankContainer=container(ids),invContainer=container(inv);
            client=(Client)Proxy.newProxyInstance(Client.class.getClassLoader(),new Class<?>[]{Client.class},(p,m,a)->{
                if(m.getName().equals("getGameState"))return GameState.LOGGED_IN;
                if(m.getName().equals("isMenuOpen"))return false;
                if(m.getName().equals("getMenuEntries"))return new net.runelite.api.MenuEntry[0];
                if(m.getName().equals("getMouseCanvasPosition"))return mouse==null?null:new net.runelite.api.Point(mouse.x,mouse.y);
                if(m.getName().equals("getItemContainer"))return a[0].equals(InventoryID.BANK)?bankContainer:a[0].equals(InventoryID.INV)?invContainer:null;
                if(m.getName().equals("getWidget")){
                    if(a[0].equals(InterfaceID.Bankmain.ITEMS))return bankRoot;
                    if(a[0].equals(InterfaceID.Bankmain.ITEMS_CONTAINER))return outer;
                    if(a[0].equals(InterfaceID.Bankside.ITEMS))return side;
                    if(a[0].equals(InterfaceID.Inventory.ITEMS))return normal;
                }
                return null;
            });
        }
        static Widget widget(InvocationHandler handler){return (Widget)Proxy.newProxyInstance(Widget.class.getClassLoader(),new Class<?>[]{Widget.class},handler);}
        static ItemContainer container(int[] ids){
            return (ItemContainer)Proxy.newProxyInstance(ItemContainer.class.getClassLoader(),new Class<?>[]{ItemContainer.class},(p,m,a)->{
                if(!m.getName().equals("getItems"))return null;
                Item[] result=new Item[ids.length];
                for(int i=0;i<ids.length;i++)result[i]=new Item(ids[i],ids[i]<0?0:1);
                return result;
            });
        }
        void set(int slot,int id){ids[slot]=id;sprites[slot]=id;}
        Rectangle bankBox(int slot){Rectangle b=new Rectangle(bankBounds[slot]);b.translate(0,-scroll);return b;}
        Rectangle invBox(int slot,boolean bankSide){return new Rectangle((bankSide?330:410)+(slot%4)*30,50+(slot/4)*30,24,24);}
        Point center(Rectangle b){return new Point(b.x+b.width/2,b.y+b.height/2);}
    }

    @Test public void bankSelectionAndTrackingFollowContainerIdsAndScrollClipping(){
        Bank bank=new Bank();bank.set(42,ITEM);bank.scroll=100;bank.inv[2]=ITEM;
        Rectangle initial=bank.bankBox(42);assertTrue(bank.viewport.contains(initial));
        InventoryItemAnchor.Selection selected=InventoryItemAnchor.at(InventoryItemAnchor.visibleSelections(bank.client),bank.center(initial));
        assertNotNull(selected);assertTrue(selected.bank);assertEquals(42,selected.slot);
        ScreenMarker marker=new ScreenMarker(1,"Bank item",3,Color.GREEN,new Color(0,true),true,false);
        marker.setAnchorItemBank(true);marker.setAnchorItemId(ITEM);marker.setAnchorItemSlot(42);
        assertTrue(marker.hasValidItemAnchor());
        ScreenMarkerOverlay overlay=new ScreenMarkerOverlay(marker,bank.client);
        Graphics2D g=new BufferedImage(600,400,BufferedImage.TYPE_INT_ARGB).createGraphics();
        try {
            assertNotNull(overlay.render(g));assertEquals(initial,overlay.getRenderedBounds());
            bank.set(42,OTHER);bank.set(43,ITEM);
            assertNotNull(overlay.render(g));assertEquals(bank.bankBox(43),overlay.getRenderedBounds());
            bank.scroll+=20;assertNotNull(overlay.render(g));assertEquals(bank.bankBox(43),overlay.getRenderedBounds());
            // A partially visible row is clipped to the bank's viewing rectangle.
            bank.scroll=181;
            Rectangle partial=bank.bankBox(43).intersection(bank.viewport);
            assertFalse(partial.isEmpty());assertTrue(partial.height<24);
            assertNotNull(overlay.render(g));assertEquals(partial,overlay.getRenderedBounds());
            bank.scroll=1000;assertNull(overlay.render(g));assertTrue(overlay.getRenderedBounds().isEmpty());
            bank.scroll=100;bank.filtered[43]=true;assertNull(overlay.render(g));bank.filtered[43]=false;
            bank.sprites[43]=OTHER;assertNull(overlay.render(g));bank.sprites[43]=ITEM;
            bank.open=false;assertNull(overlay.render(g)); // same ID in inventory must not steal bank marker
            bank.open=true;assertNotNull(overlay.render(g));assertEquals(bank.bankBox(43),overlay.getRenderedBounds());
            assertEquals(Integer.valueOf(42),marker.getAnchorItemSlot());
            bank.set(43,-1);assertNull(overlay.render(g));
        }finally{g.dispose();}
    }

    @Test public void inventoryItemUsesBankSideWidgetWhileBankIsOpen(){
        Bank bank=new Bank();bank.inv[3]=ITEM;bank.set(1,ITEM);
        InventoryItemAnchor.Selection s=InventoryItemAnchor.at(InventoryItemAnchor.visibleSelections(bank.client),bank.center(bank.invBox(3,true)));
        assertNotNull(s);assertFalse(s.bank);assertEquals(3,s.slot);
        ScreenMarker m=new ScreenMarker(2,"Inventory",3,Color.GREEN,new Color(0,true),true,false);
        m.setAnchorItemId(ITEM);m.setAnchorItemSlot(3);assertTrue(m.hasValidItemAnchor());
        ScreenMarkerOverlay overlay=new ScreenMarkerOverlay(m,bank.client);
        Graphics2D g=new BufferedImage(600,400,BufferedImage.TYPE_INT_ARGB).createGraphics();
        try{
            assertNotNull(overlay.render(g));assertEquals(bank.invBox(3,true),overlay.getRenderedBounds());
            bank.inv[3]=-1;bank.inv[7]=ITEM;
            assertNotNull(overlay.render(g));assertEquals(bank.invBox(7,true),overlay.getRenderedBounds());
            bank.open=false;assertNotNull(overlay.render(g));assertEquals(bank.invBox(7,false),overlay.getRenderedBounds());
        }finally{g.dispose();}
    }

    @Test public void hoverHighlightUsesVisibleBankItemEvenWithoutMenuEntry()throws Exception{
        Bank bank=new Bank();bank.set(42,ITEM);bank.scroll=100;bank.mouse=bank.center(bank.bankBox(42));
        DynamicMarkersPlugin plugin=new DynamicMarkersPlugin();
        assertTrue(plugin.beginMarkerCreation(null));
        Constructor<ScreenMarkerWidgetHighlightOverlay> c=ScreenMarkerWidgetHighlightOverlay.class.getDeclaredConstructor(DynamicMarkersPlugin.class,Client.class);
        c.setAccessible(true);
        ScreenMarkerWidgetHighlightOverlay overlay=c.newInstance(plugin,bank.client);
        BufferedImage image=new BufferedImage(600,400,BufferedImage.TYPE_INT_ARGB);
        Graphics2D g=image.createGraphics();
        try{overlay.render(g);}finally{g.dispose();}
        Rectangle b=bank.bankBox(42);assertEquals(Color.GREEN.getRGB(),image.getRGB(b.x,b.y));
        plugin.finishCreation(true);
    }

    private static void inject(DynamicMarkersPlugin p,String field,Object value)throws Exception{
        Field f=DynamicMarkersPlugin.class.getDeclaredField(field);f.setAccessible(true);f.set(p,value);
    }
    @Test public void checkboxCreationAndAttachSaveBankSourceAndDetachClearsIt()throws Exception{
        SwingUtilities.invokeAndWait(()->{
            try{
                Bank bank=new Bank();bank.set(42,ITEM);bank.scroll=100;
                Point point=bank.center(bank.bankBox(42));
                DynamicMarkersPlugin plugin=new DynamicMarkersPlugin(){
                    @Override public void updateConfig(){}
                    @Override void saveMarkerPlacement(ScreenMarkerOverlay o){}
                    @Override void registerMarkerOverlay(ScreenMarkerOverlay o){}
                };
                Constructor<ScreenMarkerCreationOverlay> c=ScreenMarkerCreationOverlay.class.getDeclaredConstructor(DynamicMarkersPlugin.class);
                c.setAccessible(true);inject(plugin,"overlay",c.newInstance(plugin));inject(plugin,"client",bank.client);
                DynamicMarkersPluginPanel panel=new DynamicMarkersPluginPanel(plugin);inject(plugin,"pluginPanel",panel);
                JCheckBox follow=(JCheckBox)Arrays.stream(panel.getCreationPanel().getComponents()).filter(x->x instanceof JCheckBox).findFirst().get();
                // Verify contrast of outlined unchecked icon and the checked state.
                assertEquals("Follow widget or item",follow.getText());
                assertNotNull(follow.getIcon());assertNotNull(follow.getSelectedIcon());
                BufferedImage image=new BufferedImage(16,16,BufferedImage.TYPE_INT_ARGB);
                Graphics2D g=image.createGraphics();follow.getIcon().paintIcon(follow,g,0,0);g.dispose();
                Color rim=new Color(image.getRGB(1,7),true);assertTrue(rim.getRed()>170&&rim.getAlpha()>200);
                g=image.createGraphics();follow.getSelectedIcon().paintIcon(follow,g,0,0);g.dispose();
                Color fill=new Color(image.getRGB(10,3),true);assertTrue(fill.getRed()>200&&fill.getGreen()>100&&fill.getBlue()<80);
                ScreenMarkerMouseListener listener=new ScreenMarkerMouseListener(plugin);
                panel.beginCreation(null);plugin.setInventorySelections(InventoryItemAnchor.visibleSelections(bank.client));
                listener.mousePressed(new MouseEvent(new JPanel(),MouseEvent.MOUSE_PRESSED,1,0,point.x,point.y,1,false,MouseEvent.BUTTON1));
                plugin.finishCreation(false);
                ScreenMarkerOverlay fixed=plugin.getScreenMarkers().get(0);
                assertFalse(fixed.getMarker().isAnchored());
                panel.beginAttachment(fixed);plugin.setInventorySelections(InventoryItemAnchor.visibleSelections(bank.client));
                listener.mousePressed(new MouseEvent(new JPanel(),MouseEvent.MOUSE_PRESSED,1,0,point.x,point.y,1,false,MouseEvent.BUTTON1));
                plugin.finishCreation(false);
                assertTrue(fixed.getMarker().isBankItemAnchor());assertEquals(Integer.valueOf(42),fixed.getMarker().getAnchorItemSlot());
                assertFalse(fixed.isMovable());
                plugin.detach(fixed);assertFalse(fixed.getMarker().isAnchored());assertNull(fixed.getMarker().getAnchorItemBank());
                panel.beginCreation(null);follow.setSelected(true);plugin.setInventorySelections(InventoryItemAnchor.visibleSelections(bank.client));
                listener.mousePressed(new MouseEvent(new JPanel(),MouseEvent.MOUSE_PRESSED,1,0,point.x,point.y,1,false,MouseEvent.BUTTON1));plugin.finishCreation(false);
                ScreenMarker created=plugin.getScreenMarkers().get(1).getMarker();
                assertTrue(created.isBankItemAnchor());assertEquals(Integer.valueOf(ITEM),created.getAnchorItemId());
                Gson gson=new GsonBuilder().registerTypeAdapter(Color.class,(JsonSerializer<Color>)(col,t,ctx)->new JsonPrimitive(col.getRGB()))
                    .registerTypeAdapter(Color.class,(JsonDeserializer<Color>)(j,t,ctx)->new Color(j.getAsInt(),true)).create();
                ScreenMarker loaded=gson.fromJson(gson.toJson(created),ScreenMarker.class);
                assertTrue(loaded.isBankItemAnchor());assertEquals(Integer.valueOf(42),loaded.getAnchorItemSlot());assertTrue(loaded.hasValidItemAnchor());
                loaded.setAnchorItemBank(null);assertFalse(loaded.hasValidItemAnchor()); // invalid legacy inventory slot
            }catch(Exception e){throw new RuntimeException(e);}
        });
    }
}
