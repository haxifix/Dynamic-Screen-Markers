package com.dynamicmarkers.ui;

import com.dynamicmarkers.DynamicMarkersPlugin;
import com.dynamicmarkers.GroupCondition;
import com.dynamicmarkers.MarkerGroup;
import com.dynamicmarkers.ScreenMarkerOverlay;
import java.awt.*;
import java.util.Objects;
import java.awt.image.BufferedImage;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.util.ImageUtil;

/** Collapsible group header; nested marker cards use the original marker controls. */
final class MarkerGroupPanel extends JPanel {
    private static final Icon RENAME_ICON = pencilIcon();
    private static final Icon DELETE_ICON = new ImageIcon(ImageUtil.loadImageResource(
        DynamicMarkersPlugin.class, "delete_icon.png").getScaledInstance(12, 12, Image.SCALE_SMOOTH));
    private final DynamicMarkersPlugin plugin;
    private final MarkerGroup group;
    private final JLabel status=new JLabel();
    private final JCheckBox enabled=new JCheckBox();
    private final JPanel body=new JPanel();

    MarkerGroupPanel(DynamicMarkersPlugin plugin,MarkerGroup group,DynamicMarkersPluginPanel parent){
        this.plugin=plugin;this.group=group;
        setLayout(new BoxLayout(this,BoxLayout.Y_AXIS));setBackground(ColorScheme.DARKER_GRAY_COLOR);
        setBorder(new EmptyBorder(5,5,5,5));
        JPanel header=new JPanel();header.setLayout(new BoxLayout(header,BoxLayout.X_AXIS));header.setOpaque(false);
        JButton expand=button(parent.isGroupCollapsed(group.getId())?"▸":"▾","Expand/collapse marker group",()->{});
        expand.addActionListener(e->{
            boolean collapsed=body.isVisible();
            body.setVisible(!collapsed);parent.setGroupCollapsed(group.getId(),collapsed);
            expand.setText(collapsed?"▸":"▾");revalidate();repaint();
        });
        expand.setEnabled(!(plugin.isCreatingScreenMarker() && Objects.equals(plugin.getCreationGroupId(),group.getId())));
        addHeaderControl(header,expand);
        header.add(Box.createHorizontalStrut(3));
        JLabel title=new JLabel(group.getName());title.setToolTipText(group.getName());
        title.setFont(title.getFont().deriveFont(Font.BOLD));
        title.setMinimumSize(new Dimension(0,title.getPreferredSize().height));
        title.setMaximumSize(title.getPreferredSize());
        title.setAlignmentY(Component.CENTER_ALIGNMENT);
        header.add(title);
        header.add(Box.createHorizontalStrut(3));
        enabled.setOpaque(false);enabled.setSelected(group.isRuntimeEnabled());
        enabled.setToolTipText("Enable/disable entire group");enabled.addActionListener(e->{
            group.setEnabled(enabled.isSelected());plugin.groupSettingsChanged();refreshStatus();
        });
        JButton plus=button("+","Add a marker to "+group.getName(),()->parent.beginCreation(group.getId()));
        plus.setEnabled(!plugin.isCreatingScreenMarker());
        JButton rename=iconButton(RENAME_ICON,"Rename group",()->{
            String name=JOptionPane.showInputDialog(this,"Group name",group.getName());
            if(name!=null&&!name.trim().isEmpty()){group.setName(name.trim());plugin.groupSettingsChanged();parent.rebuild();}
        });
        JButton delete=iconButton(DELETE_ICON,"Delete group, keep its markers",()->{
            if(JOptionPane.showConfirmDialog(this,"Delete this group? Its markers will be moved to Ungrouped.",
                "Delete group",JOptionPane.YES_NO_OPTION)==JOptionPane.YES_OPTION)plugin.deleteGroup(group);
        });
        delete.setEnabled(!plugin.isCreatingScreenMarker());
        addHeaderControl(header,rename);
        header.add(Box.createHorizontalStrut(1));
        addHeaderControl(header,delete);
        header.add(Box.createHorizontalGlue());
        addHeaderControl(header,plus);
        header.add(Box.createHorizontalStrut(1));
        addHeaderControl(header,enabled);
        header.setMaximumSize(new Dimension(Integer.MAX_VALUE,header.getPreferredSize().height));
        addLine(this,header);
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
            group.setCondition((GroupCondition)condition.getSelectedItem());plugin.groupSettingsChanged();parent.rebuild();
        });
        addLine(body,condition);
        body.add(Box.createVerticalStrut(5));
        int count=0;
        for(ScreenMarkerOverlay o:plugin.getScreenMarkers()){
            if(Objects.equals(o.getMarker().getGroupId(),group.getId())){
                if(count>0)addLine(body,parent.createVisualSpacer(9));
                addLine(body,parent.createMarkerCard(o));count++;
                if(plugin.isAttachingMarker(o))addLine(body,parent.getCreationPanel());
            }
        }
        if (plugin.isCreatingScreenMarker() && !plugin.isAttachingWidget() && Objects.equals(plugin.getCreationGroupId(),group.getId())) {
            if(count>0)addLine(body,parent.createVisualSpacer(9));
            addLine(body,parent.getCreationPanel());
        } else if(count==0){
            JLabel empty=new JLabel("Drop markers here or use +");
            addLine(body,empty);MarkerDragDrop.installTarget(empty,plugin,group.getId());
        }
        addLine(this,body);body.setVisible(!parent.isGroupCollapsed(group.getId()));refreshStatus();
    }

    void refreshStatus(){
        boolean active=plugin.isGroupActive(group);
        enabled.setSelected(group.isRuntimeEnabled());
        status.setText(!group.isRuntimeEnabled()?"Disabled":group.getCondition()==GroupCondition.ALWAYS?"Always enabled":active?"Tab open":"Tab closed");
        status.setForeground(active?new Color(0x77ce8d):ColorScheme.LIGHT_GRAY_COLOR);
        status.setToolTipText(group.getCondition().toString());
    }
    private static void addHeaderControl(JPanel header,JComponent control){
        control.setMinimumSize(control.getPreferredSize());
        control.setMaximumSize(control.getPreferredSize());
        control.setAlignmentY(Component.CENTER_ALIGNMENT);
        header.add(control);
    }

    private static Icon pencilIcon(){
        BufferedImage image=new BufferedImage(12,12,BufferedImage.TYPE_INT_ARGB);
        Graphics2D g=image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(ColorScheme.LIGHT_GRAY_COLOR);
            g.fillPolygon(new int[]{2,2,8,11,5},new int[]{10,7,1,4,10},5);
            g.setColor(ColorScheme.DARKER_GRAY_COLOR);
            g.drawLine(7,2,10,5);
        } finally {g.dispose();}
        return new ImageIcon(image);
    }

    private JButton iconButton(Icon icon,String tooltip,Runnable action){
        JButton b=button("",tooltip,action);
        b.setIcon(icon);
        b.setPreferredSize(new Dimension(19,20));
        b.setMinimumSize(b.getPreferredSize());
        b.setMargin(new Insets(0,0,0,0));
        b.getAccessibleContext().setAccessibleName(tooltip);
        return b;
    }
    private JButton button(String text,String tooltip,Runnable action){
        JButton b=new JButton(text);b.setMargin(new Insets(2,3,2,3));b.setToolTipText(tooltip);
        b.addActionListener(e->action.run());return b;
    }
    private void addLine(JPanel panel,JComponent c){c.setAlignmentX(Component.LEFT_ALIGNMENT);panel.add(c);}
}
