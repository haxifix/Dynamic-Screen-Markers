package com.dynamicmarkers;

import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.widgets.Widget;

/** Read-only item/slot tracking; widget IDs alone identify slots rather than items. */
final class InventoryItemAnchor {
    static final int SLOT_COUNT=28;
    // Generous validation ceiling, not a hardcoded in-game bank capacity.
    static final int MAX_BANK_SLOTS=16384;

    static final class Selection {
        final int itemId,slot;
        final boolean bank;
        final Rectangle bounds;
        Selection(int itemId,int slot,boolean bank,Rectangle bounds){
            this.itemId=itemId;this.slot=slot;this.bank=bank;this.bounds=new Rectangle(bounds);
        }
    }

    static int[] readIds(Client client){return readIds(client,false);}

    // The item container is authoritative even when the relevant view is hidden.
    static int[] readIds(Client client,boolean bank){
        if(client==null||client.getGameState()!=GameState.LOGGED_IN)return null;
        ItemContainer container=client.getItemContainer(bank?InventoryID.BANK:InventoryID.INV);
        if(container==null)return null;
        Item[] items=container.getItems();
        if(items==null)return null;
        int[] ids=new int[bank?Math.min(items.length,MAX_BANK_SLOTS):SLOT_COUNT];Arrays.fill(ids,-1);
        for(int slot=0;slot<Math.min(items.length,ids.length);slot++){
            Item item=items[slot];
            if(item!=null&&item.getId()>=0&&item.getQuantity()>0)ids[slot]=item.getId();
        }
        return ids;
    }

    private static Widget visibleWidget(Client client,int id){
        Widget widget=client.getWidget(id);
        return widget==null||widget.isHidden()?null:widget;
    }

    private static Widget visibleRoot(Client client,boolean bank){
        if(bank)return visibleWidget(client,InterfaceID.Bankmain.ITEMS);
        // The inventory uses a different widget while the bank is open.
        Widget bankSide=visibleWidget(client,InterfaceID.Bankside.ITEMS);
        return bankSide!=null?bankSide:visibleWidget(client,InterfaceID.Inventory.ITEMS);
    }

    private static Rectangle bankViewport(Client client,Widget root){
        Rectangle viewport=root.getBounds();
        if(viewport==null||viewport.isEmpty())return null;
        Widget container=visibleWidget(client,InterfaceID.Bankmain.ITEMS_CONTAINER);
        if(container!=null){
            Rectangle outer=container.getBounds();
            if(outer!=null&&!outer.isEmpty())viewport=viewport.intersection(outer);
        }
        return viewport.isEmpty()?null:viewport;
    }

    private static Rectangle slotBounds(Widget root,int slot,int itemId,boolean bank,Rectangle viewport){
        if(root==null||slot<0||slot>=(bank?MAX_BANK_SLOTS:SLOT_COUNT))return null;
        Widget child=root.getChild(slot);
        // During a redraw, do not highlight a stale widget showing another item.
        if(child==null||child.isHidden()||child.getItemId()!=itemId)return null;
        Rectangle b=child.getBounds();
        if(b==null||b.isEmpty())return null;
        if(bank){
            if(viewport==null)return null;
            b=b.intersection(viewport);
        }
        return b.isEmpty()?null:new Rectangle(b);
    }

    static Rectangle bounds(Client client,int slot,int itemId){return bounds(client,slot,itemId,false);}
    static Rectangle bounds(Client client,int slot,int itemId,boolean bank){
        if(client==null)return null;
        Widget root=visibleRoot(client,bank);
        if(root==null)return null;
        return slotBounds(root,slot,itemId,bank,bank?bankViewport(client,root):null);
    }

    /** Immutable render-thread snapshot for the shared left-click picker. */
    static List<Selection> visibleSelections(Client client){
        if(client==null||client.getGameState()!=GameState.LOGGED_IN)return Collections.emptyList();
        List<Selection> result=new ArrayList<>();
        // Prefer the bank item grid if interface bounds overlap.
        addSelections(client,true,result);
        addSelections(client,false,result);
        return Collections.unmodifiableList(result);
    }

    private static void addSelections(Client client,boolean bank,List<Selection> result){
        Widget root=visibleRoot(client,bank);
        if(root==null)return;
        int[] ids=readIds(client,bank);
        if(ids==null)return;
        Rectangle viewport=bank?bankViewport(client,root):null;
        if(bank&&viewport==null)return;
        for(int slot=0;slot<ids.length;slot++){
            if(ids[slot]<0)continue;
            Rectangle b=slotBounds(root,slot,ids[slot],bank,viewport);
            if(b!=null)result.add(new Selection(ids[slot],slot,bank,b));
        }
    }

    static Selection at(List<Selection> selections,Point point){
        for(Selection selection:selections)if(selection.bounds.contains(point))return selection;
        return null;
    }

    /** RuneLite exposes item IDs, not persistent identity for identical copies. */
    static final class Tracker {
        private int slot;
        private int[] previous;
        Tracker(Integer preferredSlot){slot=preferredSlot==null?-1:preferredSlot;}
        int resolve(int[] ids,int itemId){
            if(ids==null)return -1;
            int match=-1;
            if(slot>=0&&slot<ids.length&&ids[slot]==itemId)match=slot;
            else {
                // If the tracked slot changed, prefer a matching slot which was not a match previously.
                if(previous!=null){
                    for(int i=0;i<ids.length;i++)if(ids[i]==itemId&&(i>=previous.length||previous[i]!=itemId)){match=i;break;}
                }
                if(match<0)for(int i=0;i<ids.length;i++)if(ids[i]==itemId){match=i;break;}
            }
            previous=ids.clone();
            if(match>=0)slot=match;
            return match;
        }
    }
}
