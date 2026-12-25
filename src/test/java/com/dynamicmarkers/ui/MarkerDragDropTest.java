package com.dynamicmarkers.ui;

import com.dynamicmarkers.*;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import static org.junit.Assert.*;

public class MarkerDragDropTest {
    private static ScreenMarkerOverlay overlay(ScreenMarker marker) throws Exception {
        java.lang.reflect.Constructor<ScreenMarkerOverlay> constructor =
            ScreenMarkerOverlay.class.getDeclaredConstructor(ScreenMarker.class, net.runelite.api.Client.class);
        constructor.setAccessible(true);
        return constructor.newInstance(marker, null);
    }
    @Test public void localMovePreservesIdentityLocationRulesAndVisibility() throws Exception {
        AtomicInteger saves = new AtomicInteger();
        DynamicMarkersPlugin plugin = new DynamicMarkersPlugin() {
            @Override public void updateConfig() { saves.incrementAndGet(); }
        };
        MarkerGroup first=plugin.createGroup("Inventory"), second=plugin.createGroup("Magic");
        first.setCondition(GroupCondition.INVENTORY);
        ScreenMarker m=new ScreenMarker(1,"Marker",3,Color.GREEN,Color.BLUE,true,false);
        m.setAnchorWidget(12345);
        m.getRules().add(new TriggerEngine.Rule());
        m.setRuntimeFill(Color.RED);
        ScreenMarkerOverlay overlay=overlay(m);
        overlay.setPreferredLocation(new Point(10,20));overlay.setPreferredSize(new Dimension(30,40));
        plugin.getScreenMarkers().add(overlay);
        MarkerDragDrop.Payload payload=new MarkerDragDrop.Payload(plugin,m);
        Transferable t=MarkerDragDrop.transferable(payload);
        assertTrue(t.isDataFlavorSupported(MarkerDragDrop.FLAVOR));
        assertFalse(t.isDataFlavorSupported(DataFlavor.stringFlavor));
        assertSame(payload,t.getTransferData(MarkerDragDrop.FLAVOR));
        int before=saves.get();
        assertTrue(MarkerDragDrop.move(plugin,payload,first.getId()));
        assertEquals(Long.valueOf(first.getId()),m.getGroupId());
        assertFalse(m.isGroupActive());
        assertFalse(MarkerDragDrop.move(plugin,payload,first.getId()));
        assertTrue(MarkerDragDrop.move(plugin,payload,second.getId()));
        assertTrue(m.isGroupActive());
        assertTrue(MarkerDragDrop.move(plugin,payload,null));
        assertEquals(before+3,saves.get());
        assertNull(m.getGroupId());assertSame(m,plugin.find(1));
        assertSame(overlay,plugin.getScreenMarkers().get(0));
        assertEquals(new Point(10,20),overlay.getPreferredLocation());
        assertEquals(new Dimension(30,40),overlay.getPreferredSize());
        assertEquals(Integer.valueOf(12345),m.getAnchorWidget());
        assertEquals(1,m.getRules().size());assertEquals(Color.RED,m.getRuntimeFill());
        assertTrue(m.isRuntimeVisible());
    }
    @Test public void rejectsStaleForeignMissingGroupAndCreationTimeMoves() throws Exception {
        DynamicMarkersPlugin plugin=new DynamicMarkersPlugin(){@Override public void updateConfig(){}};
        MarkerGroup group=plugin.createGroup("Group");
        ScreenMarker m=new ScreenMarker(1,"Marker",3,Color.GREEN,Color.BLUE,true,false);
        ScreenMarkerOverlay overlay=overlay(m);
        plugin.getScreenMarkers().add(overlay);
        MarkerDragDrop.Payload payload=new MarkerDragDrop.Payload(plugin,m);
        assertFalse(MarkerDragDrop.move(plugin,payload,1234L));
        assertFalse(MarkerDragDrop.move(new DynamicMarkersPlugin(),payload,null));
        assertTrue(plugin.beginMarkerCreation(group.getId()));
        assertFalse(MarkerDragDrop.move(plugin,payload,group.getId()));
        plugin.finishCreation(true);
        plugin.getScreenMarkers().clear();
        assertFalse(MarkerDragDrop.move(plugin,payload,group.getId()));
        assertNull(m.getGroupId());
    }
}
