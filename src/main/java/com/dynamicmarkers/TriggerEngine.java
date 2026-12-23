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
        COLOR("Change border color"), RESET("Reset marker");
        private final String label;
        EffectType(String label){this.label=label;}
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
    }
    public static boolean matches(Rule r,Trigger t,String skill,int xp) {
        return r.enabled && r.trigger==t && (t!=Trigger.XP ||
            (xp>=Math.max(1,r.minXp) && ("ANY".equals(r.skill) || skill.equals(r.skill))));
    }
    public static boolean apply(List<Rule> rules,LongFunction<ScreenMarker> find) {
        boolean ran=false;
        for(Rule rule:rules) for(Effect e:rule.effects) {
            ScreenMarker m=find.apply(e.target);
            if(m==null || e.type==null)continue;
            switch(e.type) {
                case HIDE: m.setRuntimeVisibility(false); break;
                case SHOW: m.setRuntimeVisibility(true); break;
                case TOGGLE: m.setRuntimeVisibility(!m.isRuntimeVisible()); break;
                case COLOR: m.setRuntimeColor(new Color(e.color,true)); break;
                case RESET: m.resetRuntime(); break;
            }
            ran=true;
        }
        return ran;
    }
}
