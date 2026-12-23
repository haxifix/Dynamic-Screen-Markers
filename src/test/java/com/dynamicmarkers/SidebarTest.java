package com.dynamicmarkers;
import com.dynamicmarkers.ui.DynamicMarkersPluginPanel;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.ArrayList;
import javax.swing.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class SidebarTest {
    private static void descendants(Component c,List<Component> out){
        out.add(c);
        if(c instanceof Container) for(Component child:((Container)c).getComponents())descendants(child,out);
    }
    private static void layout(Component c){
        if(c instanceof Container){((Container)c).doLayout();for(Component child:((Container)c).getComponents())layout(child);}
    }
    @Test public void nativeMarkerCardsContainExpandableRuleTrees() throws Exception {
        SwingUtilities.invokeAndWait(()->{
            DynamicMarkersPlugin plugin=new DynamicMarkersPlugin();
            ScreenMarker a=new ScreenMarker(1,"First",3,Color.GREEN,new Color(0,true),true,false);
            TriggerEngine.Rule rule=new TriggerEngine.Rule();TriggerEngine.Effect effect=new TriggerEngine.Effect();effect.target=1;
            rule.effects.add(effect);a.getRules().add(rule);
            plugin.getScreenMarkers().add(new ScreenMarkerOverlay(a,null));
            DynamicMarkersPluginPanel panel=new DynamicMarkersPluginPanel(plugin);
            panel.rebuild();panel.setSize(225,700);layout(panel);
            List<Component> all=new ArrayList<>();descendants(panel,all);
            JLabel chevron=(JLabel)all.stream().filter(c->c instanceof JLabel&&"Expand/collapse triggers and effects".equals(((JLabel)c).getToolTipText())).findFirst().get();
            Component tree=all.stream().filter(c->c.getClass().getSimpleName().equals("TriggerTreePanel")).findFirst().get();
            assertFalse(tree.isVisible());
            assertTrue(chevron.getWidth()>0);
            chevron.dispatchEvent(new MouseEvent(chevron,MouseEvent.MOUSE_PRESSED,System.currentTimeMillis(),0,2,2,1,false));
            assertTrue(tree.isVisible());assertTrue(panel.isExpanded(1));
            assertTrue(all.stream().anyMatch(c->c instanceof JButton&&"+ Effect".equals(((JButton)c).getText())));
            chevron.dispatchEvent(new MouseEvent(chevron,MouseEvent.MOUSE_PRESSED,System.currentTimeMillis(),0,2,2,1,false));
            assertFalse(tree.isVisible());assertFalse(panel.isExpanded(1));
        });
    }
}
