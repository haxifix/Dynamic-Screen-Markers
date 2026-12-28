package com.dynamicmarkers;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.Player;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;

/** Observe the character, not keyboard/mouse inactivity. */
final class PlayerIdleTracker {
    enum State { UNKNOWN, IDLE, ACTIVE }

    private Player previousPlayer;
    private LocalPoint previousLocal;
    private WorldPoint previousWorld;
    private boolean busySinceTick;
    private boolean unknownSinceTick=true;

    // Observe client ticks as well as game ticks so short animations/movement
    // between game ticks invalidate the entire interval.
    synchronized void observe(Player player){
        LocalPoint local=player==null?null:player.getLocalLocation();
        WorldPoint world=player==null?null:player.getWorldLocation();
        if(player==null||local==null||world==null||player!=previousPlayer
            ||previousLocal==null||previousWorld==null)unknownSinceTick=true;
        else if(!local.equals(previousLocal)||!world.equals(previousWorld)
            ||player.getAnimation()!=-1||player.getPoseAnimation()!=player.getIdlePoseAnimation()
            ||player.isInteracting())busySinceTick=true;
        previousPlayer=player;previousLocal=local;previousWorld=world;
    }

    synchronized State onGameTick(Player player){
        observe(player);
        State state=unknownSinceTick?State.UNKNOWN:busySinceTick?State.ACTIVE:State.IDLE;
        busySinceTick=false;unknownSinceTick=false;
        return state;
    }

    synchronized void clear(){
        previousPlayer=null;previousLocal=null;previousWorld=null;busySinceTick=false;unknownSinceTick=true;
    }

    /** Independent elapsed ticks and one-shot latch for each eligible rule. */
    static final class Timers {
        private final Map<TriggerEngine.Rule,Integer> elapsed=new IdentityHashMap<>();

        private State previous=State.UNKNOWN;

        synchronized List<TriggerEngine.Rule> onTick(State state,List<TriggerEngine.Rule> eligible){
            List<TriggerEngine.Rule> ready=new ArrayList<>();
            boolean becameActive=previous==State.IDLE&&state==State.ACTIVE;
            previous=state;
            if(state!=State.IDLE){
                elapsed.clear();
                if(becameActive)for(TriggerEngine.Rule rule:eligible)
                    if(rule.trigger==TriggerEngine.Trigger.PLAYER_ACTIVE)ready.add(rule);
                return ready;
            }
            elapsed.keySet().retainAll(eligible);
            for(TriggerEngine.Rule rule:eligible){
                if(rule.trigger!=TriggerEngine.Trigger.PLAYER_IDLE)continue;
                int count=elapsed.getOrDefault(rule,0);
                if(count<0)continue; // Already fired during this idle period.
                if(++count>=rule.getIdleTicks()){
                    elapsed.put(rule,-1);ready.add(rule);
                }else elapsed.put(rule,count);
            }
            return ready;
        }

        synchronized void reset(TriggerEngine.Rule rule){elapsed.remove(rule);}
        synchronized void clear(){elapsed.clear();previous=State.UNKNOWN;}
    }
}
