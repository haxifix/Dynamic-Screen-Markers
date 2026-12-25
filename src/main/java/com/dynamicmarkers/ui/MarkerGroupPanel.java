package com.dynamicmarkers.ui;

import com.dynamicmarkers.DynamicMarkersPlugin;
import com.dynamicmarkers.GroupCondition;
import com.dynamicmarkers.MarkerGroup;
import com.dynamicmarkers.ScreenMarker;
import com.dynamicmarkers.ScreenMarkerOverlay;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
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
        header.add(expand,BorderLayout.WEST);
        JLabel title=new JLabel(group.getName());title.setToolTipText(group.getName());
        title.setFont(title.getFont().deriveFont(Font.BOLD));
        header.add(title,BorderLayout.CENTER);
        JCheckBox enabled=new JCheckBox();enabled.setOpaque(false);enabled.setSelected(group.isEnabled());
        enabled.setToolTipText("Enable/disable entire group");enabled.addActionListener(e->{
            group.setEnabled(enabled.isSelected());plugin.groupSettingsChanged();refreshStatus();
        });
        header.add(enabled,BorderLayout.EAST);addLine(this,header);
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
        JPanel actions=new JPanel(new GridLayout(1,3,3,0));actions.setOpaque(false);
        actions.add(button("Rename","Rename group",()->{
            String name=JOptionPane.showInputDialog(this,"Group name",group.getName());
            if(name!=null&&!name.trim().isEmpty()){group.setName(name.trim());plugin.groupSettingsChanged();parent.rebuild();}
        }));
        actions.add(button("Move","Move existing markers into this group",this::moveMarkers));
        actions.add(button("Delete","Delete group, keep its markers",()->{
            if(JOptionPane.showConfirmDialog(this,"Delete this group? Its markers will be moved to Ungrouped.",
                "Delete group",JOptionPane.YES_NO_OPTION)==JOptionPane.YES_OPTION)plugin.deleteGroup(group);
        }));
        addLine(body,actions);body.add(Box.createVerticalStrut(5));
        int count=0;
        for(ScreenMarkerOverlay o:plugin.getScreenMarkers()){
            if(Objects.equals(o.getMarker().getGroupId(),group.getId())){
                addLine(body,parent.createMarkerCard(o));body.add(Box.createVerticalStrut(5));count++;
            }
        }
        if(count==0){JLabel empty=new JLabel("No markers — use Move");addLine(body,empty);}
        addLine(this,body);body.setVisible(!parent.isGroupCollapsed(group.getId()));refreshStatus();
    }

    private void moveMarkers(){
        DefaultListModel<ScreenMarker> model=new DefaultListModel<>();
        for(ScreenMarkerOverlay o:plugin.getScreenMarkers()){
            ScreenMarker m=o.getMarker();
            if(!Objects.equals(m.getGroupId(),group.getId()))model.addElement(m);
        }
        if(model.isEmpty()){JOptionPane.showMessageDialog(this,"No other markers to move.");return;}
        JList<ScreenMarker> list=new JList<>(model);
        list.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        list.setCellRenderer(new DefaultListCellRenderer(){
            @Override public Component getListCellRendererComponent(JList<?> l,Object value,int index,boolean selected,boolean focus){
                ScreenMarker m=(ScreenMarker)value;MarkerGroup previous=plugin.getGroup(m.getGroupId());
                return super.getListCellRendererComponent(l,m.getName()+" ("+(previous==null?"Ungrouped":previous.getName())+")",index,selected,focus);
            }
        });
        JScrollPane scroll=new JScrollPane(list);scroll.setPreferredSize(new Dimension(220,180));
        if(JOptionPane.showConfirmDialog(this,scroll,"Select markers to move",JOptionPane.OK_CANCEL_OPTION)==JOptionPane.OK_OPTION)
            plugin.moveMarkers(new ArrayList<>(list.getSelectedValuesList()),group.getId());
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
