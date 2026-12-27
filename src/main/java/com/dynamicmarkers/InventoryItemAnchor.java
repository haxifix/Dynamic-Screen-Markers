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

    static final class Selection {
        final int itemId,slot;
        final Rectangle bounds;
        Selection(int itemId,int slot,Rectangle bounds){
            this.itemId=itemId;this.slot=slot;this.bounds=new Rectangle(bounds);
        }
    }

    // Run on the client/render thread. The inventory container is authoritative even if its tab is hidden.
    static int[] readIds(Client client){
        if(client==null||client.getGameState()!=GameState.LOGGED_IN)return null;
        ItemContainer container=client.getItemContainer(InventoryID.INV);
        if(container==null)return null;
        Item[] items=container.getItems();
        if(items==null)return null;
        int[] ids=new int[SLOT_COUNT];Arrays.fill(ids,-1);
        for(int slot=0;slot<Math.min(items.length,SLOT_COUNT);slot++){
            Item item=items[slot];
            if(item!=null&&item.getId()>=0&&item.getQuantity()>0)ids[slot]=item.getId();
        }
        return ids;
    }

    private static Widget visibleInventory(Client client){
        Widget inventory=client.getWidget(InterfaceID.Inventory.ITEMS);
        return inventory==null||inventory.isHidden()?null:inventory;
    }

    private static Rectangle slotBounds(Widget inventory,int slot,int itemId){
        if(inventory==null||slot<0||slot>=SLOT_COUNT)return null;
        Widget child=inventory.getChild(slot);
        // During an inventory redraw, don't highlight a stale widget showing another item.
        if(child==null||child.isHidden()||child.getItemId()!=itemId)return null;
        Rectangle b=child.getBounds();
        return b==null||b.width<=0||b.height<=0?null:new Rectangle(b);
    }

    static Rectangle bounds(Client client,int slot,int itemId){
        return client==null?null:slotBounds(visibleInventory(client),slot,itemId);
    }

    /** Immutable render-thread snapshot for a mouse press on the AWT thread. */
    static List<Selection> visibleSelections(Client client){
        int[] ids=readIds(client);
        if(ids==null)return Collections.emptyList();
        Widget root=visibleInventory(client);
        if(root==null)return Collections.emptyList();
        List<Selection> result=new ArrayList<>();
        for(int slot=0;slot<ids.length;slot++){
            if(ids[slot]<0)continue;
            Rectangle b=slotBounds(root,slot,ids[slot]);
            if(b!=null)result.add(new Selection(ids[slot],slot,b));
        }
        return Collections.unmodifiableList(result);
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
