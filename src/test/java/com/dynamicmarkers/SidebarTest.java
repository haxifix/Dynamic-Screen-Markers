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
    @Test public void waitAndFillEditorsExposeOnlyRelevantParameters() throws Exception {
        SwingUtilities.invokeAndWait(()->{
            DynamicMarkersPlugin plugin=new DynamicMarkersPlugin(){
                @Override public void updateConfig(){}
            };
            ScreenMarker a=new ScreenMarker(1,"First",3,Color.GREEN,new Color(0,true),true,false);
            TriggerEngine.Rule r=new TriggerEngine.Rule();
            TriggerEngine.Effect wait=new TriggerEngine.Effect();wait.type=TriggerEngine.EffectType.WAIT;wait.ticks=3;
            TriggerEngine.Effect fill=new TriggerEngine.Effect();fill.type=TriggerEngine.EffectType.FILL_COLOR;fill.target=1;fill.color=0x4b123456;
            r.effects.add(wait);r.effects.add(fill);a.getRules().add(r);
            plugin.getScreenMarkers().add(new ScreenMarkerOverlay(a,null));
            DynamicMarkersPluginPanel panel=new DynamicMarkersPluginPanel(plugin);
            panel.setExpanded(1,true);panel.rebuild();
            List<Component> all=new ArrayList<>();descendants(panel,all);
            JSpinner ticks=(JSpinner)all.stream().filter(c->c instanceof JSpinner&&
                "Wait this many game ticks before the next effect".equals(((JSpinner)c).getToolTipText())).findFirst().get();
            JSpinner opacity=(JSpinner)all.stream().filter(c->c instanceof JSpinner&&
                "0 = transparent, 255 = opaque".equals(((JSpinner)c).getToolTipText())).findFirst().get();
            assertEquals(3,ticks.getValue());assertEquals(75,opacity.getValue());
            assertEquals(1,all.stream().filter(c->c instanceof JComboBox&&
                "Target marker".equals(((JComboBox<?>)c).getToolTipText())).count());
            ticks.setValue(5);opacity.setValue(128);
            assertEquals(5,wait.ticks);assertEquals(0x80123456,fill.color);
        });
    }
}
