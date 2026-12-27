package com.dynamicmarkers;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.google.gson.JsonElement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** Per-profile named snapshots. Strings and copied maps do not share mutable marker state. */
final class MarkerPresets {
    private int version=1;
    private String active;
    private Map<String,Snapshot> presets=new LinkedHashMap<>();

    static final class Snapshot {
        private String groups;
        private String markers;
        private Map<String,String> placement;

        Snapshot(String groups,String markers,Map<String,String> placement) {
            this.groups=groups;this.markers=markers;this.placement=new LinkedHashMap<>(placement);
        }
        private static void requireArray(String json){
            if(json==null||!new JsonParser().parse(json).isJsonArray())
                throw new IllegalArgumentException("Invalid snapshot data.");
        }
        List<MarkerGroup> groups(Gson gson){requireArray(groups);return DynamicMarkersPlugin.readGroups(gson,groups);}
        List<ScreenMarker> markers(Gson gson){requireArray(markers);return DynamicMarkersPlugin.readMarkers(gson,markers);}
        @Override public boolean equals(Object other){
            if(!(other instanceof Snapshot))return false;
            Snapshot s=(Snapshot)other;
            return Objects.equals(groups,s.groups)&&Objects.equals(markers,s.markers)&&Objects.equals(placement,s.placement);
        }
        @Override public int hashCode(){return Objects.hash(groups,markers,placement);}
        static Snapshot capture(Gson gson,List<MarkerGroup> groups,List<ScreenMarkerOverlay> overlays,Function<String,String> read){
            Map<String,String> geometry=new LinkedHashMap<>();
            List<ScreenMarker> markers=new ArrayList<>();
            for(ScreenMarkerOverlay overlay:overlays){
                markers.add(overlay.getMarker());
                for(String suffix:DynamicMarkersPlugin.GEOMETRY_SUFFIXES){
                    String key=overlay.getName()+suffix;
                    String value=read.apply(key);
                    if(value!=null)geometry.put(key,value);
                }
            }
            return new Snapshot(gson.toJson(groups),gson.toJson(markers),geometry);
        }
        JsonElement groupsJson(){return new JsonParser().parse(groups);}
        JsonElement markersJson(){return new JsonParser().parse(markers);}
        Map<String,String> placements(){return Collections.unmodifiableMap(placement);}
        static Snapshot empty(){return new Snapshot("[]","[]",Collections.emptyMap());}
        boolean isEmpty(){return equals(empty());}
        // Only touch keys belonging to the explicitly supplied overlays, never arbitrary saved keys.
        void restorePlacement(List<ScreenMarkerOverlay> overlays,BiConsumer<String,String> write){
            for(ScreenMarkerOverlay overlay:overlays)for(String suffix:DynamicMarkersPlugin.GEOMETRY_SUFFIXES){
                String key=overlay.getName()+suffix;
                write.accept(key,placement.get(key)); // null removes stale placement from another preset
            }
        }
    }

    static MarkerPresets read(Gson gson,String json){
        if(json==null||json.isEmpty())return new MarkerPresets();
        MarkerPresets result=gson.fromJson(json,MarkerPresets.class);
        if(result==null||result.version!=1||result.presets==null)throw new IllegalArgumentException("Invalid preset store");
        for(Map.Entry<String,Snapshot> e:result.presets.entrySet()){
            if(!validName(e.getKey())||e.getValue()==null||e.getValue().groups==null
                ||e.getValue().markers==null||e.getValue().placement==null)
                throw new IllegalArgumentException("Invalid saved preset");
            e.getValue().markers=TriggerEngine.migrateRetiredOptions(gson,e.getValue().markers);
        }
        if(result.active!=null&&!result.presets.containsKey(result.active))result.active=null;
        return result;
    }
    static boolean validName(String name){return name!=null&&!name.trim().isEmpty()&&name.length()<=80&&name.equals(name.trim());}
    MarkerPresets copy(){
        MarkerPresets copy=new MarkerPresets();
        copy.active=active;copy.presets.putAll(presets);return copy;
    }
    List<String> names(){return new ArrayList<>(presets.keySet());}
    String active(){return active;}
    Snapshot get(String name){return presets.get(name);}
    boolean dirty(Snapshot current){
        Snapshot saved=get(active);
        return saved==null?!current.isEmpty():!saved.equals(current);
    }
    void save(String name,Snapshot snapshot){
        if(!validName(name)||snapshot==null)throw new IllegalArgumentException("Choose a name between 1 and 80 characters.");
        presets.put(name,snapshot);active=name;
    }
    /** Import as a new saved copy; never change the active workspace or replace an existing preset. */
    String addImported(String preferred,Snapshot snapshot){
        if(!validName(preferred)||snapshot==null)throw new IllegalArgumentException("Invalid configuration name.");
        String name=preferred;
        for(int n=2;presets.containsKey(name);n++){
            String suffix=" ("+n+")";
            name=preferred.substring(0,Math.min(preferred.length(),80-suffix.length())).trim()+suffix;
        }
        presets.put(name,snapshot);return name;
    }
    void select(String name){
        if(name!=null&&!presets.containsKey(name))throw new IllegalArgumentException("Preset does not exist.");
        active=name;
    }
    void delete(String name){
        presets.remove(name);
        if(Objects.equals(active,name))active=null;
    }
}
