package com.dynamicmarkers;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.LongFunction;

/**
 * Runs ordered effect lists in independent, non-blocking sequences.
 * The caller advances the clock once per RuneLite GameTick event.
 */
final class EffectSequencer {
    private long tick;
    private final List<Sequence> pending = new ArrayList<>();

    private static final class Sequence {
        final TriggerEngine.Rule source;
        final List<TriggerEngine.Effect> effects = new ArrayList<>();
        int next;
        long due;

        Sequence(TriggerEngine.Rule source) {
            this.source = source;
            for (TriggerEngine.Effect original : source.effects) {
                if (original == null || original.type == null) continue;
                TriggerEngine.Effect copy = new TriggerEngine.Effect();
                copy.type = original.type;
                copy.target = original.target;
                copy.color = original.color;
                copy.ticks = original.ticks;
                effects.add(copy);
            }
        }

        boolean complete() { return next >= effects.size(); }
    }

    /** Execute each matching rule independently until its first wait or end. */
    synchronized boolean start(List<TriggerEngine.Rule> rules, LongFunction<ScreenMarker> find) {
        boolean changed = false;
        for (TriggerEngine.Rule rule : rules) {
            Sequence sequence = new Sequence(rule);
            changed |= advance(sequence, find);
            if (!sequence.complete()) pending.add(sequence);
        }
        return changed;
    }

    /** Advance exactly one game tick; a wait of 3 resumes on the third subsequent tick. */
    synchronized boolean onTick(LongFunction<ScreenMarker> find) {
        tick++;
        boolean changed = false;
        Iterator<Sequence> iterator = pending.iterator();
        while (iterator.hasNext()) {
            Sequence sequence = iterator.next();
            if (sequence.due > tick) continue;
            changed |= advance(sequence, find);
            if (sequence.complete()) iterator.remove();
        }
        return changed;
    }

    private boolean advance(Sequence sequence, LongFunction<ScreenMarker> find) {
        boolean changed = false;
        while (!sequence.complete()) {
            TriggerEngine.Effect effect = sequence.effects.get(sequence.next++);
            if (effect.type == TriggerEngine.EffectType.WAIT) {
                sequence.due = tick + Math.max(1, effect.ticks);
                break;
            }
            changed |= TriggerEngine.applyEffect(effect, find);
        }
        return changed;
    }

    /** Cancel waiting executions of a removed or disabled trigger. */
    synchronized void cancel(TriggerEngine.Rule rule) {
        pending.removeIf(sequence -> sequence.source == rule);
    }

    /** Cancel every unfinished execution, e.g. reset, logout or profile change. */
    synchronized void clear() {
        pending.clear();
        tick = 0;
    }

    synchronized int pendingCount() { return pending.size(); }
}
