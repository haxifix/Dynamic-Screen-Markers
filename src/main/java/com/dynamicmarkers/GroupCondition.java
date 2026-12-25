package com.dynamicmarkers;

import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.widgets.Widget;

/** Only reads the selected side panel and its real widget visibility. */
public enum GroupCondition {
    ALWAYS("Always",-1,-1),
    INVENTORY("Inventory tab open",3,InterfaceID.Inventory.ITEMS),
    EQUIPMENT("Equipment tab open",4,InterfaceID.Wornitems.UNIVERSE),
    PRAYER("Prayer tab open",5,InterfaceID.Prayerbook.UNIVERSE),
    MAGIC("Magic tab open",6,InterfaceID.MagicSpellbook.UNIVERSE),
    COMBAT("Combat tab open",0,InterfaceID.CombatInterface.UNIVERSE),
    SKILLS("Skills tab open",1,InterfaceID.Stats.UNIVERSE),
    QUESTS("Quest list open",2,InterfaceID.Questlist.UNIVERSE);

    private final String label;
    private final int tab,widgetId;
    GroupCondition(String label,int tab,int widgetId){this.label=label;this.tab=tab;this.widgetId=widgetId;}
    @Override public String toString(){return label;}

    /** Null means no supported tab is currently visible (including logged out). */
    static GroupCondition read(Client client){
        if(client.getGameState()!=GameState.LOGGED_IN)return null;
        int selected=client.getVarcIntValue(VarClientID.TOPLEVEL_PANEL);
        for(GroupCondition c:values()){
            if(c==ALWAYS||c.tab!=selected)continue;
            Widget widget=client.getWidget(c.widgetId);
            return widget!=null&&!widget.isHidden()?c:null;
        }
        return null;
    }
}
