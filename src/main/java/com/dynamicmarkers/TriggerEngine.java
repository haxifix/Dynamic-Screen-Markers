package com.dynamicmarkers;

import java.awt.Color;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongFunction;

/** Rule evaluation deliberately changes only this plugin's overlay state. */
public final class TriggerEngine {
    private TriggerEngine() {}
    public enum Trigger {
        CLICK("On click"), XP("XP drop / gain"), TAB_OPEN("Tab open"), TAB_CLOSED("Tab closed"), PLAYER_IDLE("On player idle"), PLAYER_ACTIVE("On player active");
        private final String label;
        Trigger(String label) { this.label=label; }
        public boolean isTabTrigger(){return this==TAB_OPEN||this==TAB_CLOSED;}
        public static Trigger[] options(boolean hasTab){
            return hasTab?values():new Trigger[]{CLICK,XP,PLAYER_IDLE,PLAYER_ACTIVE};
        }
        @Override public String toString(){return label;}
    }
    public enum EffectType {
        HIDE("Hide marker"), SHOW("Show marker"), TOGGLE("Toggle marker"),
        COLOR("Change border color"), FILL_COLOR("Change fill color"),
        WAIT("Wait X game ticks"), ENABLE_GROUP("Enable group"), DISABLE_GROUP("Disable group");
        private final String label;
        EffectType(String label){this.label=label;}
        public boolean requiresTarget(){return this!=WAIT;}
        public boolean requiresGroupTarget(){return this==ENABLE_GROUP||this==DISABLE_GROUP;}
        public boolean requiresMarkerTarget(){return requiresTarget()&&!requiresGroupTarget();}
        public static EffectType[] options(boolean hasGroups){
            if(hasGroups)return values();
            return java.util.Arrays.stream(values()).filter(t->!t.requiresGroupTarget()).toArray(EffectType[]::new);
        }
        @Override public String toString(){return label;}
    }
    public static final class Rule {
        public Trigger trigger=Trigger.CLICK;
        public boolean enabled=true;
        public String skill="ANY";
        public int minXp=1;
        // Null preserves legacy JSON snapshots and means the default of one tick.
        public Integer idleTicks;
        public int getIdleTicks(){return idleTicks==null?1:Math.max(1,idleTicks);}
        public List<Effect> effects=new ArrayList<>();
    }
    public static final class Effect {
        public EffectType type=EffectType.HIDE;
        public long target;
        public int color=0xffffbd54;
        public int ticks=1;
    }
    static String migrateRetiredOptions(Gson gson,String json){
        if(json==null||json.isEmpty()||(!json.contains("\"LOGIN\"")&&!json.contains("\"RESET\"")))return json;
        JsonElement data=new JsonParser().parse(json);
        if(!data.isJsonArray())return json;
        boolean changed=false;
        for(JsonElement marker:data.getAsJsonArray()){
            if(!marker.isJsonObject())continue;
            JsonElement rules=marker.getAsJsonObject().get("rules");
            if(rules==null||!rules.isJsonArray())continue;
            JsonArray array=rules.getAsJsonArray();
            for(int i=array.size()-1;i>=0;i--){
                if(!array.get(i).isJsonObject())continue;
                JsonObject rule=array.get(i).getAsJsonObject();
                if(isNamed(rule.get("trigger"),"LOGIN")){array.remove(i);changed=true;continue;}
                JsonElement effects=rule.get("effects");
                if(effects==null||!effects.isJsonArray())continue;
                JsonArray list=effects.getAsJsonArray();
                for(int j=list.size()-1;j>=0;j--){
                    if(list.get(j).isJsonObject()&&isNamed(list.get(j).getAsJsonObject().get("type"),"RESET")){
                        list.remove(j);changed=true;
                    }
                }
            }
        }
        return changed?gson.toJson(data):json;
    }
    private static boolean isNamed(JsonElement value,String name){
        return value!=null&&value.isJsonPrimitive()&&value.getAsJsonPrimitive().isString()&&name.equals(value.getAsString());
    }
    public static boolean matches(Rule r,Trigger t,String skill,int xp) {
        return r.enabled && r.trigger==t && (t!=Trigger.XP ||
            (xp>=Math.max(1,r.minXp) && ("ANY".equals(r.skill) || skill.equals(r.skill))));
    }
    static boolean applyEffect(Effect e,LongFunction<ScreenMarker> find) {
        if(e.type==null || !e.type.requiresMarkerTarget())return false;
        ScreenMarker m=find.apply(e.target);
        if(m==null)return false;
        switch(e.type) {
            case HIDE: m.setRuntimeVisibility(false); break;
            case SHOW: m.setRuntimeVisibility(true); break;
            case TOGGLE: m.setRuntimeVisibility(!m.isRuntimeVisible()); break;
            case COLOR: m.setRuntimeColor(new Color(e.color,true)); break;
            case FILL_COLOR: m.setRuntimeFill(new Color(e.color,true)); break;
            default: return false;
        }
        return true;
    }
}
