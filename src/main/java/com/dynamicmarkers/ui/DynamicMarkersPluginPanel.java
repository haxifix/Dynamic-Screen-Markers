/*
 * Copyright (c) 2018, Kamiel, <https://github.com/Kamielvf>
 * Copyright (c) 2018, Psikoi <https://github.com/psikoi>
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR
 * ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 * ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package com.dynamicmarkers.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JOptionPane;
import com.dynamicmarkers.MarkerGroup;
import java.util.HashSet;
import java.util.Set;
import java.util.ArrayList;
import java.util.List;
import javax.swing.ImageIcon;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;
import lombok.Getter;
import com.dynamicmarkers.ScreenMarkerOverlay;
import com.dynamicmarkers.DynamicMarkersPlugin;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.components.PluginErrorPanel;
import net.runelite.client.util.ImageUtil;

public class DynamicMarkersPluginPanel extends PluginPanel
{
	private static final ImageIcon ADD_ICON;
	private static final ImageIcon ADD_HOVER_ICON;

	private static final Color DEFAULT_BORDER_COLOR = Color.GREEN;
	private static final Color DEFAULT_FILL_COLOR = new Color(0, 255, 0, 0);

	private static final int DEFAULT_BORDER_THICKNESS = 3;

	public static final Color SELECTED_COLOR = DEFAULT_BORDER_COLOR;
	public static final Color SELECTED_FILL_COLOR = DEFAULT_FILL_COLOR;
	public static final int SELECTED_BORDER_THICKNESS = DEFAULT_BORDER_THICKNESS;

	private final JLabel addMarker = new JLabel(ADD_ICON);
	private final JLabel title = new JLabel();
	private final PluginErrorPanel noMarkersPanel = new PluginErrorPanel();
	private final Set<Long> expanded = new HashSet<>();
    private final List<ScreenMarkerPanel> rows = new ArrayList<>();
    private final List<MarkerGroupPanel> groupRows=new ArrayList<>();
    private final Set<Long> collapsedGroups=new HashSet<>();
    private final JButton addGroup=new JButton("+ Group");
    public boolean isGroupCollapsed(long id){return collapsedGroups.contains(id);}
    public void setGroupCollapsed(long id,boolean collapsed){if(collapsed)collapsedGroups.add(id);else collapsedGroups.remove(id);}
    ScreenMarkerPanel createMarkerCard(ScreenMarkerOverlay overlay){
        ScreenMarkerPanel p=new ScreenMarkerPanel(plugin,overlay,this);
        MarkerDragDrop.installTarget(p,plugin,overlay.getMarker().getGroupId());
        rows.add(p);return p;
    }
    /** Solid, fixed-height gap matching the actual marker-list background. */
    JPanel createVisualSpacer(int height){
        JPanel spacer=new JPanel();
        spacer.setName("marker-list-spacer");
        spacer.setOpaque(true);
        spacer.setBackground(markerView.getBackground());
        spacer.setMinimumSize(new Dimension(0,height));
        spacer.setPreferredSize(new Dimension(0,height));
        spacer.setMaximumSize(new Dimension(Integer.MAX_VALUE,height));
        spacer.setAlignmentX(java.awt.Component.LEFT_ALIGNMENT);
        return spacer;
    }

    public void refreshGroupIndicators(){for(MarkerGroupPanel p:groupRows)p.refreshStatus();}
    private final JButton importButton = new JButton("Import");
    private final JButton exportButton = new JButton("Export");
    public boolean isExpanded(long id){return expanded.contains(id);}
    public void setExpanded(long id,boolean value){if(value)expanded.add(id);else expanded.remove(id);}
    public void clearExpanded(){expanded.clear();collapsedGroups.clear();}
    public void refreshIndicators(){for(ScreenMarkerPanel p:rows)p.refreshIndicators();}
    private final JPanel markerView = new JPanel(new GridBagLayout());

	private final DynamicMarkersPlugin plugin;
    private final PresetPanel presetPanel;

	@Getter
	private final ScreenMarkerCreationPanel creationPanel;

	static
	{
		final BufferedImage addIcon = ImageUtil.loadImageResource(DynamicMarkersPlugin.class, "add_icon.png");
		ADD_ICON = new ImageIcon(addIcon);
		ADD_HOVER_ICON = new ImageIcon(ImageUtil.alphaOffset(addIcon, 0.53f));
	}

	public DynamicMarkersPluginPanel(DynamicMarkersPlugin screenMarkerPlugin)
	{
		this.plugin = screenMarkerPlugin;

		setLayout(new BorderLayout());
		setBorder(new EmptyBorder(10, 10, 10, 10));

		JPanel northPanel = new JPanel(new BorderLayout());
		northPanel.setBorder(new EmptyBorder(1, 0, 10, 0));

		title.setText("Dynamic Markers");
		title.setForeground(Color.WHITE);

        JPanel titleRow=new JPanel(new BorderLayout());
        titleRow.add(title,BorderLayout.WEST);
        titleRow.add(addMarker,BorderLayout.EAST);
        northPanel.add(titleRow,BorderLayout.NORTH);
        presetPanel=new PresetPanel(plugin);
        northPanel.add(presetPanel,BorderLayout.CENTER);
        JPanel utility = new JPanel(new java.awt.GridLayout(1,3,4,0));
        importButton.setToolTipText("Import an exported Dynamic Screen Markers configuration");
        importButton.addActionListener(e->presetPanel.importConfiguration());
        exportButton.setToolTipText("Export the current marker configuration to JSON");
        exportButton.addActionListener(e->presetPanel.exportConfiguration());
        addGroup.setMargin(new java.awt.Insets(2,2,2,2));
        addGroup.setToolTipText("Create a context-sensitive marker group");
        addGroup.addActionListener(e->{
            String name=JOptionPane.showInputDialog(this,"Group name","Group "+(plugin.getMarkerGroups().size()+1));
            if(name!=null&&!name.trim().isEmpty()){plugin.createGroup(name);rebuild();}
        });
        utility.add(addGroup);utility.add(importButton);utility.add(exportButton);northPanel.add(utility,BorderLayout.SOUTH);

		JPanel centerPanel = new JPanel(new BorderLayout());
		centerPanel.setBackground(ColorScheme.DARK_GRAY_COLOR);

		markerView.setBackground(ColorScheme.DARK_GRAY_COLOR);

		GridBagConstraints constraints = new GridBagConstraints();
		constraints.fill = GridBagConstraints.HORIZONTAL;
		constraints.weightx = 1;
		constraints.gridx = 0;
		constraints.gridy = 0;

		noMarkersPanel.setContent("Screen Markers", "Highlight a region on your screen.");
		noMarkersPanel.setVisible(false);

		markerView.add(noMarkersPanel, constraints);
		constraints.gridy++;

		creationPanel = new ScreenMarkerCreationPanel(plugin);
		creationPanel.setVisible(false);

		markerView.add(creationPanel, constraints);
		constraints.gridy++;

		addMarker.setToolTipText("Add new screen marker");
		addMarker.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent mouseEvent)
			{
				setCreation(true);
			}

			@Override
			public void mouseEntered(MouseEvent mouseEvent)
			{
				addMarker.setIcon(ADD_HOVER_ICON);
			}

			@Override
			public void mouseExited(MouseEvent mouseEvent)
			{
				addMarker.setIcon(ADD_ICON);
			}
		});

		centerPanel.add(markerView, BorderLayout.CENTER);

		add(northPanel, BorderLayout.NORTH);
		add(centerPanel, BorderLayout.CENTER);
	}

	public void rebuild()
	{
        presetPanel.refresh();
		GridBagConstraints constraints = new GridBagConstraints();
		constraints.fill = GridBagConstraints.HORIZONTAL;
		constraints.weightx = 1;
		constraints.gridx = 0;
		constraints.gridy = 0;

		if (creationPanel.getParent() != null) creationPanel.getParent().remove(creationPanel);
        markerView.removeAll();
        rows.clear();groupRows.clear();
        if(plugin.getLoadError()!=null){noMarkersPanel.setContent("Saved marker error",plugin.getLoadError());noMarkersPanel.setVisible(true);markerView.add(noMarkersPanel,constraints);addMarker.setVisible(false);importButton.setEnabled(false);exportButton.setEnabled(false);addGroup.setEnabled(false);revalidate();repaint();return;}
        boolean creating = plugin.isCreatingScreenMarker();
        importButton.setEnabled(plugin.canManagePresets());exportButton.setEnabled(plugin.canManagePresets());addGroup.setEnabled(!creating);addMarker.setVisible(!creating);
        creationPanel.setVisible(creating);
        noMarkersPanel.setContent("Screen Markers","Highlight a region on your screen.");

        for(MarkerGroup group:plugin.getMarkerGroups()){
            MarkerGroupPanel p=new MarkerGroupPanel(plugin,group,this);groupRows.add(p);
            markerView.add(p,constraints);constraints.gridy++;
            markerView.add(createVisualSpacer(16),constraints);constraints.gridy++;
        }
        if (!plugin.getMarkerGroups().isEmpty()) {
            JPanel ungrouped = new JPanel(new BorderLayout());
            ungrouped.setBackground(ColorScheme.DARKER_GRAY_COLOR);
            ungrouped.setBorder(new EmptyBorder(6, 5, 6, 5));
            JLabel label = new JLabel("Ungrouped");
            label.setToolTipText("Drop markers here to remove them from a group");
            ungrouped.add(label, BorderLayout.CENTER);
            MarkerDragDrop.installTarget(ungrouped, plugin, null);
            MarkerDragDrop.installTarget(label, plugin, null);
            markerView.add(ungrouped, constraints);constraints.gridy++;
        }

		for (final ScreenMarkerOverlay marker : plugin.getScreenMarkers())
		{
            if(plugin.getGroup(marker.getMarker().getGroupId())!=null)continue;
			markerView.add(createMarkerCard(marker), constraints);
            constraints.gridy++;
            if(plugin.isAttachingMarker(marker)){
                markerView.add(creationPanel,constraints);constraints.gridy++;
            }

			markerView.add(Box.createRigidArea(new Dimension(0, 10)), constraints);
			constraints.gridy++;
		}

		boolean empty = constraints.gridy == 0 && !creating;
		noMarkersPanel.setVisible(empty);
		title.setVisible(true);

		markerView.add(noMarkersPanel, constraints);
		constraints.gridy++;

        if (creating && !plugin.isAttachingWidget() && plugin.getCreationGroupId() == null) {
            markerView.add(creationPanel, constraints);
        }

		repaint();
		revalidate();
	}

    /** Start creation in the requested group, or Ungrouped for null. */
    public void beginCreation(Long groupId) {
        if (!plugin.beginMarkerCreation(groupId)) return;
        if (groupId != null) setGroupCollapsed(groupId, false);
        creationPanel.setAttachmentMode(false);
        rebuild();
    }

    public void beginAttachment(ScreenMarkerOverlay marker){
        if(!plugin.beginWidgetAttachment(marker))return;
        Long groupId=marker.getMarker().getGroupId();
        if(groupId!=null)setGroupCollapsed(groupId,false);
        setExpanded(marker.getMarker().getId(),true);
        creationPanel.setAttachmentMode(true);
        rebuild();
    }

    public void setCreation(boolean on) {
        if (on) beginCreation(null);
        else rebuild();
    }
}
