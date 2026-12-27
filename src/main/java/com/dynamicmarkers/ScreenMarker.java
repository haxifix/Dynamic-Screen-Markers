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

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class ScreenMarker
{
	private long id;
	private String name;
	private int borderThickness;
	private volatile Color color;
	private volatile Color fill;
	private volatile boolean visible;
	private boolean labelled;
    private List<TriggerEngine.Rule> rules = new ArrayList<>();
    private Long importedFrom;
    private volatile Long groupId;
    private transient volatile boolean groupSuppressed;
    private volatile Integer anchorWidget;
    // The selected item type and its initial preferred slot (not its runtime location).
    private volatile Integer anchorItemId;
    private Integer anchorItemSlot;
    // Omitted in legacy and ordinary inventory anchors; true selects the bank container.
    private Boolean anchorItemBank;
    public boolean isBankItemAnchor(){return Boolean.TRUE.equals(anchorItemBank);}
    private volatile WorldMarkerAnchor worldAnchor;
    public boolean isAnchored(){return anchorWidget!=null||anchorItemId!=null||worldAnchor!=null;}
    public boolean hasValidWorldAnchor(){return worldAnchor==null||(worldAnchor.valid()&&anchorWidget==null&&anchorItemId==null&&!isBankItemAnchor());}
    public boolean hasValidItemAnchor(){
        return anchorItemId==null?!isBankItemAnchor():(anchorItemId>=0&&anchorWidget==null&&anchorItemSlot!=null
            &&anchorItemSlot>=0&&anchorItemSlot<(isBankItemAnchor()?InventoryItemAnchor.MAX_BANK_SLOTS:InventoryItemAnchor.SLOT_COUNT));
    }
    private int anchorChild = -1;
    private int fallbackX, fallbackY, fallbackWidth, fallbackHeight;
    private transient volatile Boolean runtimeVisibility;
    private transient volatile Color runtimeColor;
    private transient volatile Color runtimeFill;
    private transient volatile boolean preview;

    public ScreenMarker(long id, String name, int borderThickness, Color color, Color fill, boolean visible, boolean labelled) {
        this.id=id; this.name=name; this.borderThickness=borderThickness; this.color=color; this.fill=fill;
        this.visible=visible; this.labelled=labelled;
    }
    public boolean isRuntimeVisible(){ Boolean value=runtimeVisibility; return value==null?visible:value; }
    public boolean isGroupActive(){return !groupSuppressed;}
    public boolean isRendered(){ return isGroupActive() && (isRuntimeVisible() || preview); }
    public Color getRuntimeColor(){ Color value=runtimeColor; return value==null?color:value; }
    public Color getRuntimeFill(){ Color value=runtimeFill; return value==null?fill:value; }
    public void resetRuntime(){ runtimeVisibility=null; runtimeColor=null; runtimeFill=null; }
    public void setVisible(boolean visible){ this.visible=visible; this.runtimeVisibility=null; }
    public void setColor(Color color){ this.color=color; this.runtimeColor=null; }
    public void setFill(Color fill){ this.fill=fill; this.runtimeFill=null; }
}
