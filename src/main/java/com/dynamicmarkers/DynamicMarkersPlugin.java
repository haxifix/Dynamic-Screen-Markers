/*
 * Copyright (c) 2018, Kamiel, <https://github.com/Kamielvf>
 * Copyright (c) 2018, Adam <Adam@sigterm.info>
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
package com.dynamicmarkers;

import com.google.common.base.Strings;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.awt.Color;
import java.io.IOException;
import java.nio.file.Path;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Skill;
import net.runelite.api.KeyCode;
import net.runelite.api.MenuAction;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ClientTick;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.StatChanged;
import java.util.stream.Collectors;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.input.MouseManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import com.dynamicmarkers.ui.DynamicMarkersPluginPanel;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.components.colorpicker.ColorPickerManager;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.ImageUtil;

@PluginDescriptor(
	name = "Dynamic Screen Markers",
	description = "Enable drawing of screen markers on top of the client",
	tags = {"boxes", "overlay", "panel"}
)
public class DynamicMarkersPlugin extends Plugin
{
	private static final String PLUGIN_NAME = "Dynamic Screen Markers";
	private static final String CONFIG_GROUP = "dynamicscreenmarkers";
	private static final String CONFIG_KEY = "markersV2";
    private static final String GROUPS_KEY="groupsV1";
    private static final String PRESETS_KEY="presetsV1";
	private static final String ICON_FILE = "panel_icon.png";
	private static final String DEFAULT_MARKER_NAME = "Marker";
	private static final Dimension DEFAULT_SIZE = new Dimension(2, 2);

	@Getter
	private final List<ScreenMarkerOverlay> screenMarkers = new CopyOnWriteArrayList<>();

	@Inject
	private ConfigManager configManager;

	@Inject
	private MouseManager mouseManager;

	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private ScreenMarkerCreationOverlay overlay;

	@Inject
	private Gson gson;

	@Getter
	@Inject
	private ColorPickerManager colorPickerManager;

	@Inject
	private ScreenMarkerWidgetHighlightOverlay widgetHighlight;

	private ScreenMarkerMouseListener mouseListener;
	private DynamicMarkersPluginPanel pluginPanel;
	private NavigationButton navigationButton;

	@Getter(AccessLevel.PACKAGE)
	private volatile ScreenMarker currentMarker;

	@Getter
	private volatile boolean creatingScreenMarker = false;
    @Getter private volatile Long creationGroupId;
    private volatile ScreenMarkerOverlay attachingMarker;

    public boolean isAttachingWidget(){return attachingMarker!=null;}
    public boolean isAttachingMarker(ScreenMarkerOverlay marker){return marker!=null&&attachingMarker==marker;}

    /** Enter the same widget picker without creating a new marker. */
    public boolean beginWidgetAttachment(ScreenMarkerOverlay target){
        if(target==null||target.getMarker().isAnchored()||!screenMarkers.contains(target))return false;
        return beginSelection(target.getMarker().getGroupId(),target);
    }

    /** One left-click picker for both new markers and existing marker attachments. */
    void selectAt(Point point){
        if(!creatingScreenMarker)return;
        ScreenMarkerOverlay target=attachingMarker;
        InventoryItemAnchor.Selection item=InventoryItemAnchor.at(inventorySelections,point);
        Rectangle widgetBounds=selectedWidgetBounds;
        Integer widgetId=selectedWidgetId;
        boolean widget=widgetBounds!=null&&widgetId!=null&&!widgetBounds.isEmpty()&&widgetBounds.contains(point);
        if(target!=null&&item==null&&!widget)return; // Attach requires a real target.
        Rectangle bounds=item!=null?item.bounds:widget?widgetBounds:new Rectangle(point,DEFAULT_SIZE);
        pickedItem=item;
        pickedWidgetId=item==null&&widget?widgetId:null;
        pickedWidgetChild=pickedWidgetId==null?-1:selectedWidgetChild;
        startLocation=bounds.getLocation();
        drawingScreenMarker=item==null&&!widget;
        overlay.setPreferredLocation(bounds.getLocation());
        overlay.setPreferredSize(bounds.getSize());
        currentMarker=target==null?newMarkerForCreation():target.getMarker();
    }

    private boolean hasPickedAnchor(){return pickedItem!=null||pickedWidgetId!=null;}

    private void applyPickedAnchor(ScreenMarkerOverlay target){
        ScreenMarker marker=target.getMarker();
        InventoryItemAnchor.Selection item=pickedItem;
        if(item!=null)target.followItem(item.itemId,item.slot,item.bank);
        else {
            marker.setAnchorChild(pickedWidgetChild);
            marker.setAnchorWidget(pickedWidgetId);
        }
        target.disableManualPlacement();
    }

    private void attachPickedAnchor(ScreenMarkerOverlay target){
        ScreenMarker marker=target.getMarker();
        Rectangle original=target.getRenderedBounds();
        // Use the saved location in its existing overlay origin coordinate system.
        Point location=target.getPreferredLocation();
        Dimension size=target.getPreferredSize();
        if(location==null)location=original.isEmpty()?target.getBounds().getLocation():original.getLocation();
        if(size==null||size.width<2||size.height<2)size=original.isEmpty()?target.getBounds().getSize():original.getSize();
        marker.setFallbackX(location.x);marker.setFallbackY(location.y);
        marker.setFallbackWidth(Math.max(2,size.width));marker.setFallbackHeight(Math.max(2,size.height));
        applyPickedAnchor(target);
        // Keep the existing overlay identity and geometry; anchored rendering uses widget bounds.
        updateConfig();
    }

    public boolean beginMarkerCreation(Long groupId) {
        return beginSelection(groupId,null);
    }

    private boolean beginSelection(Long groupId,ScreenMarkerOverlay target){
        if (creatingScreenMarker || profileChanging || loadError != null
            || (groupId != null && getGroup(groupId) == null)) return false;
        creationGroupId = groupId;
        attachingMarker=target;
        selectedWidgetBounds=null;selectedWidgetId=null;selectedWidgetChild=-1;
        pickedWidgetId=null;pickedWidgetChild=-1;pickedItem=null;
        inventorySelections=Collections.emptyList();
        creatingScreenMarker = true;
        setMouseListenerEnabled(true);
        return true;
    }

	@Getter
	private volatile boolean drawingScreenMarker = false;

	@Getter
	@Setter
	private volatile Rectangle selectedWidgetBounds = null;
	private Point startLocation = null;
    private Integer pickedWidgetId;
    private int pickedWidgetChild;
    private InventoryItemAnchor.Selection pickedItem;
    private volatile List<InventoryItemAnchor.Selection> inventorySelections=Collections.emptyList();
    void setInventorySelections(List<InventoryItemAnchor.Selection> selections){inventorySelections=selections;}
    @Getter @Setter private volatile Integer selectedWidgetId;
    @Getter @Setter private volatile int selectedWidgetChild = -1;
    @Inject private Client client;
    private final AtomicLong lastId = new AtomicLong(System.currentTimeMillis());
    private final Map<Skill,Integer> xp = new java.util.EnumMap<>(Skill.class);
    private volatile boolean active, xpReady, profileChanging;
    private final EffectSequencer sequencer=new EffectSequencer();
    private final PlayerIdleTracker idleActivity=new PlayerIdleTracker();
    private final PlayerIdleTracker.Timers idleTimers=new PlayerIdleTracker.Timers();
    private final List<MarkerGroup> markerGroups=new ArrayList<>();
    private MarkerPresets presets=new MarkerPresets();
    private String presetError;
    private volatile boolean switchingPreset;

    public List<String> getPresetNames(){return presets.names();}
    public String getActivePreset(){return presets.active();}
    public String getPresetError(){return presetError;}
    public int getConfigurationGeneration(){return generation;}
    public boolean canManagePresets(){
        return loadError==null&&presetError==null&&!profileChanging&&!switchingPreset&&!creatingScreenMarker;
    }
    // Read persisted placement, including RuneLite's relative anchoring origin and axes.
    private MarkerPresets.Snapshot capturePreset(){
        return MarkerPresets.Snapshot.capture(gson,markerGroups,screenMarkers,
            key->readSetting("runelite",key));
    }
    public boolean hasUnsavedPresetChanges(){return presets.dirty(capturePreset());}
    void loadPresets(){
        presets=new MarkerPresets();presetError=null;
        try{presets=MarkerPresets.read(gson,readSetting(CONFIG_GROUP,PRESETS_KEY));}
        catch(RuntimeException ex){presetError="Unable to read saved configurations; existing presets were not overwritten.";}
    }
    private void persistPresets(MarkerPresets next){
        writeSetting(CONFIG_GROUP,PRESETS_KEY,gson.toJson(next));
        presets=next;
    }
    public void savePreset(String name,boolean overwrite){
        if(!canManagePresets())throw new IllegalStateException("Configurations are unavailable right now.");
        if(presets.get(name)!=null&&!overwrite)throw new IllegalArgumentException("A configuration with that name already exists.");
        MarkerPresets next=presets.copy();
        next.save(name,capturePreset());
        updateConfig(); // synchronize the editable working configuration, too
        persistPresets(next);
    }
    public void deletePreset(String name){
        if(!canManagePresets())throw new IllegalStateException("Configurations are unavailable right now.");
        MarkerPresets next=presets.copy();next.delete(name);persistPresets(next);
    }

    public void exportConfiguration(Path path,boolean overwrite) throws IOException {
        if(!canManagePresets())throw new IllegalStateException("Configurations are unavailable right now.");
        String name=presets.active()==null?"Untitled configuration":presets.active();
        new MarkerConfigurationFile(name,capturePreset()).write(gson,path,overwrite);
    }
    public String importConfiguration(Path path) throws IOException {
        if(!canManagePresets())throw new IllegalStateException("Configurations are unavailable right now.");
        MarkerConfigurationFile file=MarkerConfigurationFile.read(gson,path);
        // Fully decode and validate marker/group IDs and effect targets before saving the imported copy.
        preparePreset(file.snapshot,file.snapshot.groups(gson));
        MarkerPresets next=presets.copy();
        String name=next.addImported(file.name,file.snapshot);
        persistPresets(next);
        return name;
    }

    /** Decode and validate before removing any live overlay. */
    private List<ScreenMarkerOverlay> preparePreset(MarkerPresets.Snapshot snapshot,List<MarkerGroup> groups){
        List<ScreenMarker> markers=snapshot.markers(gson);
        Set<Long> ids=new HashSet<>(),groupIds=new HashSet<>();
        for(MarkerGroup g:groups)groupIds.add(g.getId());
        for(ScreenMarker m:markers){
            if(m.getId()<=0||!ids.add(m.getId())||m.getColor()==null||m.getFill()==null||m.getBorderThickness()<0
                ||m.getName()==null||m.getRules()==null||(!m.hasValidItemAnchor()||!m.hasValidWorldAnchor())||(m.getGroupId()!=null&&!groupIds.contains(m.getGroupId())))
                throw new IllegalArgumentException("Invalid marker in saved configuration.");
        }
        List<ScreenMarkerOverlay> overlays=new ArrayList<>();
        for(ScreenMarker m:markers){
            for(TriggerEngine.Rule rule:m.getRules()){
                if(rule==null||rule.trigger==null||rule.effects==null)throw new IllegalArgumentException("Invalid trigger.");
                for(TriggerEngine.Effect effect:rule.effects){
                    if(effect==null||effect.type==null||(effect.type.requiresMarkerTarget()&&!ids.contains(effect.target))
                        ||(effect.type.requiresGroupTarget()&&!groupIds.contains(effect.target)))
                        throw new IllegalArgumentException("Invalid effect target.");
                }
            }
            overlays.add(new ScreenMarkerOverlay(m,client));
        }
        return overlays;
    }
    String readSetting(String group,String key){return configManager.getConfiguration(group,key);}
    void writeSetting(String group,String key,String value){
        if(value==null)configManager.unsetConfiguration(group,key);
        else configManager.setConfiguration(group,key,value);
    }
    void unregisterMarkerOverlays(){overlayManager.removeIf(ScreenMarkerOverlay.class::isInstance);}
    void registerMarkerOverlay(ScreenMarkerOverlay overlay){overlayManager.add(overlay);}
    private void writePlacement(String key,String value){writeSetting("runelite",key,value);}
    private void replaceWorkspace(MarkerPresets.Snapshot snapshot,List<MarkerGroup> groups,List<ScreenMarkerOverlay> overlays){
        unregisterMarkerOverlays();
        // Snapshots own their geometry, even when marker IDs are shared between configurations.
        MarkerPresets.Snapshot.empty().restorePlacement(screenMarkers,this::writePlacement);
        snapshot.restorePlacement(overlays,this::writePlacement);
        screenMarkers.clear();markerGroups.clear();markerGroups.addAll(groups);
        for(MarkerGroup group:groups)lastId.accumulateAndGet(group.getId(),Math::max);
        for(ScreenMarkerOverlay o:overlays){
            ScreenMarker m=o.getMarker();lastId.accumulateAndGet(m.getId(),Math::max);
            applyGroupGate(m);screenMarkers.add(o);registerMarkerOverlay(o);
        }
    }
    public void loadPreset(String name){
        if(!canManagePresets())throw new IllegalStateException("Configurations are unavailable right now.");
        MarkerPresets.Snapshot target=name==null?MarkerPresets.Snapshot.empty():presets.get(name);
        if(target==null)throw new IllegalArgumentException("Configuration not found.");
        List<MarkerGroup> groups=target.groups(gson);
        List<ScreenMarkerOverlay> overlays=preparePreset(target,groups);
        MarkerPresets.Snapshot before=capturePreset();
        List<MarkerGroup> oldGroups=new ArrayList<>(markerGroups);
        List<ScreenMarkerOverlay> oldOverlays=new ArrayList<>(screenMarkers);
        MarkerPresets next=presets.copy();next.select(name);
        switchingPreset=true;generation++;sequencer.clear();
        // Invalidate any queued event from the previous configuration and refresh context on the next tick.
        resetContextTracking();
        try{
            replaceWorkspace(target,groups,overlays);
            updateConfig();persistPresets(next);
        }catch(RuntimeException failure){
            // Preserve the editable workspace and named snapshots if the switch cannot complete.
            try{MarkerPresets.Snapshot.empty().restorePlacement(overlays,this::writePlacement);replaceWorkspace(before,oldGroups,oldOverlays);updateConfig();}
            catch(RuntimeException recovery){failure.addSuppressed(recovery);loadError="Configuration switch failed; changes disabled to protect saved data.";}
            throw failure;
        }finally{
            switchingPreset=false;
            if(pluginPanel!=null){pluginPanel.clearExpanded();pluginPanel.rebuild();}
        }
    }
    private volatile GroupCondition currentContext, observedContext;
    private volatile boolean observedContextKnown;
    private volatile boolean contextKnown;
    private void resetContextTracking(){
        observedContext=null;observedContextKnown=false;currentContext=null;contextKnown=false;
        idleActivity.clear();idleTimers.clear();
    }
    public boolean canUseTabTriggers(ScreenMarker marker){
        MarkerGroup group=getGroup(marker.getGroupId());
        return group!=null&&group.getCondition()!=null&&group.getCondition()!=GroupCondition.ALWAYS;
    }
    public List<MarkerGroup> getMarkerGroups(){return Collections.unmodifiableList(markerGroups);}
    public GroupCondition getCurrentContext(){return currentContext;}
    public MarkerGroup getGroup(Long id){
        if(id==null)return null;
        for(MarkerGroup g:markerGroups)if(g.getId()==id)return g;
        return null;
    }
    public boolean isGroupActive(MarkerGroup g){return g.isActive(currentContext);}
    private void applyGroupGate(ScreenMarker m){
        MarkerGroup g=getGroup(m.getGroupId());
        m.setGroupSuppressed(g!=null&&!isGroupActive(g));
        if(!m.isGroupActive()){
            m.setPreview(false);
            for(TriggerEngine.Rule rule:m.getRules()==null?Collections.<TriggerEngine.Rule>emptyList():m.getRules())idleTimers.reset(rule);
        }
    }
    private void refreshGroupGates(){
        for(ScreenMarkerOverlay o:screenMarkers)applyGroupGate(o.getMarker());
        if(pluginPanel!=null)pluginPanel.refreshGroupIndicators();
    }
    public MarkerGroup createGroup(String name){
        MarkerGroup g=new MarkerGroup(nextId(),name.trim());markerGroups.add(g);groupSettingsChanged();return g;
    }
    public void groupSettingsChanged(){refreshGroupGates();updateConfig();}
    public void moveMarkers(List<ScreenMarker> markers,Long groupId){
        if(isAttachingWidget())return;
        if(groupId!=null&&getGroup(groupId)==null)return;
        for(ScreenMarker m:markers)if(find(m.getId())==m){m.setGroupId(groupId);applyGroupGate(m);}
        updateConfig();
        if(pluginPanel!=null)pluginPanel.rebuild();
    }
    public void deleteGroup(MarkerGroup group){
        if (creatingScreenMarker && Objects.equals(creationGroupId, group.getId())) return;
        if(!markerGroups.remove(group))return;
        for(ScreenMarkerOverlay o:screenMarkers){
            ScreenMarker m=o.getMarker();
            if(Objects.equals(m.getGroupId(),group.getId())){m.setGroupId(null);applyGroupGate(m);}
            for(TriggerEngine.Rule rule:m.getRules())
                rule.effects.removeIf(e->e.type.requiresGroupTarget()&&e.target==group.getId());
        }
        updateConfig();
        if(pluginPanel!=null)pluginPanel.rebuild();
    }
    private volatile int generation;
    private boolean creationListenerRegistered;
    private String loadError;
    private final MarkerPressListener triggerMouse = new MarkerPressListener(
        () -> creatingScreenMarker,
        (x,y) -> {
            boolean menuOpen=client!=null&&client.isMenuOpen();
            dispatch(() -> handleClick(x,y,menuOpen));
        }
    );

	@Override
	protected void startUp() throws Exception
	{
		active=true; generation++; xpReady=false; profileChanging=false; sequencer.clear(); resetContextTracking();
		overlayManager.add(overlay);
		overlayManager.add(widgetHighlight);
		loadProfile();
        loadPresets();

		pluginPanel = new DynamicMarkersPluginPanel(this);
		pluginPanel.rebuild();

		final BufferedImage icon = ImageUtil.loadImageResource(getClass(), ICON_FILE);

		navigationButton = NavigationButton.builder()
			.tooltip(PLUGIN_NAME)
			.icon(icon)
			.priority(5)
			.panel(pluginPanel)
			.build();

		clientToolbar.addNavigation(navigationButton);

		mouseListener = new ScreenMarkerMouseListener(this);
        mouseManager.registerMouseListener(triggerMouse);
	}

	@Override
	protected void shutDown() throws Exception
	{
		active=false; generation++; xpReady=false; sequencer.clear(); resetContextTracking(); markerGroups.clear();
        mouseManager.unregisterMouseListener(triggerMouse);
        overlayManager.remove(overlay);
		overlayManager.remove(widgetHighlight);
		overlayManager.removeIf(ScreenMarkerOverlay.class::isInstance);
		screenMarkers.clear();
		clientToolbar.removeNavigation(navigationButton);
		setMouseListenerEnabled(false);
		creatingScreenMarker = false;
        creationGroupId = null;
        attachingMarker = null;
		drawingScreenMarker = false;

		pluginPanel = null;
		currentMarker = null;
		mouseListener = null;
		navigationButton = null;
		selectedWidgetBounds = null;
        inventorySelections=Collections.emptyList();
	}

    @Subscribe
    public void onProfileChanged(ProfileChanged event) {
        generation++; profileChanging=true; sequencer.clear(); resetContextTracking();
        Runnable reload=()->{
            if(!active)return;
            setMouseListenerEnabled(false);
            creatingScreenMarker=false; creationGroupId=null; attachingMarker=null; drawingScreenMarker=false; currentMarker=null;
            selectedWidgetBounds=null; selectedWidgetId=null; startLocation=null;pickedItem=null;inventorySelections=Collections.emptyList();
            overlayManager.removeIf(ScreenMarkerOverlay.class::isInstance);
            screenMarkers.clear();
            profileChanging=false; loadProfile();loadPresets();
            pluginPanel.clearExpanded();
            pluginPanel.rebuild();
        };
        if (SwingUtilities.isEventDispatchThread()) reload.run(); else SwingUtilities.invokeLater(reload);
    }

    public void setMouseListenerEnabled(boolean enabled) {
        if(mouseListener==null || enabled==creationListenerRegistered)return;
        if(enabled) mouseManager.registerMouseListener(mouseListener);
        else mouseManager.unregisterMouseListener(mouseListener);
        creationListenerRegistered=enabled;
    }

    private long nextId() {
        return lastId.updateAndGet(previous -> Math.max(previous+1,System.currentTimeMillis()));
    }

    ScreenMarker newMarkerForCreation() {
        ScreenMarker marker = new ScreenMarker(
			nextId(),
			DEFAULT_MARKER_NAME + " " + (screenMarkers.size() + 1),
			DynamicMarkersPluginPanel.SELECTED_BORDER_THICKNESS,
			DynamicMarkersPluginPanel.SELECTED_COLOR,
			DynamicMarkersPluginPanel.SELECTED_FILL_COLOR,
			true,
			false
		);

        marker.setGroupId(creationGroupId);
        applyGroupGate(marker);
        return marker;
    }

	public void finishCreation(boolean aborted)
	{
		ScreenMarker marker = currentMarker;
        ScreenMarkerOverlay target=attachingMarker;
        if(target!=null){
            if(!aborted&&marker==target.getMarker()&&hasPickedAnchor()&&!profileChanging&&loadError==null
                &&screenMarkers.contains(target)&&!marker.isAnchored()){
                attachPickedAnchor(target);
            }
        }
        else if (!aborted && marker != null && !profileChanging && loadError==null)
		{
            boolean follow=pluginPanel.getCreationPanel().isFollowWidget()&&!drawingScreenMarker&&hasPickedAnchor();
            Point pos=overlay.getPreferredLocation();
            Dimension size=overlay.getPreferredSize();
            final ScreenMarkerOverlay screenMarkerOverlay=new ScreenMarkerOverlay(marker,client);
            screenMarkerOverlay.setPreferredLocation(new Point(pos));
            screenMarkerOverlay.setPreferredSize(new Dimension(size));
            if(follow){
                marker.setFallbackX(pos.x);marker.setFallbackY(pos.y);
                marker.setFallbackWidth(size.width);marker.setFallbackHeight(size.height);
                applyPickedAnchor(screenMarkerOverlay);
            }

			applyGroupGate(marker);
            screenMarkers.add(screenMarkerOverlay);
			saveMarkerPlacement(screenMarkerOverlay);
			registerMarkerOverlay(screenMarkerOverlay);
			updateConfig();
		}

		creatingScreenMarker = false;
        creationGroupId = null;
        attachingMarker = null;
		drawingScreenMarker = false;
		selectedWidgetBounds = null;
        selectedWidgetId=null;selectedWidgetChild=-1;pickedWidgetId=null;pickedWidgetChild=-1;pickedItem=null;
        inventorySelections=Collections.emptyList();
		startLocation = null;
		currentMarker = null;
		setMouseListenerEnabled(false);

		if (pluginPanel != null) pluginPanel.setCreation(false);
	}

	public void completeSelection()
	{
		if(pluginPanel!=null&&currentMarker!=null)
            pluginPanel.getCreationPanel().unlockConfirm();
	}

    public void deleteMarker(final ScreenMarkerOverlay marker){
        deleteMarkers(Collections.singletonList(marker));
    }

    void removeMarkerOverlay(ScreenMarkerOverlay marker){overlayManager.remove(marker);overlayManager.resetOverlay(marker);}
    private void deleteMarkers(List<ScreenMarkerOverlay> markers){
        Set<Long> removed=new HashSet<>();
        for(ScreenMarkerOverlay marker:markers){
            if(!screenMarkers.contains(marker))continue;
            if(isAttachingMarker(marker))finishCreation(true);
            if(!screenMarkers.remove(marker))continue;
            removed.add(marker.getMarker().getId());
            for(TriggerEngine.Rule r:marker.getMarker().getRules())cancelRule(r);
            removeMarkerOverlay(marker);
        }
        if(removed.isEmpty())return;
        for(ScreenMarkerOverlay other:screenMarkers)for(TriggerEngine.Rule r:other.getMarker().getRules())
            r.effects.removeIf(e->e.type.requiresMarkerTarget()&&removed.contains(e.target));
        if(pluginPanel!=null)pluginPanel.rebuild();
        updateConfig();
    }

	void resizeMarker(Point point)
	{
        if(isAttachingWidget()||currentMarker==null||startLocation==null)return;
        drawingScreenMarker = true;
        pickedItem=null;pickedWidgetId=null;pickedWidgetChild=-1;
        Rectangle bounds = new Rectangle(startLocation);
		bounds.add(point);
		overlay.setPreferredLocation(bounds.getLocation());
		overlay.setPreferredSize(new Dimension(Math.max(2,bounds.width),Math.max(2,bounds.height)));
	}

    public void updateConfig() {
        if(loadError!=null||profileChanging)return;
        writeSetting(CONFIG_GROUP, GROUPS_KEY,gson.toJson(markerGroups));
        writeSetting(CONFIG_GROUP, CONFIG_KEY,
            gson.toJson(screenMarkers.stream().map(ScreenMarkerOverlay::getMarker).collect(Collectors.toList())));
    }
    public String getLoadError(){return loadError;}
    static List<ScreenMarker> readMarkers(Gson gson,String json) {
        if(Strings.isNullOrEmpty(json))return new ArrayList<>();
        List<ScreenMarker> list=gson.fromJson(TriggerEngine.migrateRetiredOptions(gson,json),new TypeToken<ArrayList<ScreenMarker>>(){}.getType());
        if(list==null) return new ArrayList<>();
        list.removeIf(Objects::isNull);
        return list;
    }
    static List<MarkerGroup> readGroups(Gson gson,String json){
        if(Strings.isNullOrEmpty(json))return new ArrayList<>();
        List<MarkerGroup> groups=gson.fromJson(json,new TypeToken<ArrayList<MarkerGroup>>(){}.getType());
        if(groups==null)return new ArrayList<>();
        Set<Long> ids=new HashSet<>();
        for(MarkerGroup group:groups){
            if(group==null||group.getId()<=0||!ids.add(group.getId()))throw new IllegalArgumentException("Invalid group ID");
            if(group.getName()==null||group.getName().trim().isEmpty())group.setName("Group");
            // Removed or unknown conditions must never silently activate markers everywhere.
            if(group.getCondition()==null){
                group.setCondition(GroupCondition.ALWAYS);
                group.setEnabled(false);
            }
        }
        return groups;
    }
    void loadProfile() {
        loadError=null;markerGroups.clear();
        try {
            String groupJson=readSetting(CONFIG_GROUP,GROUPS_KEY);
            markerGroups.addAll(readGroups(gson,groupJson));
            for(MarkerGroup group:markerGroups)lastId.accumulateAndGet(group.getId(),Math::max);
            String json=readSetting(CONFIG_GROUP, CONFIG_KEY);
            List<ScreenMarker> data=readMarkers(gson,json);
            Set<Long> ids=new HashSet<>();
            for(ScreenMarker m:data) {
                if(!ids.add(m.getId()))throw new IllegalArgumentException("Duplicate marker ID");
                if(m.getColor()==null || m.getFill()==null)throw new IllegalArgumentException("Missing color");
                if((!m.hasValidItemAnchor()||!m.hasValidWorldAnchor()))throw new IllegalArgumentException("Invalid marker anchor");
                if(m.getName()==null)m.setName("Marker");
                if(m.getGroupId()!=null&&getGroup(m.getGroupId())==null)m.setGroupId(null);
                applyGroupGate(m);
                if(m.getRules()==null)m.setRules(new ArrayList<>());
                m.getRules().removeIf(r->r==null||r.trigger==null);
                for(TriggerEngine.Rule r:m.getRules()){
                    if(r.effects==null)r.effects=new ArrayList<>();
                    r.effects.removeIf(e->e==null||e.type==null);
                }
                lastId.accumulateAndGet(m.getId(),Math::max);
            }
            for(ScreenMarker m:data) {
                for(TriggerEngine.Rule r:m.getRules())r.effects.removeIf(e->(e.type.requiresMarkerTarget()&&!ids.contains(e.target))||(e.type.requiresGroupTarget()&&getGroup(e.target)==null));
                ScreenMarkerOverlay o=new ScreenMarkerOverlay(m,client);
                screenMarkers.add(o); registerMarkerOverlay(o);
            }
            if(json==null)migrateV1();
        } catch(RuntimeException ex) {
            unregisterMarkerOverlays(); screenMarkers.clear();markerGroups.clear();
            loadError="Unable to read saved markers. Changes disabled to protect the configuration.";
        }
    }
    private void migrateV1() {
        String old=readSetting(CONFIG_GROUP,"markersV1");
        if(old==null)return;
        MarkerEngine prior=gson.fromJson(old,MarkerEngine.class);
        if(prior==null)return;
        prior.validate();
        Map<String,ScreenMarker> converted=new HashMap<>();
        for(MarkerEngine.Marker m:prior.markers) {
            ScreenMarker n=new ScreenMarker(nextId(),m.name,m.thickness,new Color(m.border,true),new Color(m.fill,true),m.initialVisible,false);
            converted.put(m.id,n);
            ScreenMarkerOverlay o=new ScreenMarkerOverlay(n,client);
            o.setPreferredLocation(new Point(m.x,m.y));o.setPreferredSize(new Dimension(m.width,m.height));
            overlayManager.saveOverlay(o); overlayManager.add(o); screenMarkers.add(o);
        }
        for(MarkerEngine.Marker m:prior.markers)for(MarkerEngine.Rule oldRule:m.rules){
            if(oldRule.trigger==MarkerEngine.Trigger.LOGIN)continue;
            TriggerEngine.Rule r=new TriggerEngine.Rule();
            r.trigger=TriggerEngine.Trigger.valueOf(oldRule.trigger.name());
            r.enabled=oldRule.enabled;r.skill=oldRule.skill;r.minXp=oldRule.minXp;
            for(MarkerEngine.Effect oldEffect:oldRule.effects){
                if(oldEffect.type==MarkerEngine.EffectType.RESET)continue;
                ScreenMarker target=converted.get(oldEffect.target);if(target==null)continue;
                TriggerEngine.Effect e=new TriggerEngine.Effect();e.target=target.getId();
                e.type=TriggerEngine.EffectType.valueOf(oldEffect.type.name());e.color=oldEffect.color;r.effects.add(e);
            }
            converted.get(m.id).getRules().add(r);
        }
        updateConfig();
    }
    static final String[] GEOMETRY_SUFFIXES={"_preferredLocation","_preferredSize","_preferredPosition","_origin","_originX","_originY"};
    static ScreenMarker copyNativeMarker(ScreenMarker src,long id){
        ScreenMarker copy=new ScreenMarker(id,src.getName()==null?"Marker":src.getName(),src.getBorderThickness(),
            src.getColor(),src.getFill(),src.isVisible(),src.isLabelled());
        copy.setImportedFrom(src.getId());return copy;
    }
    static void copyPlacement(String from,String to,java.util.function.Function<String,String> read,
                              java.util.function.BiConsumer<String,String> write){
        for(String suffix:GEOMETRY_SUFFIXES){
            String value=read.apply(from+suffix);
            if(value!=null)write.accept(to+suffix,value);
        }
    }
    public ScreenMarker find(long id){
        for(ScreenMarkerOverlay o:screenMarkers)if(o.getMarker().getId()==id)return o.getMarker();
        return null;
    }
    /** Group effects modify only the live enable gate, just like marker visibility effects. */
    boolean applyRuntimeEffect(TriggerEngine.Effect effect){
        if(effect.type!=null&&effect.type.requiresGroupTarget()){
            MarkerGroup group=getGroup(effect.target);
            if(group==null)return false;
            boolean enabled=effect.type==TriggerEngine.EffectType.ENABLE_GROUP;
            if(group.isRuntimeEnabled()==enabled)return false;
            group.setRuntimeEnabled(enabled);
            refreshGroupGates();
            return true;
        }
        return TriggerEngine.applyEffect(effect,this::find);
    }
    public void testRule(TriggerEngine.Rule rule) {
        if(screenMarkers.stream().noneMatch(o->o.getMarker().getRules().stream().anyMatch(r->r==rule)
            && (!rule.trigger.isTabTrigger()||canUseTabTriggers(o.getMarker()))))return;
        if(sequencer.start(Collections.singletonList(rule),this::applyRuntimeEffect)&&pluginPanel!=null)pluginPanel.refreshIndicators();
    }
    public void cancelRule(TriggerEngine.Rule rule){sequencer.cancel(rule);idleTimers.reset(rule);}
    public void resetIdleRule(TriggerEngine.Rule rule){idleTimers.reset(rule);}
    void saveMarkerPlacement(ScreenMarkerOverlay o){overlayManager.saveOverlay(o);}
    public void detach(ScreenMarkerOverlay o) {
        ScreenMarker m=o.getMarker();
        if(m.getWorldAnchor()!=null)return;
        m.setAnchorWidget(null);m.setAnchorChild(-1);m.setAnchorItemId(null);m.setAnchorItemSlot(null);m.setAnchorItemBank(null);
        o.enableManualPlacement();
        o.setPreferredLocation(new Point(m.getFallbackX(),m.getFallbackY()));
        o.setPreferredSize(new Dimension(Math.max(2,m.getFallbackWidth()),Math.max(2,m.getFallbackHeight())));
        saveMarkerPlacement(o);
        updateConfig();pluginPanel.rebuild();
    }
    static final String ADD_WORLD_MARKER="Add Dynamic Marker";
    static final String REMOVE_WORLD_MARKERS="Remove Dynamic Markers";
    @Subscribe public void onMenuOpened(MenuOpened event){
        if(!active||creatingScreenMarker||profileChanging||switchingPreset||loadError!=null
            ||client.getGameState()!=GameState.LOGGED_IN||!client.isKeyPressed(KeyCode.KC_SHIFT))return;
        int token=generation;
        net.runelite.api.MenuEntry[] entries=event.getMenuEntries();
        // RuneLite stores menu entries bottom-to-top: keep Cancel lowest and native actions above ours.
        int index=entries!=null&&entries.length>0&&entries[0].getType()==MenuAction.CANCEL?1:0;
        for(WorldMarkerAnchor.Selection selection:WorldMarkerAnchor.menuTargets(client,entries)){
            List<ScreenMarkerOverlay> matched=screenMarkers.stream()
                .filter(o->o.matchesWorldSelection(selection)).collect(Collectors.toList());
            client.getMenu().createMenuEntry(index++).setOption(matched.isEmpty()?ADD_WORLD_MARKER:REMOVE_WORLD_MARKERS)
                .setTarget(selection.target).setType(MenuAction.RUNELITE).setForceLeftClick(false).onClick(e->{
                    SwingUtilities.invokeLater(()->{
                        if(active&&token==generation&&!creatingScreenMarker&&!profileChanging&&!switchingPreset&&loadError==null){
                            if(matched.isEmpty())addWorldMarker(selection);
                            else deleteMarkers(matched);
                        }
                    });
                });
        }
    }

    ScreenMarkerOverlay addWorldMarker(WorldMarkerAnchor.Selection selection){
        if(selection==null||!selection.anchor.valid())return null;
        ScreenMarker marker=new ScreenMarker(nextId(),selection.name,
            DynamicMarkersPluginPanel.SELECTED_BORDER_THICKNESS,DynamicMarkersPluginPanel.SELECTED_COLOR,
            DynamicMarkersPluginPanel.SELECTED_FILL_COLOR,true,false);
        marker.setWorldAnchor(selection.anchor);
        ScreenMarkerOverlay world=new ScreenMarkerOverlay(marker,client);
        world.seedWorldMarker(selection);
        applyGroupGate(marker);
        screenMarkers.add(world);registerMarkerOverlay(world);updateConfig();
        if(pluginPanel!=null)pluginPanel.rebuild();
        return world;
    }

    private void handleClick(int x,int y,boolean menuOpen){
        List<ScreenMarkerOverlay> list=new ArrayList<>(screenMarkers);
        for(int i=list.size()-1;i>=0;i--){
            ScreenMarkerOverlay o=list.get(i);
            if((!menuOpen||o.getMarker().getWorldAnchor()==null)&&o.getMarker().isGroupActive()&&o.getMarker().isRuntimeVisible()&&o.containsPoint(x,y)){
                List<TriggerEngine.Rule> matched=new ArrayList<>();
                for(TriggerEngine.Rule r:o.getMarker().getRules())if(TriggerEngine.matches(r,TriggerEngine.Trigger.CLICK,"",0))matched.add(r);
                if(sequencer.start(matched,this::applyRuntimeEffect))pluginPanel.refreshIndicators();
                break;
            }
        }
    }
    private void dispatch(Runnable r){
        int token=generation;
        SwingUtilities.invokeLater(()->{if(active&&!profileChanging&&!switchingPreset&&generation==token&&pluginPanel!=null)r.run();});
    }
    private void fire(TriggerEngine.Trigger trigger,String skill,int gain) {
        dispatch(()->{
            List<TriggerEngine.Rule> matched=new ArrayList<>();
            for(ScreenMarkerOverlay o:screenMarkers)if(o.getMarker().isGroupActive())for(TriggerEngine.Rule r:o.getMarker().getRules())
                if(TriggerEngine.matches(r,trigger,skill,gain))matched.add(r);
            if(sequencer.start(matched,this::applyRuntimeEffect))pluginPanel.refreshIndicators();
        });
    }
    @Subscribe public void onClientTick(ClientTick e){
        if(!active||profileChanging||switchingPreset||client.getGameState()!=GameState.LOGGED_IN)return;
        idleActivity.observe(client.getLocalPlayer());
        GroupCondition next=GroupCondition.read(client);
        if(!observedContextKnown||observedContext!=next){
            observedContext=next;observedContextKnown=true;
            dispatch(()->applyContext(next));
        }
    }
    // Context updates and trigger evaluation run in order on the Swing event thread.
    void applyContext(GroupCondition next){
        GroupCondition previous=currentContext;
        boolean fireTransitions=contextKnown&&previous!=next;
        currentContext=next;contextKnown=true;refreshGroupGates();
        if(!fireTransitions)return;
        // Close before open; tab-close rules must run even after their group gate closes.
        List<TriggerEngine.Rule> matched=new ArrayList<>();
        collectTabRules(previous,TriggerEngine.Trigger.TAB_CLOSED,matched);
        collectTabRules(next,TriggerEngine.Trigger.TAB_OPEN,matched);
        if(sequencer.start(matched,this::applyRuntimeEffect)&&pluginPanel!=null)pluginPanel.refreshIndicators();
    }
    private void collectTabRules(GroupCondition condition,TriggerEngine.Trigger trigger,List<TriggerEngine.Rule> matched){
        if(condition==null||condition==GroupCondition.ALWAYS)return;
        for(ScreenMarkerOverlay overlay:screenMarkers){
            ScreenMarker marker=overlay.getMarker();
            MarkerGroup group=getGroup(marker.getGroupId());
            if(group==null||!group.isRuntimeEnabled()||group.getCondition()!=condition)continue;
            for(TriggerEngine.Rule rule:marker.getRules())
                if(TriggerEngine.matches(rule,trigger,"",0))matched.add(rule);
        }
    }
    void clearObservedContext(){
        currentContext=null;contextKnown=false;refreshGroupGates();
    }
    @Subscribe public void onGameStateChanged(GameStateChanged e) {
        if(e.getGameState()!=GameState.LOGGED_IN){
            idleActivity.clear();
            observedContext=null;observedContextKnown=false;dispatch(()->{clearObservedContext();idleTimers.clear();});
            xpReady=false;synchronized(xp){xp.clear();}
            // Region loading is not a logout; pending effects still wait for actual ticks.
            if(e.getGameState()!=GameState.LOADING)dispatch(sequencer::clear);
        }
    }
    @Subscribe public void onGameTick(GameTick e) {
        if(!active||profileChanging||switchingPreset||client.getGameState()!=GameState.LOGGED_IN)return;
        PlayerIdleTracker.State playerState=idleActivity.onGameTick(client.getLocalPlayer());
        dispatch(()->advanceGameTick(playerState));
        if(!xpReady){
            synchronized(xp){xp.clear();for(Skill s:Skill.values())xp.put(s,client.getSkillExperience(s));xpReady=true;}
        }
    }
    // Advance pending waits before firing new rules, so an idle-triggered
    // Wait N starts counting on the next game tick, not this one.
    void advanceGameTick(PlayerIdleTracker.State playerState){
        boolean changed=sequencer.onTick(this::applyRuntimeEffect);
        List<TriggerEngine.Rule> eligible=new ArrayList<>();
        for(ScreenMarkerOverlay overlay:screenMarkers){
            ScreenMarker marker=overlay.getMarker();
            if(marker.isGroupActive())for(TriggerEngine.Rule rule:marker.getRules())
                if(TriggerEngine.matches(rule,TriggerEngine.Trigger.PLAYER_IDLE,"",0)
                    ||TriggerEngine.matches(rule,TriggerEngine.Trigger.PLAYER_ACTIVE,"",0))eligible.add(rule);
        }
        changed|=sequencer.start(idleTimers.onTick(playerState,eligible),this::applyRuntimeEffect);
        if(changed&&pluginPanel!=null)pluginPanel.refreshIndicators();
    }
    @Subscribe public void onStatChanged(StatChanged e) {
        if(!xpReady||client.getGameState()!=GameState.LOGGED_IN||e.getSkill()==null)return;
        Integer old;synchronized(xp){old=xp.put(e.getSkill(),e.getXp());}
        if(old!=null&&e.getXp()>old)fire(TriggerEngine.Trigger.XP,e.getSkill().name(),e.getXp()-old);
    }
}
