package com.dynamicmarkers;

import com.dynamicmarkers.ui.DynamicMarkersPluginPanel;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.lang.reflect.*;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;
import net.runelite.api.Client;
import net.runelite.api.widgets.Widget;
import org.junit.Test;
import static org.junit.Assert.*;

public class WidgetAttachmentTest {
    private static final int WIDGET_ID=123456;
    private static final Rectangle BOX=new Rectangle(80,90,32,32);
    private static class TestPlugin extends DynamicMarkersPlugin {
        int saves;
        @Override public void updateConfig(){saves++;}
        @Override void saveMarkerPlacement(ScreenMarkerOverlay o){}
    }
    private static void inject(DynamicMarkersPlugin plugin,String field,Object value) throws Exception {
        Field f=DynamicMarkersPlugin.class.getDeclaredField(field);f.setAccessible(true);f.set(plugin,value);
    }
    private TestPlugin plugin() throws Exception {
        TestPlugin p=new TestPlugin();
        Constructor<ScreenMarkerCreationOverlay> c=ScreenMarkerCreationOverlay.class.getDeclaredConstructor(DynamicMarkersPlugin.class);
        c.setAccessible(true);inject(p,"overlay",c.newInstance(p));
        return p;
    }
    private ScreenMarkerOverlay addMarker(TestPlugin p,Client client){
        ScreenMarker m=new ScreenMarker(11,"Existing",4,Color.CYAN,Color.RED,false,true);
        m.getRules().add(new TriggerEngine.Rule());
        ScreenMarkerOverlay o=new ScreenMarkerOverlay(m,client);
        o.setPreferredLocation(new Point(21,31));o.setPreferredSize(new Dimension(40,50));
        p.getScreenMarkers().add(o);return o;
    }
    private void select(TestPlugin p,int child){
        p.setSelectedWidgetId(WIDGET_ID);p.setSelectedWidgetChild(child);p.setSelectedWidgetBounds(BOX);
    }
    private MouseEvent press(int button,int x,int y){
        return new MouseEvent(new JPanel(),MouseEvent.MOUSE_PRESSED,1,0,x,y,1,false,button);
    }
    @Test public void attachesExistingMarkerWithoutReplacingOrChangingItsRules() throws Exception {
        TestPlugin p=plugin();
        ScreenMarkerOverlay o=addMarker(p,null);ScreenMarker m=o.getMarker();
        MarkerGroup group=p.createGroup("Group");p.moveMarkers(java.util.Collections.singletonList(m),group.getId());
        TriggerEngine.Rule original=m.getRules().get(0);
        assertTrue(p.beginWidgetAttachment(o));assertEquals(Long.valueOf(group.getId()),p.getCreationGroupId());
        assertFalse(p.beginMarkerCreation(null));
        select(p,4);ScreenMarkerMouseListener listener=new ScreenMarkerMouseListener(p);
        MouseEvent click=press(MouseEvent.BUTTON1,85,95);listener.mousePressed(click);
        assertTrue(click.isConsumed());assertSame(m,p.getCurrentMarker());assertFalse(m.isAnchored());
        p.resizeMarker(new Point(500,500));assertFalse(p.isDrawingScreenMarker());
        int saves=p.saves;p.finishCreation(false);
        assertFalse(p.isCreatingScreenMarker());assertFalse(p.isAttachingWidget());
        assertEquals(saves+1,p.saves);
        assertEquals(1,p.getScreenMarkers().size());assertSame(o,p.getScreenMarkers().get(0));
        assertEquals(Integer.valueOf(WIDGET_ID),m.getAnchorWidget());assertEquals(4,m.getAnchorChild());
        assertEquals(21,m.getFallbackX());assertEquals(31,m.getFallbackY());
        assertEquals(40,m.getFallbackWidth());assertEquals(50,m.getFallbackHeight());
        assertSame(original,m.getRules().get(0));assertEquals("Existing",m.getName());
        assertEquals(Long.valueOf(group.getId()),m.getGroupId());assertFalse(m.isRuntimeVisible());
        assertEquals(Color.CYAN,m.getColor());assertEquals(Color.RED,m.getFill());
        assertFalse(o.isMovable());assertFalse(o.isResizable());
        assertFalse(p.beginWidgetAttachment(o)); // must detach first
    }
    @Test public void blankSpaceAndCancelDoNotChangeExistingMarker() throws Exception {
        TestPlugin p=plugin();ScreenMarkerOverlay o=addMarker(p,null);
        assertTrue(p.beginWidgetAttachment(o));select(p,-1);
        ScreenMarkerMouseListener listener=new ScreenMarkerMouseListener(p);
        listener.mousePressed(press(MouseEvent.BUTTON1,1,1));assertNull(p.getCurrentMarker());
        p.finishCreation(false);assertFalse(o.getMarker().isAnchored());assertEquals(0,p.saves);
        assertTrue(p.beginWidgetAttachment(o));select(p,3);
        listener.mousePressed(press(MouseEvent.BUTTON1,90,99));assertNotNull(p.getCurrentMarker());
        MouseEvent cancel=press(MouseEvent.BUTTON3,90,99);listener.mousePressed(cancel);
        assertTrue(cancel.isConsumed());assertFalse(p.isCreatingScreenMarker());assertFalse(o.getMarker().isAnchored());
        assertTrue(o.isMovable());assertEquals(0,p.saves);assertEquals(1,p.getScreenMarkers().size());
        assertEquals(new Point(21,31),o.getPreferredLocation());assertEquals(new Dimension(40,50),o.getPreferredSize());
        assertTrue(p.beginMarkerCreation(null));p.finishCreation(true);
    }
    @Test public void attachmentFollowsMovementAndPreservesWidgetIdInSavedData() throws Exception {
        TestPlugin p=plugin();
        Rectangle moving=new Rectangle(BOX);
        Widget child=(Widget)Proxy.newProxyInstance(Widget.class.getClassLoader(),new Class<?>[]{Widget.class},(proxy,method,args)->{
            if(method.getName().equals("getBounds"))return new Rectangle(moving);
            if(method.getName().equals("isHidden"))return false;
            return null;
        });
        Widget root=(Widget)Proxy.newProxyInstance(Widget.class.getClassLoader(),new Class<?>[]{Widget.class},(proxy,method,args)->{
            if(method.getName().equals("getChild"))return child;
            return null;
        });
        Client client=(Client)Proxy.newProxyInstance(Client.class.getClassLoader(),new Class<?>[]{Client.class},(proxy,method,args)->{
            if(method.getName().equals("getWidget"))return root;
            return null;
        });
        ScreenMarkerOverlay o=addMarker(p,client);o.getMarker().setVisible(true);
        assertTrue(p.beginWidgetAttachment(o));select(p,3);p.pickWidgetForAttachment(new Point(90,99));p.finishCreation(false);
        Graphics2D g=new BufferedImage(400,400,BufferedImage.TYPE_INT_ARGB).createGraphics();
        try {
            assertNotNull(o.render(g));assertEquals(BOX,o.getRenderedBounds());
            moving.setLocation(120,150);
            assertNotNull(o.render(g));assertEquals(moving,o.getRenderedBounds());
        } finally {g.dispose();}
        // Existing anchor persistence format is shared with newly attached markers.
        com.google.gson.Gson gson=new com.google.gson.GsonBuilder()
            .registerTypeAdapter(Color.class,(com.google.gson.JsonSerializer<Color>)(src,t,c)->new com.google.gson.JsonPrimitive(src.getRGB()))
            .registerTypeAdapter(Color.class,(com.google.gson.JsonDeserializer<Color>)(json,t,c)->new Color(json.getAsInt(),true)).create();
        ScreenMarker restored=gson.fromJson(gson.toJson(o.getMarker()),ScreenMarker.class);
        assertEquals(Integer.valueOf(WIDGET_ID),restored.getAnchorWidget());
        assertEquals(3,restored.getAnchorChild());assertEquals(21,restored.getFallbackX());
    }
    private static void descendants(Component c,List<Component> out){
        out.add(c);if(c instanceof Container)for(Component child:((Container)c).getComponents())descendants(child,out);
    }
    @Test public void sidebarOffersAttachAndChangesToDetachAfterConfirmation() throws Exception {
        TestPlugin p=plugin();ScreenMarkerOverlay o=addMarker(p,null);
        SwingUtilities.invokeAndWait(()->{
            try {
                DynamicMarkersPluginPanel panel=new DynamicMarkersPluginPanel(p);inject(p,"pluginPanel",panel);
                panel.setExpanded(o.getMarker().getId(),true);panel.rebuild();
                List<Component> all=new ArrayList<>();descendants(panel,all);
                assertTrue(all.stream().anyMatch(c->c instanceof JLabel&&"Follow widget".equals(((JLabel)c).getText())));
                JButton attach=(JButton)all.stream().filter(c->c instanceof JButton&&"Attach".equals(((JButton)c).getText())).findFirst().get();
                attach.doClick();assertTrue(p.isAttachingMarker(o));assertTrue(panel.getCreationPanel().isVisible());
                select(p,-1);p.pickWidgetForAttachment(new Point(90,99));p.completeSelection();p.finishCreation(false);
                all.clear();descendants(panel,all);
                assertTrue(all.stream().anyMatch(c->c instanceof JLabel&&"Following widget".equals(((JLabel)c).getText())));
                assertTrue(all.stream().anyMatch(c->c instanceof JButton&&"Detach".equals(((JButton)c).getText())));
                assertFalse(all.stream().anyMatch(c->c instanceof JButton&&"Attach".equals(((JButton)c).getText())));
                assertFalse(panel.getCreationPanel().isVisible());assertTrue(panel.isExpanded(o.getMarker().getId()));
                JButton detach=(JButton)all.stream().filter(c->c instanceof JButton&&"Detach".equals(((JButton)c).getText())).findFirst().get();
                detach.doClick();assertFalse(o.getMarker().isAnchored());assertTrue(o.isMovable());assertTrue(o.isResizable());
                assertEquals(new Point(21,31),o.getPreferredLocation());assertEquals(new Dimension(40,50),o.getPreferredSize());
                all.clear();descendants(panel,all);
                assertTrue(all.stream().anyMatch(c->c instanceof JLabel&&"Follow widget".equals(((JLabel)c).getText())));
                assertTrue(all.stream().anyMatch(c->c instanceof JButton&&"Attach".equals(((JButton)c).getText())));
            }catch(Exception e){throw new RuntimeException(e);}
        });
    }
}
