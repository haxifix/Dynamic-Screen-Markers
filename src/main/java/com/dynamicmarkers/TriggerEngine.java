package com.dynamicmarkers;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongFunction;

/** Rule evaluation deliberately changes only this plugin's overlay state. */
public final class TriggerEngine {
    private TriggerEngine() {}
    public enum Trigger {
        CLICK("On click"), XP("XP drop / gain"), LOGIN("On login");
        private final String label;
        Trigger(String label) { this.label=label; }
        @Override public String toString(){return label;}
    }
    public enum EffectType {
        HIDE("Hide marker"), SHOW("Show marker"), TOGGLE("Toggle marker"),
        COLOR("Change border color"), FILL_COLOR("Change fill color"),
        WAIT("Wait X game ticks"), RESET("Reset marker");
        private final String label;
        EffectType(String label){this.label=label;}
        public boolean requiresTarget(){return this!=WAIT;}
        @Override public String toString(){return label;}
    }
    public static final class Rule {
        public Trigger trigger=Trigger.CLICK;
        public boolean enabled=true;
        public String skill="ANY";
        public int minXp=1;
        public List<Effect> effects=new ArrayList<>();
    }
    public static final class Effect {
        public EffectType type=EffectType.HIDE;
        public long target;
        public int color=0xffffbd54;
        public int ticks=1;
    }
    public static boolean matches(Rule r,Trigger t,String skill,int xp) {
        return r.enabled && r.trigger==t && (t!=Trigger.XP ||
            (xp>=Math.max(1,r.minXp) && ("ANY".equals(r.skill) || skill.equals(r.skill))));
    }
    static boolean applyEffect(Effect e,LongFunction<ScreenMarker> find) {
        if(e.type==null || !e.type.requiresTarget())return false;
        ScreenMarker m=find.apply(e.target);
        if(m==null)return false;
        switch(e.type) {
            case HIDE: m.setRuntimeVisibility(false); break;
            case SHOW: m.setRuntimeVisibility(true); break;
            case TOGGLE: m.setRuntimeVisibility(!m.isRuntimeVisible()); break;
            case COLOR: m.setRuntimeColor(new Color(e.color,true)); break;
            case FILL_COLOR: m.setRuntimeFill(new Color(e.color,true)); break;
            case RESET: m.resetRuntime(); break;
            default: return false;
        }
        return true;
    }
}
