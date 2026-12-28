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
    private Player previousPlayer;
    private LocalPoint previousLocal;
    private WorldPoint previousWorld;
    private boolean busySinceTick=true;

    // Observe client ticks as well as game ticks so short animations/movement
    // between game ticks invalidate the entire interval.
    synchronized void observe(Player player){
        LocalPoint local=player==null?null:player.getLocalLocation();
        WorldPoint world=player==null?null:player.getWorldLocation();
        if(player==null||local==null||world==null||player!=previousPlayer
            ||!local.equals(previousLocal)||!world.equals(previousWorld)
            ||player.getAnimation()!=-1||player.getPoseAnimation()!=player.getIdlePoseAnimation()
            ||player.isInteracting())busySinceTick=true;
        previousPlayer=player;previousLocal=local;previousWorld=world;
    }

    synchronized boolean onGameTick(Player player){
        observe(player);
        boolean idle=!busySinceTick;
        busySinceTick=false;
        return idle;
    }

    synchronized void clear(){
        previousPlayer=null;previousLocal=null;previousWorld=null;busySinceTick=true;
    }

    /** Independent elapsed ticks and one-shot latch for each eligible rule. */
    static final class Timers {
        private final Map<TriggerEngine.Rule,Integer> elapsed=new IdentityHashMap<>();

        synchronized List<TriggerEngine.Rule> onTick(boolean idle,List<TriggerEngine.Rule> eligible){
            List<TriggerEngine.Rule> ready=new ArrayList<>();
            if(!idle){elapsed.clear();return ready;}
            elapsed.keySet().retainAll(eligible);
            for(TriggerEngine.Rule rule:eligible){
                int count=elapsed.getOrDefault(rule,0);
                if(count<0)continue; // Already fired during this idle period.
                if(++count>=rule.getIdleTicks()){
                    elapsed.put(rule,-1);ready.add(rule);
                }else elapsed.put(rule,count);
            }
            return ready;
        }

        synchronized void reset(TriggerEngine.Rule rule){elapsed.remove(rule);}
        synchronized void clear(){elapsed.clear();}
    }
}
