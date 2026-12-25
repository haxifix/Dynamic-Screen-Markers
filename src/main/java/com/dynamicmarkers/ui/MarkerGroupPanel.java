package com.dynamicmarkers.ui;

import com.dynamicmarkers.DynamicMarkersPlugin;
import com.dynamicmarkers.GroupCondition;
import com.dynamicmarkers.MarkerGroup;
import com.dynamicmarkers.ScreenMarkerOverlay;
import java.awt.*;
import java.util.Objects;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;

/** Collapsible group header; nested marker cards use the original marker controls. */
final class MarkerGroupPanel extends JPanel {
    private final DynamicMarkersPlugin plugin;
    private final MarkerGroup group;
    private final JLabel status=new JLabel();
    private final JPanel body=new JPanel();

    MarkerGroupPanel(DynamicMarkersPlugin plugin,MarkerGroup group,DynamicMarkersPluginPanel parent){
        this.plugin=plugin;this.group=group;
        setLayout(new BoxLayout(this,BoxLayout.Y_AXIS));setBackground(ColorScheme.DARKER_GRAY_COLOR);
        setBorder(new EmptyBorder(5,5,5,5));
        JPanel header=new JPanel(new BorderLayout(3,0));header.setOpaque(false);
        JButton expand=button(parent.isGroupCollapsed(group.getId())?"▸":"▾","Expand/collapse marker group",()->{});
        expand.addActionListener(e->{
            boolean collapsed=body.isVisible();
            body.setVisible(!collapsed);parent.setGroupCollapsed(group.getId(),collapsed);
            expand.setText(collapsed?"▸":"▾");revalidate();repaint();
        });
        expand.setEnabled(!(plugin.isCreatingScreenMarker() && Objects.equals(plugin.getCreationGroupId(),group.getId())));
        header.add(expand,BorderLayout.WEST);
        JLabel title=new JLabel(group.getName());title.setToolTipText(group.getName());
        title.setFont(title.getFont().deriveFont(Font.BOLD));
        header.add(title,BorderLayout.CENTER);
        JCheckBox enabled=new JCheckBox();enabled.setOpaque(false);enabled.setSelected(group.isEnabled());
        enabled.setToolTipText("Enable/disable entire group");enabled.addActionListener(e->{
            group.setEnabled(enabled.isSelected());plugin.groupSettingsChanged();refreshStatus();
        });
        JButton plus=button("+","Add a marker to "+group.getName(),()->parent.beginCreation(group.getId()));
        plus.setEnabled(!plugin.isCreatingScreenMarker());
        JPanel headerActions=new JPanel(new FlowLayout(FlowLayout.RIGHT,2,0));
        headerActions.setOpaque(false);headerActions.add(plus);headerActions.add(enabled);
        header.add(headerActions,BorderLayout.EAST);addLine(this,header);
        MarkerDragDrop.installTarget(this,plugin,group.getId());
        MarkerDragDrop.installTarget(header,plugin,group.getId());
        MarkerDragDrop.installTarget(title,plugin,group.getId());
        MarkerDragDrop.installTarget(status,plugin,group.getId());
        MarkerDragDrop.installTarget(body,plugin,group.getId());
        title.setToolTipText(group.getName()+" — drop markers here");
        addLine(this,status);
        body.setLayout(new BoxLayout(body,BoxLayout.Y_AXIS));body.setOpaque(false);
        body.setBorder(new EmptyBorder(5,0,0,0));
        addLine(body,new JLabel("Enable when:"));
        JComboBox<GroupCondition> condition=new JComboBox<>(GroupCondition.values());
        condition.setSelectedItem(group.getCondition());condition.setToolTipText("Group activation condition");
        condition.setMaximumSize(new Dimension(Integer.MAX_VALUE,condition.getPreferredSize().height));
        condition.setMinimumSize(new Dimension(0,condition.getPreferredSize().height));
        condition.addActionListener(e->{
            group.setCondition((GroupCondition)condition.getSelectedItem());plugin.groupSettingsChanged();refreshStatus();
        });
        addLine(body,condition);
        JPanel actions=new JPanel(new GridLayout(1,2,3,0));actions.setOpaque(false);
        actions.add(button("Rename","Rename group",()->{
            String name=JOptionPane.showInputDialog(this,"Group name",group.getName());
            if(name!=null&&!name.trim().isEmpty()){group.setName(name.trim());plugin.groupSettingsChanged();parent.rebuild();}
        }));
        JButton delete=button("Delete","Delete group, keep its markers",()->{
            if(JOptionPane.showConfirmDialog(this,"Delete this group? Its markers will be moved to Ungrouped.",
                "Delete group",JOptionPane.YES_NO_OPTION)==JOptionPane.YES_OPTION)plugin.deleteGroup(group);
        });
        delete.setEnabled(!plugin.isCreatingScreenMarker());
        actions.add(delete);
        addLine(body,actions);body.add(Box.createVerticalStrut(5));
        int count=0;
        for(ScreenMarkerOverlay o:plugin.getScreenMarkers()){
            if(Objects.equals(o.getMarker().getGroupId(),group.getId())){
                addLine(body,parent.createMarkerCard(o));body.add(Box.createVerticalStrut(5));count++;
            }
        }
        if (plugin.isCreatingScreenMarker() && Objects.equals(plugin.getCreationGroupId(),group.getId())) {
            addLine(body,parent.getCreationPanel());
        } else if(count==0){
            JLabel empty=new JLabel("Drop markers here or use +");
            addLine(body,empty);MarkerDragDrop.installTarget(empty,plugin,group.getId());
        }
        addLine(this,body);body.setVisible(!parent.isGroupCollapsed(group.getId()));refreshStatus();
    }

    void refreshStatus(){
        boolean active=plugin.isGroupActive(group);
        status.setText(!group.isEnabled()?"Disabled":active?"Active":"Waiting for context");
        status.setForeground(active?new Color(0x77ce8d):ColorScheme.LIGHT_GRAY_COLOR);
        status.setToolTipText(group.getCondition().toString());
    }
    private JButton button(String text,String tooltip,Runnable action){
        JButton b=new JButton(text);b.setMargin(new Insets(2,3,2,3));b.setToolTipText(tooltip);
        b.addActionListener(e->action.run());return b;
    }
    private void addLine(JPanel panel,JComponent c){c.setAlignmentX(Component.LEFT_ALIGNMENT);panel.add(c);}
}
