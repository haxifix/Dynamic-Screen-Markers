/*
 * Copyright (c) 2018, Kamiel, <https://github.com/Kamielvf>
 * Copyright (c) 2018, Adam <Adam@sigterm.info>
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

import java.awt.BasicStroke;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.geom.Area;
import net.runelite.api.Client;
import net.runelite.api.widgets.Widget;
import lombok.Getter;
import lombok.NonNull;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

public class ScreenMarkerOverlay extends Overlay
{
	@Getter
	private final ScreenMarker marker;
	private final ScreenMarkerRenderable screenMarkerRenderable;
    private final Client client;
    private volatile InventoryItemAnchor.Tracker itemTracker;
    private final WorldMarkerAnchor.Tracker worldTracker=new WorldMarkerAnchor.Tracker();
    private volatile Shape renderedWorldShape;
    private volatile Rectangle renderedBounds = new Rectangle();
    void seedWorldMarker(WorldMarkerAnchor.Selection selection){worldTracker.seed(selection);}
    boolean matchesWorldSelection(WorldMarkerAnchor.Selection selection){return worldTracker.matchesSelection(client,marker.getWorldAnchor(),selection);}
    boolean containsPoint(int x,int y){
        Shape shape=renderedWorldShape;
        return marker.getWorldAnchor()!=null?shape!=null&&shape.contains(x,y):renderedBounds.contains(x,y);
    }
    public Rectangle getRenderedBounds(){return new Rectangle(renderedBounds);}
    void enableManualPlacement(){setMovable(true);setResizable(true);}
    void disableManualPlacement(){setMovable(false);setResizable(false);}

    /** An existing overlay needs a fresh tracker, seeded with the chosen copy's slot. */
    void followItem(int itemId,int slot,boolean bank){
        itemTracker=new InventoryItemAnchor.Tracker(slot);
        marker.setAnchorWidget(null);
        marker.setAnchorChild(-1);
        marker.setAnchorItemSlot(slot);
        marker.setAnchorItemBank(bank?Boolean.TRUE:null);
        marker.setAnchorItemId(itemId);
    }

	ScreenMarkerOverlay(@NonNull ScreenMarker marker, Client client)
	{
		this.marker = marker;
        this.client=client;
        this.itemTracker=new InventoryItemAnchor.Tracker(marker.getAnchorItemSlot());
		this.screenMarkerRenderable = new ScreenMarkerRenderable();
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(marker.getWorldAnchor()==null?OverlayLayer.ALWAYS_ON_TOP:OverlayLayer.ABOVE_SCENE);
		setPriority(PRIORITY_HIGH);
		setMovable(!marker.isAnchored());
		setResizable(!marker.isAnchored());
		setMinimumSize(16);
		setResettable(false);
	}

	@Override
	public String getName()
	{
		return "dynamicmarker" + marker.getId();
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
        if(marker.getWorldAnchor()!=null)return renderWorld(graphics);
        Integer itemId=marker.getAnchorItemId();
        boolean bank=marker.isBankItemAnchor();
        // Keep tracking even when the group or individual marker is temporarily hidden.
        int itemSlot=itemId==null?-1:itemTracker.resolve(InventoryItemAnchor.readIds(client,bank),itemId);
		if (!marker.isRendered())
		{
			renderedBounds=new Rectangle();
            return null;
		}

		Dimension preferredSize = getPreferredSize();
        Rectangle actual = new Rectangle(getBounds());
        Integer anchor = marker.getAnchorWidget();
        if(itemId!=null){
            actual=InventoryItemAnchor.bounds(client,itemSlot,itemId,bank);
            if(actual==null){renderedBounds=new Rectangle();return null;}
            preferredSize=actual.getSize();
        } else if(anchor!=null){
            Widget w=client.getWidget(anchor);
            if(w!=null && marker.getAnchorChild()>=0) w=w.getChild(marker.getAnchorChild());
            if(w==null||w.isHidden()) {renderedBounds=new Rectangle();return null;}
            actual=w.getBounds();
            if(actual.width<=0||actual.height<=0){renderedBounds=new Rectangle();return null;}
            preferredSize=actual.getSize();
        }
		if (preferredSize == null)
		{
			renderedBounds=new Rectangle();
			// overlay has no preferred size in the renderer configuration!
			return null;
		}

		screenMarkerRenderable.setBorderThickness(marker.getBorderThickness());
		screenMarkerRenderable.setColor(marker.getRuntimeColor());
		screenMarkerRenderable.setFill(marker.getRuntimeFill());
		screenMarkerRenderable.setStroke(new BasicStroke(marker.getBorderThickness()));
		screenMarkerRenderable.setSize(preferredSize);
		screenMarkerRenderable.setLabel(marker.isLabelled() ? marker.getName() : "");
		Graphics2D copy=(Graphics2D)graphics.create();
        try{
            if(anchor!=null||itemId!=null)copy.translate(actual.x-getBounds().x,actual.y-getBounds().y);
            actual.setSize(preferredSize); renderedBounds=new Rectangle(actual);
            return screenMarkerRenderable.render(copy);
        } finally {copy.dispose();}
	}
    private Dimension renderWorld(Graphics2D graphics){
        renderedWorldShape=null;renderedBounds=new Rectangle();
        if(!marker.isRendered())return null;
        Shape shape=worldTracker.shape(client,marker.getWorldAnchor());
        if(shape==null)return null;
        Rectangle viewport=new Rectangle(client.getViewportXOffset(),client.getViewportYOffset(),client.getViewportWidth(),client.getViewportHeight());
        // Consolidate the native clickbox polygons so the outline has no internal seams.
        shape=WorldClickbox.area(shape);
        Area hit=new Area(shape);
        if(!viewport.isEmpty())hit.intersect(new Area(viewport));
        if(hit.isEmpty())return null;
        Rectangle bounds=hit.getBounds();
        Graphics2D copy=(Graphics2D)graphics.create();
        try{
            copy.translate(-getBounds().x,-getBounds().y);
            if(!viewport.isEmpty())copy.clip(viewport);
            copy.setColor(marker.getRuntimeFill());copy.fill(shape);
            if(marker.getBorderThickness()>0){
                Graphics2D stroke=(Graphics2D)copy.create();
                try{
                    boolean tile=marker.getWorldAnchor().getKind()==WorldMarkerAnchor.Kind.TILE;
                    // Keep the model outline inside the same clickbox used for clicks.
                    if(!tile)stroke.clip(shape);
                    stroke.setStroke(new BasicStroke(marker.getBorderThickness()*(tile?1f:2f),BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
                    stroke.setColor(marker.getRuntimeColor());stroke.draw(shape);
                }finally{stroke.dispose();}
            }
            if(marker.isLabelled()){
                copy.setColor(marker.getRuntimeColor());copy.drawString(marker.getName(),bounds.x,bounds.y);
            }
        } finally {copy.dispose();}
        renderedWorldShape=hit;renderedBounds=bounds;
        // Scene overlays draw in canvas coordinates, not within a draggable UI box.
        return null;
    }

}
