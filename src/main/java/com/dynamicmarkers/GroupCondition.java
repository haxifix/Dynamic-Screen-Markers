package com.dynamicmarkers;

import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.widgets.Widget;

/** Reads the visible bank interface or selected, visible side panel. */
public enum GroupCondition {
    ALWAYS("Always",-1,-1),
    INVENTORY("Inventory tab open",3,InterfaceID.Inventory.ITEMS),
    EQUIPMENT("Equipment tab open",4,InterfaceID.Wornitems.UNIVERSE),
    PRAYER("Prayer tab open",5,InterfaceID.Prayerbook.UNIVERSE),
    MAGIC("Magic tab open",6,InterfaceID.MagicSpellbook.UNIVERSE),
    COMBAT("Combat tab open",0,InterfaceID.CombatInterface.UNIVERSE),
    BANK("Bank open",-1,InterfaceID.Bankmain.UNIVERSE);

    private final String label;
    private final int tab,widgetId;
    GroupCondition(String label,int tab,int widgetId){this.label=label;this.tab=tab;this.widgetId=widgetId;}
    @Override public String toString(){return label;}

    /** Null means no supported context is currently visible (including logged out). */
    static GroupCondition read(Client client){
        if(client.getGameState()!=GameState.LOGGED_IN)return null;
        // Banking is a modal context, even if the selected side tab remains Inventory.
        Widget bank=client.getWidget(BANK.widgetId);
        if(bank!=null&&!bank.isHidden())return BANK;
        int selected=client.getVarcIntValue(VarClientID.TOPLEVEL_PANEL);
        for(GroupCondition c:values()){
            if(c==ALWAYS||c==BANK||c.tab!=selected)continue;
            Widget widget=client.getWidget(c.widgetId);
            return widget!=null&&!widget.isHidden()?c:null;
        }
        return null;
    }
}
