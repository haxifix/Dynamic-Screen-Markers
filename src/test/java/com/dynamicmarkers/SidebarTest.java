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
    @Test public void idleTriggerHasEditableTickThresholdForUngroupedMarker() throws Exception {
        SwingUtilities.invokeAndWait(()->{
            DynamicMarkersPlugin plugin=new DynamicMarkersPlugin(){@Override public void updateConfig(){}};
            ScreenMarker marker=new ScreenMarker(1,"Idle marker",3,Color.GREEN,Color.BLUE,true,false);
            TriggerEngine.Rule rule=new TriggerEngine.Rule();marker.getRules().add(rule);
            plugin.getScreenMarkers().add(new ScreenMarkerOverlay(marker,null));
            DynamicMarkersPluginPanel panel=new DynamicMarkersPluginPanel(plugin);panel.setExpanded(1,true);panel.rebuild();
            List<Component> all=new ArrayList<>();descendants(panel,all);
            JComboBox<?> triggers=(JComboBox<?>)all.stream().filter(c->c instanceof JComboBox&&"Trigger".equals(((JComboBox<?>)c).getToolTipText())).findFirst().get();
            triggers.setSelectedItem(TriggerEngine.Trigger.PLAYER_IDLE);
            assertEquals(TriggerEngine.Trigger.PLAYER_IDLE,rule.trigger);
            all.clear();descendants(panel,all);
            JSpinner ticks=(JSpinner)all.stream().filter(c->c instanceof JSpinner&&
                "Fire once after this many consecutive player idle game ticks".equals(((JSpinner)c).getToolTipText())).findFirst().get();
            assertEquals(1,ticks.getValue());ticks.setValue(8);assertEquals(8,rule.getIdleTicks());
            JComboBox<?> updated=(JComboBox<?>)all.stream().filter(c->c instanceof JComboBox&&"Trigger".equals(((JComboBox<?>)c).getToolTipText())).findFirst().get();
            updated.setSelectedItem(TriggerEngine.Trigger.PLAYER_ACTIVE);
            assertEquals(TriggerEngine.Trigger.PLAYER_ACTIVE,rule.trigger);
            all.clear();descendants(panel,all);
            assertFalse(all.stream().anyMatch(c->c instanceof JSpinner&&
                "Fire once after this many consecutive player idle game ticks".equals(((JSpinner)c).getToolTipText())));
        });
    }
    @Test public void groupEffectChoosesGroupsAndRefreshesGroupCheckbox() throws Exception {
        SwingUtilities.invokeAndWait(()->{
            DynamicMarkersPlugin plugin=new DynamicMarkersPlugin(){@Override public void updateConfig(){}};
            MarkerGroup first=plugin.createGroup("First"),second=plugin.createGroup("Second");
            ScreenMarker marker=new ScreenMarker(1,"Marker",3,Color.GREEN,Color.BLUE,true,false);
            TriggerEngine.Rule rule=new TriggerEngine.Rule();TriggerEngine.Effect effect=new TriggerEngine.Effect();
            effect.target=1;rule.effects.add(effect);marker.getRules().add(rule);
            plugin.getScreenMarkers().add(new ScreenMarkerOverlay(marker,null));plugin.moveMarkers(java.util.Collections.singletonList(marker),first.getId());
            DynamicMarkersPluginPanel panel=new DynamicMarkersPluginPanel(plugin);panel.setExpanded(1,true);panel.rebuild();
            List<Component> all=new ArrayList<>();descendants(panel,all);
            JComboBox<?> types=(JComboBox<?>)all.stream().filter(c->c instanceof JComboBox&&((JComboBox<?>)c).getItemCount()>0
                &&((JComboBox<?>)c).getItemAt(0) instanceof TriggerEngine.EffectType).findFirst().get();
            types.setSelectedItem(TriggerEngine.EffectType.DISABLE_GROUP);
            assertEquals(first.getId(),effect.target);
            all.clear();descendants(panel,all);
            JComboBox<?> target=(JComboBox<?>)all.stream().filter(c->c instanceof JComboBox&&"Target group".equals(((JComboBox<?>)c).getToolTipText())).findFirst().get();
            assertEquals(2,target.getItemCount());target.setSelectedItem(second);assertEquals(second.getId(),effect.target);
            assertFalse(all.stream().anyMatch(c->c instanceof JComboBox&&"Target marker".equals(((JComboBox<?>)c).getToolTipText())));
            plugin.testRule(rule);panel.refreshGroupIndicators();
            assertTrue(first.isRuntimeEnabled());assertFalse(second.isRuntimeEnabled());
            List<JCheckBox> checkboxes=new ArrayList<>();
            for(Component c:all)if(c instanceof JCheckBox&&"Enable/disable entire group".equals(((JCheckBox)c).getToolTipText()))checkboxes.add((JCheckBox)c);
            assertEquals(2,checkboxes.size());assertTrue(checkboxes.get(0).isSelected());assertFalse(checkboxes.get(1).isSelected());
            checkboxes.get(1).doClick();assertTrue(second.isRuntimeEnabled());
            assertEquals(6,TriggerEngine.EffectType.options(false).length);
        });
    }
    @Test public void groupCardsContainMarkersAndCanCollapseWithoutChangingVisibility() throws Exception {
        SwingUtilities.invokeAndWait(()->{
            DynamicMarkersPlugin plugin=new DynamicMarkersPlugin(){@Override public void updateConfig(){}};
            ScreenMarker m=new ScreenMarker(1,"Inventory marker",3,Color.GREEN,new Color(0,true),true,false);
            plugin.getScreenMarkers().add(new ScreenMarkerOverlay(m,null));
            MarkerGroup group=plugin.createGroup("Inventory group");
            plugin.moveMarkers(java.util.Collections.singletonList(m),group.getId());
            DynamicMarkersPluginPanel panel=new DynamicMarkersPluginPanel(plugin);panel.rebuild();
            List<Component> all=new ArrayList<>();descendants(panel,all);
            Component groupCard=all.stream().filter(c->c.getClass().getSimpleName().equals("MarkerGroupPanel")).findFirst().get();
            List<Component> nested=new ArrayList<>();descendants(groupCard,nested);
            assertTrue(nested.stream().anyMatch(c->c.getClass().getSimpleName().equals("ScreenMarkerPanel")));
            JButton collapse=(JButton)nested.stream().filter(c->c instanceof JButton&&"Expand/collapse marker group".equals(((JButton)c).getToolTipText())).findFirst().get();
            collapse.doClick();assertTrue(panel.isGroupCollapsed(group.getId()));assertTrue(m.isRendered());
            collapse.doClick();assertFalse(panel.isGroupCollapsed(group.getId()));
            JComboBox<?> condition=(JComboBox<?>)nested.stream().filter(c->c instanceof JComboBox&&"Group activation condition".equals(((JComboBox<?>)c).getToolTipText())).findFirst().get();
            condition.setSelectedItem(GroupCondition.INVENTORY);
            assertEquals(GroupCondition.INVENTORY,group.getCondition());assertFalse(m.isRendered());assertTrue(m.isRuntimeVisible());
        });
    }
    @Test public void groupedPlusExpandsDestinationAndGlobalCreationIsUngrouped() throws Exception {
        SwingUtilities.invokeAndWait(()->{
            DynamicMarkersPlugin plugin=new DynamicMarkersPlugin(){@Override public void updateConfig(){}};
            MarkerGroup group=plugin.createGroup("Inventory");
            group.setCondition(GroupCondition.INVENTORY);
            DynamicMarkersPluginPanel panel=new DynamicMarkersPluginPanel(plugin);
            panel.setGroupCollapsed(group.getId(),true);panel.rebuild();
            List<Component> all=new ArrayList<>();descendants(panel,all);
            JButton plus=(JButton)all.stream().filter(c->c instanceof JButton&&"Add a marker to Inventory".equals(((JButton)c).getToolTipText())).findFirst().get();
            assertTrue(plus.isEnabled());
            assertFalse(all.stream().anyMatch(c->c instanceof JButton&&"Move".equals(((JButton)c).getText())));
            JLabel ungrouped=(JLabel)all.stream().filter(c->c instanceof JLabel&&"Ungrouped".equals(((JLabel)c).getText())).findFirst().get();
            assertNotNull(ungrouped.getTransferHandler());
            plus.doClick();
            assertTrue(plugin.isCreatingScreenMarker());
            assertFalse(panel.isGroupCollapsed(group.getId()));
            assertEquals(Long.valueOf(group.getId()),plugin.getCreationGroupId());
            assertEquals(Long.valueOf(group.getId()),plugin.newMarkerForCreation().getGroupId());
            assertFalse(plugin.newMarkerForCreation().isGroupActive());
            assertFalse(plugin.beginMarkerCreation(null));
            all.clear();descendants(panel,all);
            Component card=all.stream().filter(c->c.getClass().getSimpleName().equals("MarkerGroupPanel")).findFirst().get();
            assertTrue(SwingUtilities.isDescendingFrom(panel.getCreationPanel(),card));
            assertTrue(panel.getCreationPanel().isVisible());
            plugin.finishCreation(true);panel.setCreation(false);
            assertNull(plugin.getCreationGroupId());
            assertFalse(panel.getCreationPanel().isVisible());
            panel.beginCreation(null);
            assertNull(plugin.newMarkerForCreation().getGroupId());
            assertFalse(SwingUtilities.isDescendingFrom(panel.getCreationPanel(),card));
            plugin.finishCreation(true);panel.setCreation(false);
        });
    }

    @Test public void groupHeaderIconsStayAvailableWhenCollapsedAndBankIsSelectable() throws Exception {
        SwingUtilities.invokeAndWait(()->{
            DynamicMarkersPlugin plugin=new DynamicMarkersPlugin(){@Override public void updateConfig(){}};
            MarkerGroup group=plugin.createGroup("Bank");
            DynamicMarkersPluginPanel panel=new DynamicMarkersPluginPanel(plugin);
            panel.setGroupCollapsed(group.getId(),true);panel.rebuild();panel.setSize(225,700);layout(panel);
            List<Component> all=new ArrayList<>();descendants(panel,all);
            JButton rename=(JButton)all.stream().filter(c->c instanceof JButton&&"Rename group".equals(((JButton)c).getToolTipText())).findFirst().get();
            JButton delete=(JButton)all.stream().filter(c->c instanceof JButton&&"Delete group, keep its markers".equals(((JButton)c).getToolTipText())).findFirst().get();
            JButton add=(JButton)all.stream().filter(c->c instanceof JButton&&"Add a marker to Bank".equals(((JButton)c).getToolTipText())).findFirst().get();
            assertNotNull(rename.getIcon());assertNotNull(delete.getIcon());
            assertTrue(rename.getText().isEmpty());assertTrue(delete.getText().isEmpty());
            assertSame(rename.getParent(),delete.getParent());assertSame(rename.getParent(),add.getParent());
            assertTrue(rename.getParent().isVisible());assertTrue(delete.getParent().isVisible());
            assertTrue(rename.getWidth()>0);assertTrue(delete.getWidth()>0);
            assertTrue(rename.getX()<delete.getX());assertTrue(delete.getX()<add.getX());
            JLabel name=(JLabel)all.stream().filter(c->c instanceof JLabel&&"Bank".equals(((JLabel)c).getText())).findFirst().get();
            assertSame(name.getParent(),rename.getParent());
            assertTrue(rename.getX()-(name.getX()+name.getWidth())<=4);
            assertTrue(name.getWidth()>0);
            assertTrue(delete.getX()+delete.getWidth()<=delete.getParent().getWidth());
            JComboBox<?> condition=(JComboBox<?>)all.stream().filter(c->c instanceof JComboBox&&"Group activation condition".equals(((JComboBox<?>)c).getToolTipText())).findFirst().get();
            assertEquals(7,condition.getItemCount());
            for(int i=0;i<condition.getItemCount();i++){
                String value=condition.getItemAt(i).toString().toLowerCase(java.util.Locale.ROOT);
                assertFalse(value.contains("skill"));assertFalse(value.contains("quest"));
            }
            condition.setSelectedItem(GroupCondition.BANK);assertEquals(GroupCondition.BANK,group.getCondition());
        });
    }

    @Test public void configurationDropdownLoadsSelectedPresetAndDisablesWhileDrawing() throws Exception {
        SwingUtilities.invokeAndWait(()->{
            java.util.concurrent.atomic.AtomicReference<String> active=new java.util.concurrent.atomic.AtomicReference<>("Bank");
            DynamicMarkersPlugin plugin=new DynamicMarkersPlugin(){
                @Override public List<String> getPresetNames(){return java.util.Arrays.asList("Bank","Inventory");}
                @Override public String getActivePreset(){return active.get();}
                @Override public boolean hasUnsavedPresetChanges(){return false;}
                @Override public void loadPreset(String name){active.set(name);}
            };
            DynamicMarkersPluginPanel panel=new DynamicMarkersPluginPanel(plugin);panel.rebuild();
            panel.setSize(225,700);layout(panel);
            List<Component> all=new ArrayList<>();descendants(panel,all);
            JComboBox<?> configurations=(JComboBox<?>)all.stream().filter(c->c instanceof JComboBox&&"Load a saved marker configuration".equals(((JComboBox<?>)c).getToolTipText())).findFirst().get();
            assertEquals(2,configurations.getItemCount());assertEquals("Bank",configurations.getSelectedItem().toString());
            assertTrue(configurations.getWidth()>0);
            configurations.setSelectedIndex(1);assertEquals("Inventory",active.get());
            assertEquals("Inventory",configurations.getSelectedItem().toString());
            JButton saveAs=(JButton)all.stream().filter(c->c instanceof JButton&&"Save as".equals(((JButton)c).getText())).findFirst().get();
            assertTrue(saveAs.isEnabled());
            panel.beginCreation(null);
            assertFalse(configurations.isEnabled());assertFalse(saveAs.isEnabled());
            plugin.finishCreation(true);panel.setCreation(false);
            assertTrue(configurations.isEnabled());assertTrue(saveAs.isEnabled());
        });
    }

    @Test public void tabTriggerChoicesTrackGroupConditionAndGroupStatus() throws Exception {
        SwingUtilities.invokeAndWait(()->{
            DynamicMarkersPlugin plugin=new DynamicMarkersPlugin(){@Override public void updateConfig(){}};
            MarkerGroup group=plugin.createGroup("Inventory");
            group.setCondition(GroupCondition.INVENTORY);
            ScreenMarker marker=new ScreenMarker(101,"Marker",3,Color.GREEN,new Color(0,true),true,false);
            TriggerEngine.Rule rule=new TriggerEngine.Rule();rule.trigger=TriggerEngine.Trigger.TAB_OPEN;
            TriggerEngine.Effect effect=new TriggerEngine.Effect();effect.target=101;rule.effects.add(effect);
            marker.getRules().add(rule);marker.setGroupId(group.getId());
            plugin.getScreenMarkers().add(new ScreenMarkerOverlay(marker,null));
            DynamicMarkersPluginPanel panel=new DynamicMarkersPluginPanel(plugin);
            panel.setExpanded(101,true);panel.rebuild();
            List<Component> all=new ArrayList<>();descendants(panel,all);
            JComboBox<?> triggers=(JComboBox<?>)all.stream().filter(c->c instanceof JComboBox&&"Trigger".equals(((JComboBox<?>)c).getToolTipText())).findFirst().get();
            assertEquals(6,triggers.getItemCount());assertEquals(TriggerEngine.Trigger.TAB_OPEN,triggers.getSelectedItem());
            assertTrue(all.stream().anyMatch(c->c instanceof JLabel&&"Tab closed".equals(((JLabel)c).getText())));
            plugin.applyContext(GroupCondition.INVENTORY);panel.refreshGroupIndicators();
            assertTrue(all.stream().anyMatch(c->c instanceof JLabel&&"Tab open".equals(((JLabel)c).getText())));
            JComboBox<?> condition=(JComboBox<?>)all.stream().filter(c->c instanceof JComboBox&&"Group activation condition".equals(((JComboBox<?>)c).getToolTipText())).findFirst().get();
            condition.setSelectedItem(GroupCondition.ALWAYS);
            all.clear();descendants(panel,all);
            triggers=(JComboBox<?>)all.stream().filter(c->c instanceof JComboBox&&"Trigger".equals(((JComboBox<?>)c).getToolTipText())).findFirst().get();
            assertEquals(4,triggers.getItemCount());assertNull(triggers.getSelectedItem());
            assertTrue(all.stream().anyMatch(c->c instanceof JLabel&&"Always enabled".equals(((JLabel)c).getText())));
            plugin.moveMarkers(java.util.Collections.singletonList(marker),null);panel.rebuild();
            all.clear();descendants(panel,all);
            triggers=(JComboBox<?>)all.stream().filter(c->c instanceof JComboBox&&"Trigger".equals(((JComboBox<?>)c).getToolTipText())).findFirst().get();
            assertEquals(4,triggers.getItemCount());assertEquals(TriggerEngine.Trigger.CLICK,triggers.getItemAt(0));
            assertEquals(TriggerEngine.Trigger.XP,triggers.getItemAt(1));
            JButton test=(JButton)all.stream().filter(c->c instanceof JButton&&"Test".equals(((JButton)c).getText())).findFirst().get();
            assertFalse(test.isEnabled());assertEquals(TriggerEngine.Trigger.TAB_OPEN,rule.trigger);
            JComboBox<?> effects=(JComboBox<?>)all.stream().filter(c->c instanceof JComboBox&&((JComboBox<?>)c).getItemCount()>0
                &&((JComboBox<?>)c).getItemAt(0) instanceof TriggerEngine.EffectType).findFirst().get();
            assertEquals(8,effects.getItemCount());
        });
    }

    @Test public void utilityButtonsAndGroupSpacingAreUpdated() throws Exception {
        SwingUtilities.invokeAndWait(()->{
            DynamicMarkersPlugin plugin=new DynamicMarkersPlugin(){@Override public void updateConfig(){}};
            MarkerGroup first=plugin.createGroup("First"),second=plugin.createGroup("Second");
            for(int i=1;i<=2;i++){
                ScreenMarker marker=new ScreenMarker(i,"Marker "+i,3,Color.GREEN,new Color(0,true),true,false);
                marker.setGroupId(first.getId());plugin.getScreenMarkers().add(new ScreenMarkerOverlay(marker,null));
            }
            DynamicMarkersPluginPanel panel=new DynamicMarkersPluginPanel(plugin);
            panel.rebuild();panel.setSize(225,900);layout(panel);
            List<Component> all=new ArrayList<>();descendants(panel,all);
            JButton imp=(JButton)all.stream().filter(c->c instanceof JButton&&"Import".equals(((JButton)c).getText())).findFirst().get();
            JButton exp=(JButton)all.stream().filter(c->c instanceof JButton&&"Export".equals(((JButton)c).getText())).findFirst().get();
            assertTrue(imp.getToolTipText().contains("exported"));assertTrue(exp.getToolTipText().contains("JSON"));
            assertFalse(all.stream().anyMatch(c->c instanceof JButton&&"Reset".equals(((JButton)c).getText())));
            List<Component> groups=new ArrayList<>(),markers=new ArrayList<>();
            for(Component c:all){
                if(c.getClass().getSimpleName().equals("MarkerGroupPanel"))groups.add(c);
                if(c.getClass().getSimpleName().equals("ScreenMarkerPanel"))markers.add(c);
            }
            assertEquals(2,groups.size());assertEquals(2,markers.size());
            assertTrue(groups.get(1).getY()-(groups.get(0).getY()+groups.get(0).getHeight())>=16);
            assertTrue(markers.get(1).getY()-(markers.get(0).getY()+markers.get(0).getHeight())>=9);
            panel.beginCreation(second.getId());assertFalse(imp.isEnabled());assertFalse(exp.isEnabled());
            plugin.finishCreation(true);panel.setCreation(false);assertTrue(imp.isEnabled());assertTrue(exp.isEnabled());
        });
    }

    @Test public void groupedMarkerSpacerPaintsSameBackgroundAsGroupGap() throws Exception {
        SwingUtilities.invokeAndWait(()->{
            DynamicMarkersPlugin plugin=new DynamicMarkersPlugin(){@Override public void updateConfig(){}};
            MarkerGroup group=plugin.createGroup("Group");
            plugin.createGroup("Second");
            for(int i=1;i<=2;i++){
                ScreenMarker marker=new ScreenMarker(i,"Marker "+i,3,Color.GREEN,new Color(0,true),true,false);
                marker.setGroupId(group.getId());
                plugin.getScreenMarkers().add(new ScreenMarkerOverlay(marker,null));
            }
            DynamicMarkersPluginPanel panel=new DynamicMarkersPluginPanel(plugin);
            panel.rebuild();panel.setSize(225,900);layout(panel);
            List<Component> all=new ArrayList<>();descendants(panel,all);
            JComponent inner=(JComponent)all.stream().filter(c->"marker-list-spacer".equals(c.getName())&&c.getHeight()==9).findFirst().get();
            JComponent outer=(JComponent)all.stream().filter(c->"marker-list-spacer".equals(c.getName())&&c.getHeight()==16).findFirst().get();
            assertTrue(inner.isOpaque());assertTrue(outer.isOpaque());
            assertEquals(outer.getBackground(),inner.getBackground());
            assertEquals(outer.getParent().getBackground(),inner.getBackground());
            assertEquals(inner.getParent().getWidth(),inner.getWidth());assertTrue(inner.getWidth()>0);
            assertEquals(9,inner.getHeight());
            java.awt.image.BufferedImage image=new java.awt.image.BufferedImage(inner.getWidth(),inner.getHeight(),java.awt.image.BufferedImage.TYPE_INT_RGB);
            Graphics2D g=image.createGraphics();try{inner.paint(g);}finally{g.dispose();}
            assertEquals(outer.getBackground().getRGB(),image.getRGB(inner.getWidth()/2,4));
        });
    }
    @Test public void longerFollowLabelAndAttachButtonFitGroupedSidebar() throws Exception {
        SwingUtilities.invokeAndWait(()->{
            DynamicMarkersPlugin plugin=new DynamicMarkersPlugin(){@Override public void updateConfig(){}};
            ScreenMarker marker=new ScreenMarker(42,"Bank marker",3,Color.GREEN,new Color(0,true),true,false);
            ScreenMarkerOverlay overlay=new ScreenMarkerOverlay(marker,null);
            plugin.getScreenMarkers().add(overlay);
            MarkerGroup group=plugin.createGroup("Bank");plugin.moveMarkers(java.util.Collections.singletonList(marker),group.getId());
            DynamicMarkersPluginPanel panel=new DynamicMarkersPluginPanel(plugin);
            panel.setExpanded(42,true);panel.rebuild();panel.setSize(225,700);layout(panel);
            List<Component> all=new ArrayList<>();descendants(panel,all);
            JLabel label=(JLabel)all.stream().filter(c->c instanceof JLabel&&"Follow widget or item".equals(((JLabel)c).getText())).findFirst().get();
            JButton attach=(JButton)all.stream().filter(c->c instanceof JButton&&"Attach".equals(((JButton)c).getText())).findFirst().get();
            assertSame(label.getParent(),attach.getParent());
            assertTrue(label.getWidth()>=label.getPreferredSize().width);
            assertTrue(attach.getX()>=label.getX()+label.getWidth());
            assertTrue(attach.getX()+attach.getWidth()<=attach.getParent().getWidth());
            assertTrue(attach.getY()+attach.getHeight()<=attach.getParent().getHeight());
        });
    }

}
