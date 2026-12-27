package com.dynamicmarkers;

import com.google.gson.*;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import net.runelite.client.ui.overlay.OverlayPosition;

/** Versioned, portable single-configuration JSON. No profile or unrelated RuneLite settings. */
final class MarkerConfigurationFile {
    private static final String FORMAT="dynamic-screen-markers";
    private static final int VERSION=1;
    private static final int MAX_BYTES=10*1024*1024;

    final String name;
    final MarkerPresets.Snapshot snapshot;
    MarkerConfigurationFile(String name,MarkerPresets.Snapshot snapshot){
        this.name=name;this.snapshot=snapshot;
    }

    void write(Gson gson,Path path,boolean overwrite) throws IOException {
        JsonObject data=new JsonObject();
        data.addProperty("format",FORMAT);data.addProperty("version",VERSION);data.addProperty("name",name);
        data.add("groups",snapshot.groupsJson());data.add("markers",snapshot.markersJson());
        data.add("placement",gson.toJsonTree(snapshot.placements()));
        byte[] bytes=(gson.newBuilder().setPrettyPrinting().create().toJson(data)+"\n").getBytes(StandardCharsets.UTF_8);
        if(bytes.length>MAX_BYTES)throw new IOException("Configuration exceeds the 10 MB export limit.");
        Path target=path.toAbsolutePath();
        if(!overwrite){
            Files.write(target,bytes,StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE);
            return;
        }
        // Write the replacement beside the destination before replacing the original.
        Path temp=Files.createTempFile(target.getParent(),".dynamic-markers-",".tmp");
        try{
            Files.write(temp,bytes);
            try{Files.move(temp,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
            catch(AtomicMoveNotSupportedException ex){Files.move(temp,target,StandardCopyOption.REPLACE_EXISTING);}
        }finally{Files.deleteIfExists(temp);}
    }

    static MarkerConfigurationFile read(Gson gson,Path path) throws IOException {
        byte[] bytes;
        try(InputStream in=Files.newInputStream(path)){bytes=in.readNBytes(MAX_BYTES+1);}
        if(bytes.length>MAX_BYTES)throw new IOException("Configuration exceeds the 10 MB import limit.");
        try{
            JsonElement parsed=new JsonParser().parse(new String(bytes,StandardCharsets.UTF_8));
            if(!parsed.isJsonObject())throw invalid();
            JsonObject root=parsed.getAsJsonObject();
            if(!FORMAT.equals(string(root.get("format")))||root.get("version")==null
                ||!root.get("version").isJsonPrimitive()||!root.get("version").getAsJsonPrimitive().isNumber()
                ||!Integer.toString(VERSION).equals(root.get("version").getAsString()))
                throw new IllegalArgumentException("Not a supported Dynamic Screen Markers configuration file.");
            String name=string(root.get("name"));
            if(!MarkerPresets.validName(name))throw invalid();
            JsonArray groups=array(root.get("groups")),markers=array(root.get("markers"));
            JsonElement placement=root.get("placement");
            if(placement==null||!placement.isJsonObject())throw invalid();
            Map<String,String> geometry=new LinkedHashMap<>();
            Set<String> allowed=new HashSet<>();
            for(JsonElement marker:markers){
                JsonElement id=marker.getAsJsonObject().get("id");
                if(id==null||!id.isJsonPrimitive()||!id.getAsJsonPrimitive().isNumber())throw invalid();
                long markerId=Long.parseLong(id.getAsString());
                if(markerId<=0)throw invalid();
                for(String suffix:DynamicMarkersPlugin.GEOMETRY_SUFFIXES)allowed.add("dynamicmarker"+markerId+suffix);
            }
            for(Map.Entry<String,JsonElement> entry:placement.getAsJsonObject().entrySet()){
                String key=entry.getKey(),value=string(entry.getValue());
                if(!allowed.contains(key))throw new IllegalArgumentException("Unexpected marker placement key.");
                validatePlacement(key,value);
                geometry.put(key,value);
            }
            return new MarkerConfigurationFile(name,new MarkerPresets.Snapshot(
                gson.toJson(groups),TriggerEngine.migrateRetiredOptions(gson,gson.toJson(markers)),geometry));
        }catch(JsonParseException|IllegalStateException|NumberFormatException ex){
            throw new IllegalArgumentException("Invalid Dynamic Screen Markers configuration file.",ex);
        }
    }

    private static JsonArray array(JsonElement value){
        if(value==null||!value.isJsonArray())throw invalid();
        JsonArray result=value.getAsJsonArray();
        for(JsonElement e:result)if(!e.isJsonObject())throw invalid();
        return result;
    }
    private static String string(JsonElement value){
        if(value==null||!value.isJsonPrimitive()||!value.getAsJsonPrimitive().isString())throw invalid();
        return value.getAsString();
    }
    private static IllegalArgumentException invalid(){return new IllegalArgumentException("Invalid Dynamic Screen Markers configuration file.");}
    // These origin enums are package-private in RuneLite 1.13.10; validate their persisted names.
    private static void requireOrigin(String value,String... choices){
        if(!Arrays.asList(choices).contains(value))throw invalid();
    }
    private static void validatePlacement(String key,String value){
        try{
            if(key.endsWith("_preferredSize")){
                String[] parts=value.split("x",-1);
                if(parts.length!=2||Integer.parseInt(parts[0])<=0||Integer.parseInt(parts[1])<=0)throw invalid();
            }else if(key.endsWith("_preferredLocation")){
                String[] parts=value.split(":",-1);
                if(parts.length!=2)throw invalid();
                Integer.parseInt(parts[0]);Integer.parseInt(parts[1]);
            }else if(key.endsWith("_preferredPosition"))OverlayPosition.valueOf(value);
            else if(key.endsWith("_originX"))requireOrigin(value,"LEFT","CENTER","RIGHT","HUD_CONTAINER_LEFT","HUD_CONTAINER_CENTER","HUD_CONTAINER_RIGHT","CHATBOX_LEFT","CHATBOX_RIGHT");
            else if(key.endsWith("_originY"))requireOrigin(value,"TOP","CENTER","BOTTOM","HUD_CONTAINER_TOP","HUD_CONTAINER_BOTTOM","CHATBOX_TOP");
            else if(key.endsWith("_origin"))requireOrigin(value,"AUTO","MANUAL","SIDEPANEL","CHATBOX","MINIMAP");
            else throw invalid();
        }catch(IllegalArgumentException ex){throw new IllegalArgumentException("Invalid marker placement value.",ex);}
    }
}
