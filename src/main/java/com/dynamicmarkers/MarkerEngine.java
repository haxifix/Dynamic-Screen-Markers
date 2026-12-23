package com.dynamicmarkers;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Pure data and event processing. Caller synchronizes on the engine. */
final class MarkerEngine {
    enum Trigger {
        CLICK("On click"), XP("XP drop / gain"), LOGIN("On login");
        final String label;
        Trigger(String label) { this.label = label; }
        public String toString() { return label; }
    }
    enum EffectType {
        HIDE("Hide marker"), SHOW("Show marker"), TOGGLE("Toggle marker"),
        COLOR("Change border color"), RESET("Reset marker");
        final String label;
        EffectType(String label) { this.label = label; }
        public String toString() { return label; }
    }
    static final class Marker {
        String id = UUID.randomUUID().toString();
        String name = "Marker";
        int x = 20, y = 20, width = 70, height = 40;
        int border = 0xff25c9b0, fill = 0x3025c9b0, thickness = 2;
        boolean initialVisible = true;
        List<Rule> rules = new ArrayList<>();
        transient boolean visible;
        transient int runtimeBorder;
        Rectangle bounds() { return new Rectangle(x, y, width, height); }
        void reset() { visible = initialVisible; runtimeBorder = border; }
        public String toString() { return name; }
    }
    static final class Rule {
        Trigger trigger = Trigger.CLICK;
        String skill = "ANY";
        int minXp = 1;
        boolean enabled = true;
        List<Effect> effects = new ArrayList<>();
        public String toString() { return (enabled ? "" : "[Off] ") + trigger + " (" + effects.size() + ")"; }
    }
    static final class Effect {
        EffectType type = EffectType.HIDE;
        String target;
        int color = 0xffffbd54;
    }
    List<Marker> markers = new ArrayList<>();

    Marker find(String id) {
        for (Marker m : markers) if (m.id.equals(id)) return m;
        return null;
    }
    Marker add(String name, Rectangle b) {
        Marker m = new Marker();
        m.name = name;
        m.x = b.x; m.y = b.y; m.width = b.width; m.height = b.height;
        m.reset(); markers.add(m); return m;
    }
    void remove(Marker marker) {
        markers.remove(marker);
        for (Marker m : markers) for (Rule r : m.rules)
            r.effects.removeIf(e -> marker.id.equals(e.target));
    }
    void reset() { for (Marker m : markers) m.reset(); }

    // Take the list of rules before applying any effects; effects cannot generate other events.
    boolean click(int x, int y) {
        for (int i = markers.size() - 1; i >= 0; i--) {
            Marker m = markers.get(i);
            if (m.visible && m.bounds().contains(x, y)) {
                List<Rule> matched = new ArrayList<>();
                for (Rule r : m.rules) if (r.enabled && r.trigger == Trigger.CLICK) matched.add(r);
                return apply(matched);
            }
        }
        return false;
    }
    boolean event(Trigger trigger, String skill, int xp) {
        List<Rule> matched = new ArrayList<>();
        for (Marker m : markers) for (Rule r : m.rules)
            if (r.enabled && r.trigger == trigger &&
                (trigger != Trigger.XP || (xp >= r.minXp && ("ANY".equals(r.skill) || r.skill.equals(skill)))))
                matched.add(r);
        return apply(matched);
    }
    boolean apply(List<Rule> rules) {
        boolean changed = false;
        for (Rule r : rules) for (Effect e : r.effects) {
            Marker m = find(e.target);
            if (m == null) continue;
            switch (e.type) {
                case HIDE: m.visible = false; break;
                case SHOW: m.visible = true; break;
                case TOGGLE: m.visible = !m.visible; break;
                case COLOR: m.runtimeBorder = e.color; break;
                case RESET: m.reset(); break;
            }
            changed = true;
        }
        return changed;
    }
    void validate() {
        if (markers == null) markers = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        markers.removeIf(m -> m == null || m.id == null || !ids.add(m.id));
        for (Marker m : markers) {
            if (m.name == null || m.name.trim().isEmpty()) m.name = "Marker";
            m.width = Math.max(1, Math.min(10000, m.width));
            m.height = Math.max(1, Math.min(10000, m.height));
            m.thickness = Math.max(1, Math.min(20, m.thickness));
            if (m.rules == null) m.rules = new ArrayList<>();
            m.rules.removeIf(r -> r == null || r.trigger == null);
            for (Rule r : m.rules) {
                if (r.skill == null) r.skill = "ANY";
                r.minXp = Math.max(1, r.minXp);
                if (r.effects == null) r.effects = new ArrayList<>();
                r.effects.removeIf(e -> e == null || e.type == null || find(e.target) == null);
            }
            m.reset();
        }
    }
}
