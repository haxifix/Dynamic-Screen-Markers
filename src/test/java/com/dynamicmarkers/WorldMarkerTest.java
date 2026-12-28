package com.dynamicmarkers;

import com.google.gson.*;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.image.BufferedImage;
import java.lang.reflect.*;
import java.util.*;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;
import net.runelite.api.*;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.MenuOpened;
import org.junit.Test;
import static org.junit.Assert.*;

public class WorldMarkerTest {
    private static final int BASE=3200,OBJECT=123,NPC_ID=456;
    private static <T> T proxy(Class<T> type,InvocationHandler handler){
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},handler));
    }
    private static Object zero(Method m){
        Class<?> t=m.getReturnType();
        if(t==boolean.class)return false;if(t==int.class)return 0;if(t==float.class)return 0f;
        if(t==long.class)return 0L;if(t==double.class)return 0d;return null;
    }
    private static final class Entry {
        MenuAction action;String option,target;int id,sx,sy,insertIndex;NPC npc;Consumer<MenuEntry> callback;
        final MenuEntry entry;
        Entry(MenuAction action,int id,int sx,int sy,String target,NPC npc){
            this.action=action;this.id=id;this.sx=sx;this.sy=sy;this.target=target;this.npc=npc;
            entry=proxy(MenuEntry.class,(p,m,a)->{
                switch(m.getName()){
                    case "getType":return this.action;
                    case "getOption":return option;
                    case "getTarget":return this.target;
                    case "getIdentifier":return this.id;
                    case "getParam0":return this.sx;
                    case "getParam1":return this.sy;
                    case "getWorldViewId":return WorldView.TOPLEVEL;
                    case "getNpc":return this.npc;
                    case "setType":this.action=(MenuAction)a[0];return p;
                    case "setOption":option=(String)a[0];return p;
                    case "setTarget":this.target=(String)a[0];return p;
                    case "setForceLeftClick":return p;
                    case "onClick":if(a!=null&&a.length>0){callback=(Consumer<MenuEntry>)a[0];return p;}return callback;
                    default:return zero(m);
                }
            });
        }
    }
    private static Model model(Shape shape,boolean boundingBox){
        if(shape==null)return null;
        int[] x,y,a,b,c;
        if(shape instanceof Polygon){
            Polygon p=(Polygon)shape;
            x=Arrays.copyOf(p.xpoints,p.npoints);y=Arrays.copyOf(p.ypoints,p.npoints);
            a=new int[]{0};b=new int[]{2};c=new int[]{1};
        }else{
            Rectangle r=shape.getBounds();
            x=new int[]{r.x,r.x,r.x+r.width,r.x+r.width};
            y=new int[]{r.y,r.y+r.height,r.y+r.height,r.y};
            a=new int[]{0,0};b=new int[]{1,2};c=new int[]{2,3};
        }
        float[] vx=new float[x.length],vy=new float[y.length],vz=new float[x.length];
        for(int v=0;v<x.length;v++){vx[v]=x[v]-300;vy[v]=y[v]-200;}
        return proxy(Model.class,(p,m,args)->{
            switch(m.getName()){
                case "getVerticesCount":return vx.length;
                case "getVerticesX":return vx;
                case "getVerticesY":return vy;
                case "getVerticesZ":return vz;
                case "getFaceCount":return a.length;
                case "getFaceColors3":return new int[a.length];
                case "useBoundingBox":return boundingBox;
                case "getAABB":
                    Rectangle bounds=shape.getBounds();
                    return proxy(AABB.class,(box,method,params)->{
                        switch(method.getName()){
                            case "getCenterX":return bounds.x+bounds.width/2-300;
                            case "getCenterY":return bounds.y+bounds.height/2-200;
                            case "getCenterZ":return 0;
                            case "getExtremeX":return bounds.width/2+10;
                            case "getExtremeY":return bounds.height/2+10;
                            case "getExtremeZ":return 10;
                            default:return zero(method);
                        }
                    });
                case "getFaceIndices1":return a;
                case "getFaceIndices2":return b;
                case "getFaceIndices3":return c;
                default:return zero(m);
            }
        });
    }
    private static final class Actor {
        WorldPoint location=new WorldPoint(BASE+3,BASE+3,0);
        Shape hull=new Polygon(new int[]{100,150,100},new int[]{100,150,150},3);
        final NPC npc;
        boolean boundingBox;
        WorldView modelView;
        Actor(int index){
            npc=proxy(NPC.class,(p,m,a)->{
                switch(m.getName()){
                    case "getIndex":return index;
                    case "getId":return NPC_ID;
                    case "getName":return "Guard";
                    case "getWorldLocation":return location;
                    case "getConvexHull":return hull;
                    case "getWorldView":return modelView;
                    case "getLocalLocation":return new LocalPoint(448,448,WorldView.TOPLEVEL);
                    case "getFootprintSize":return 1;
                    case "getModel":return model(hull,boundingBox);
                    default:return zero(m);
                }
            });
        }
    }
    private static final class Game {
        final Tile[][][] tiles=new Tile[4][12][12];
        final List<NPC> npcs=new ArrayList<>();
        final List<Entry> added=new ArrayList<>();
        final Actor actor=new Actor(7);
        final Actor duplicate=new Actor(8);
        final WorldView view;
        WorldView modelView;
        final Client client;
        final GameObject object;
        final Tile ground;
        Shape objectHull=new Rectangle(26,46,18,48);
        Shape objectClickbox=new Rectangle(20,40,30,60);
        boolean objectPresent=true,shift=true;
        Tile selected;
        net.runelite.api.Point mouse;
        int plane,offset;
        Game(){
            npcs.add(actor.npc);npcs.add(duplicate.npc);
            object=proxy(GameObject.class,(p,m,a)->{
                if(m.getName().equals("getId"))return OBJECT;
                if(m.getName().equals("getConvexHull"))return objectHull;
                if(m.getName().equals("getClickbox"))return objectClickbox;
                if(m.getName().equals("getWorldView"))return modelView;
                if(m.getName().equals("getX")||m.getName().equals("getY"))return 448;
                return zero(m);
            });
            tiles[0][2][2]=tile(2,2,true);
            ground=tile(3,3,false);tiles[0][3][3]=ground;selected=ground;
            int[][][] heights=new int[4][105][105];byte[][][] settings=new byte[4][104][104];
            Scene scene=proxy(Scene.class,(p,m,a)->{
                switch(m.getName()){
                    case "getTiles":return tiles;
                    case "getTileHeights":return heights;
                    case "getWorldViewId":return WorldView.TOPLEVEL;
                    case "getExtendedTileSettings":return settings;
                    default:return zero(m);
                }
            });
            IndexedObjectSet<?> actors=proxy(IndexedObjectSet.class,(p,m,a)->{
                if(m.getName().equals("iterator"))return npcs.iterator();
                if(m.getName().equals("byIndex"))return npcs.stream().filter(n->n.getIndex()==(Integer)a[0]).findFirst().orElse(null);
                return zero(m);
            });
            Projection projection=proxy(Projection.class,(p,m,a)->{
                if(!m.getName().equals("project"))return zero(m);
                float[] out=a.length==4?(float[])a[3]:new float[3];
                out[0]=((Float)a[0])-448+offset;
                out[1]=((Float)a[2])-448;
                out[2]=600;
                return out;
            });
            view=proxy(WorldView.class,(p,m,a)->{
                switch(m.getName()){
                    case "getId":return WorldView.TOPLEVEL;
                    case "getScene":return scene;
                    case "getPlane":return plane;
                    case "getBaseX":case "getBaseY":return BASE;
                    case "getSelectedSceneTile":return selected;
                    case "npcs":return actors;
                    case "getTileHeights":return heights;
                    case "getTileSettings":return settings;
                    case "getSizeX":case "getSizeY":return 104;
                    case "getCanvasProjection":case "getMainWorldProjection":return projection;
                    case "isTopLevel":case "contains":return true;
                    default:return zero(m);
                }
            });
            Projection meshProjection=proxy(Projection.class,(p,m,a)->{
                if(!m.getName().equals("project"))return zero(m);
                return new float[]{((Float)a[0])-448,((Float)a[1]),512};
            });
            modelView=proxy(WorldView.class,(p,m,a)->{
                if(m.getName().equals("getCanvasProjection"))return meshProjection;
                return zero(m);
            });
            actor.modelView=modelView;duplicate.modelView=modelView;
            Menu menu=proxy(Menu.class,(p,m,a)->{
                if(m.getName().equals("createMenuEntry")){
                    Entry e=new Entry(MenuAction.RUNELITE,0,0,0,"",null);e.insertIndex=(Integer)a[0];added.add(e);return e.entry;
                }
                return zero(m);
            });
            client=proxy(Client.class,(p,m,a)->{
                switch(m.getName()){
                    case "getGameState":return GameState.LOGGED_IN;
                    case "isKeyPressed":return shift;
                    case "getTopLevelWorldView":case "getWorldView":return view;
                    case "getMenu":return menu;
                    case "getMouseCanvasPosition":return mouse;
                    case "getPlane":return plane;
                    case "getTileHeights":return heights;
                    case "getTileSettings":return settings;
                    case "getViewportWidth":return 600;
                    case "getViewportHeight":return 400;
                    case "getScale":case "get3dZoom":return 512;
                    case "getCameraX":return 448-offset;
                    case "getCameraY":return 0;
                    case "getCameraZ":return -50;
                    case "getCameraPitch":return 128;
                    case "getCameraFpX":return (float)(448-offset);
                    case "getCameraFpY":return 0f;
                    case "getCameraFpZ":return -448f;
                    case "getCameraFpPitch":return 256f;
                    default:return zero(m);
                }
            });
        }
        Tile tile(int sx,int sy,boolean withObject){
            return proxy(Tile.class,(p,m,a)->{
                switch(m.getName()){
                    case "getWorldLocation":return new WorldPoint(BASE+sx,BASE+sy,0);
                    case "getLocalLocation":return new LocalPoint(sx*128+64,sy*128+64,WorldView.TOPLEVEL);
                    case "getGameObjects":return withObject&&objectPresent?new GameObject[]{object}:new GameObject[0];
                    default:return zero(m);
                }
            });
        }
        MenuEntry[] entries(){
            return new MenuEntry[]{
                new Entry(MenuAction.CANCEL,0,0,0,"",null).entry,
                new Entry(MenuAction.GAME_OBJECT_FIRST_OPTION,OBJECT,2,2,"<col=ffff>Door",null).entry,
                new Entry(MenuAction.EXAMINE_OBJECT,OBJECT,2,2,"Door",null).entry,
                new Entry(MenuAction.NPC_FIRST_OPTION,7,0,0,"<col=ffff00>Guard <col=ff0000>(level-21)",actor.npc).entry,
                new Entry(MenuAction.EXAMINE_NPC,7,0,0,"Guard",actor.npc).entry,
                new Entry(MenuAction.WALK,0,3,3,"",null).entry,
                new Entry(MenuAction.CC_OP,1,0,0,"Inventory",null).entry
            };
        }
    }
    private static ScreenMarkerOverlay marker(Game g,WorldMarkerAnchor.Selection selection){
        ScreenMarker marker=new ScreenMarker(1,selection.name,3,Color.GREEN,new Color(255,0,0,100),true,false);
        marker.setWorldAnchor(selection.anchor);
        ScreenMarkerOverlay overlay=new ScreenMarkerOverlay(marker,g.client);overlay.seedWorldMarker(selection);return overlay;
    }
    @Test public void menuTargetsDeduplicateActionsAndIgnoreWidgets(){
        Game g=new Game();
        List<WorldMarkerAnchor.Selection> targets=WorldMarkerAnchor.menuTargets(g.client,g.entries());
        assertEquals(3,targets.size());assertEquals("Door",targets.get(0).name);
        assertEquals(WorldMarkerAnchor.Kind.OBJECT,targets.get(0).anchor.getKind());
        assertEquals(WorldMarkerAnchor.Kind.NPC,targets.get(1).anchor.getKind());
        assertSame(g.actor.npc,targets.get(1).npc);
        assertEquals(WorldMarkerAnchor.Kind.TILE,targets.get(2).anchor.getKind());
        assertEquals("Tile",targets.get(2).target);
        assertEquals("<col=ffff>Door",targets.get(0).target);
        assertEquals("<col=ffff00>Guard <col=ff0000>(level-21)",targets.get(1).target);
        assertEquals(new WorldPoint(BASE+3,BASE+3,0),targets.get(2).anchor.point());
    }

    @Test public void nonInteractiveObjectOnHoveredTileGetsItsOwnMenuTarget(){
        Game g=new Game();g.selected=g.tiles[0][2][2];g.mouse=new net.runelite.api.Point(22,44);
        List<WorldMarkerAnchor.Selection> targets=WorldMarkerAnchor.menuTargets(g.client,
            new MenuEntry[]{new Entry(MenuAction.WALK,0,2,2,"",null).entry});
        assertEquals(2,targets.size());assertEquals(WorldMarkerAnchor.Kind.TILE,targets.get(0).anchor.getKind());
        assertEquals(WorldMarkerAnchor.Kind.OBJECT,targets.get(1).anchor.getKind());
        assertEquals(OBJECT,targets.get(1).anchor.getId());
    }

    @Test public void objectClickboxFollowsProjectionAndHidesWhenNotPresent(){
        Game g=new Game();ScreenMarkerOverlay o=marker(g,WorldMarkerAnchor.menuTargets(g.client,g.entries()).get(0));
        assertFalse(o.isMovable());assertFalse(o.isResizable());
        BufferedImage image=new BufferedImage(600,400,BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics=image.createGraphics();
        try{
            o.render(graphics);assertEquals(g.objectClickbox.getBounds(),o.getRenderedBounds());assertTrue(o.containsPoint(22,44));assertFalse(g.objectHull.contains(22,44));
            assertTrue(new Color(image.getRGB(22,44),true).getAlpha()>0);
            g.objectClickbox=new Rectangle(70,90,40,40);o.render(graphics);
            assertEquals(g.objectClickbox.getBounds(),o.getRenderedBounds());assertFalse(o.containsPoint(35,55));
            g.objectClickbox=null;o.render(graphics);assertTrue(o.getRenderedBounds().isEmpty());
            g.objectClickbox=new Rectangle(70,90,40,40);g.objectPresent=false;o.render(graphics);assertTrue(o.getRenderedBounds().isEmpty());
            g.objectPresent=true;g.plane=1;o.render(graphics);assertTrue(o.getRenderedBounds().isEmpty());
            g.plane=0;o.getMarker().setRuntimeVisibility(false);o.render(graphics);assertTrue(o.getRenderedBounds().isEmpty());
        }finally{graphics.dispose();}
    }

    @Test public void npcTracksExactActorAndUsesShapeHitTesting(){
        Game g=new Game();ScreenMarkerOverlay o=marker(g,WorldMarkerAnchor.menuTargets(g.client,g.entries()).get(1));
        Graphics2D graphics=new BufferedImage(600,400,BufferedImage.TYPE_INT_ARGB).createGraphics();
        try{
            o.render(graphics);assertEquals(new Rectangle(95,95,60,60),o.getRenderedBounds());
            assertFalse(g.actor.hull.contains(145,105));assertTrue(o.containsPoint(145,105));
            assertTrue(o.containsPoint(105,145));assertFalse(o.containsPoint(94,120));
            g.actor.location=new WorldPoint(BASE+30,BASE+30,0);
            g.actor.hull=new Rectangle(250,200,40,50);
            o.render(graphics);assertEquals(new Rectangle(245,195,50,60),o.getRenderedBounds());
            // No match outside the saved nearby spawn region.
            g.npcs.removeIf(n->n==g.actor.npc);g.duplicate.location=new WorldPoint(BASE+40,BASE+40,0);
            o.render(graphics);assertTrue(o.getRenderedBounds().isEmpty());
        }finally{graphics.dispose();}
    }

    @Test public void groundTileUsesPerspectiveAndCameraProjection(){
        Game g=new Game();ScreenMarkerOverlay o=marker(g,WorldMarkerAnchor.menuTargets(g.client,g.entries()).get(2));
        Graphics2D graphics=new BufferedImage(600,400,BufferedImage.TYPE_INT_ARGB).createGraphics();
        try{
            o.render(graphics);Rectangle first=o.getRenderedBounds();assertFalse(first.isEmpty());
            g.offset=70;o.render(graphics);assertFalse(o.getRenderedBounds().isEmpty());assertNotEquals(first,o.getRenderedBounds());
            g.plane=1;o.render(graphics);assertTrue(o.getRenderedBounds().isEmpty());
        }finally{graphics.dispose();}
    }

    private static void inject(DynamicMarkersPlugin plugin,String field,Object value)throws Exception{
        Field f=DynamicMarkersPlugin.class.getDeclaredField(field);f.setAccessible(true);f.set(plugin,value);
    }
    @Test public void shiftMenuCallbackCreatesUngroupedMarkerAndPersistsAnchor()throws Exception{
        Game game=new Game();
        DynamicMarkersPlugin plugin=new DynamicMarkersPlugin(){
            @Override public void updateConfig(){}
            @Override void registerMarkerOverlay(ScreenMarkerOverlay o){}
            @Override void removeMarkerOverlay(ScreenMarkerOverlay o){}
        };
        inject(plugin,"active",true);inject(plugin,"client",game.client);
        MenuOpened event=new MenuOpened();event.setMenuEntries(game.entries());
        game.shift=false;plugin.onMenuOpened(event);assertTrue(game.added.isEmpty());
        game.shift=true;plugin.onMenuOpened(event);assertEquals(3,game.added.size());
        Entry entry=game.added.get(0);
        assertEquals("Add Dynamic Marker",entry.option);assertEquals("<col=ffff>Door",entry.target);assertEquals(1,entry.insertIndex);assertEquals(MenuAction.RUNELITE,entry.action);
        assertNotNull(entry.callback);entry.callback.accept(entry.entry);
        SwingUtilities.invokeAndWait(()->{});
        assertEquals(1,plugin.getScreenMarkers().size());
        ScreenMarker m=plugin.getScreenMarkers().get(0).getMarker();assertTrue(m.isAnchored());assertNull(m.getGroupId());assertTrue(m.hasValidWorldAnchor());
        Gson gson=new GsonBuilder().registerTypeAdapter(Color.class,(JsonSerializer<Color>)(col,t,ctx)->new JsonPrimitive(col.getRGB()))
            .registerTypeAdapter(Color.class,(JsonDeserializer<Color>)(j,t,ctx)->new Color(j.getAsInt(),true)).create();
        java.nio.file.Path file=java.nio.file.Files.createTempFile("world-markers-",".json");
        ScreenMarker restored;
        try{
            MarkerPresets.Snapshot snapshot=MarkerPresets.Snapshot.capture(gson,new ArrayList<>(),plugin.getScreenMarkers(),key->null);
            new MarkerConfigurationFile("World markers",snapshot).write(gson,file,true);
            restored=MarkerConfigurationFile.read(gson,file).snapshot.markers(gson).get(0);
        }finally{java.nio.file.Files.deleteIfExists(file);}
        assertEquals(m.getWorldAnchor(),restored.getWorldAnchor());assertTrue(restored.hasValidWorldAnchor());
        restored.setAnchorWidget(123);assertFalse(restored.hasValidWorldAnchor());
        // The same target offers removal, not another Add option; it is still below native actions.
        game.added.clear();plugin.onMenuOpened(event);
        assertEquals("Remove Dynamic Markers",game.added.get(0).option);
        assertEquals("Add Dynamic Marker",game.added.get(1).option);
        game.added.get(0).callback.accept(game.added.get(0).entry);SwingUtilities.invokeAndWait(()->{});
        assertTrue(plugin.getScreenMarkers().isEmpty());
        assertTrue(plugin.beginMarkerCreation(null));game.added.clear();plugin.onMenuOpened(event);assertTrue(game.added.isEmpty());
        plugin.finishCreation(true);
    }
    @Test public void movingNpcRemovalIdentifiesLiveActorAndRemovesAllMatchingMarkers()throws Exception{
        Game game=new Game();
        DynamicMarkersPlugin plugin=new DynamicMarkersPlugin(){
            @Override public void updateConfig(){}
            @Override void registerMarkerOverlay(ScreenMarkerOverlay o){}
            @Override void removeMarkerOverlay(ScreenMarkerOverlay o){}
        };
        inject(plugin,"active",true);inject(plugin,"client",game.client);
        WorldMarkerAnchor.Selection npc=WorldMarkerAnchor.menuTargets(game.client,game.entries()).get(1);
        plugin.addWorldMarker(npc);plugin.addWorldMarker(npc);
        game.actor.location=new WorldPoint(BASE+10,BASE+10,0);
        MenuOpened event=new MenuOpened();event.setMenuEntries(new MenuEntry[]{
            new Entry(MenuAction.CANCEL,0,0,0,"",null).entry,
            new Entry(MenuAction.NPC_FIRST_OPTION,7,0,0,"<col=ffff00>Guard",game.actor.npc).entry,
            new Entry(MenuAction.NPC_FIRST_OPTION,8,0,0,"<col=ffff00>Guard",game.duplicate.npc).entry
        });
        plugin.onMenuOpened(event);
        assertEquals(2,game.added.size());
        assertEquals("Remove Dynamic Markers",game.added.get(0).option);
        assertEquals("Add Dynamic Marker",game.added.get(1).option);
        game.added.get(0).callback.accept(game.added.get(0).entry);SwingUtilities.invokeAndWait(()->{});
        assertTrue(plugin.getScreenMarkers().isEmpty());
    }

    @Test public void nativeClickboxPreservesConcaveGapsInsteadOfDrawingEnclosingHull(){
        Game g=new Game();
        java.awt.geom.Area box=new java.awt.geom.Area(new Rectangle(20,20,20,60));
        box.add(new java.awt.geom.Area(new Rectangle(40,60,40,20)));
        g.objectClickbox=box;
        ScreenMarkerOverlay o=marker(g,WorldMarkerAnchor.menuTargets(g.client,g.entries()).get(0));
        BufferedImage image=new BufferedImage(600,400,BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics=image.createGraphics();
        try{
            o.render(graphics);
            assertEquals(new Rectangle(20,20,60,60),o.getRenderedBounds());
            assertTrue(o.containsPoint(30,30));assertTrue(o.containsPoint(60,70));
            assertFalse(o.containsPoint(60,30));assertEquals(0,image.getRGB(60,30));
        }finally{graphics.dispose();}
    }

    @Test public void overlappingClickboxPartsAreUnionedWithoutInteriorHoles(){
        Game g=new Game();
        Polygon left=new Polygon(new int[]{20,60,60,20},new int[]{20,20,60,60},4);
        Polygon right=new Polygon(new int[]{40,80,80,40},new int[]{20,20,60,60},4);
        g.objectClickbox=new net.runelite.api.geometry.Shapes<>(left,right);
        ScreenMarkerOverlay o=marker(g,WorldMarkerAnchor.menuTargets(g.client,g.entries()).get(0));
        BufferedImage image=new BufferedImage(600,400,BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics=image.createGraphics();
        try{
            o.render(graphics);
            assertTrue(o.containsPoint(50,40));assertTrue(o.containsPoint(25,40));assertTrue(o.containsPoint(75,40));
            assertEquals(new Rectangle(20,20,60,40),o.getRenderedBounds());
            assertTrue(new Color(image.getRGB(50,40),true).getAlpha()>0);
        }finally{graphics.dispose();}
    }

    @Test public void npcBoundingBoxPickingUsesWiderHullAndHidesWithoutModel(){
        Game g=new Game();g.actor.boundingBox=true;
        ScreenMarkerOverlay o=marker(g,WorldMarkerAnchor.menuTargets(g.client,g.entries()).get(1));
        Graphics2D graphics=new BufferedImage(600,400,BufferedImage.TYPE_INT_ARGB).createGraphics();
        try{
            o.render(graphics);
            assertEquals(new Rectangle(90,90,70,70),o.getRenderedBounds());
            assertTrue(o.containsPoint(92,120));assertFalse(o.containsPoint(89,120));
            g.actor.hull=null;o.render(graphics);assertTrue(o.getRenderedBounds().isEmpty());
        }finally{graphics.dispose();}
    }

    @Test public void tileRemovalLeavesOtherTargetsAndCleansEffects()throws Exception{
        Game game=new Game();
        DynamicMarkersPlugin plugin=new DynamicMarkersPlugin(){
            @Override public void updateConfig(){}
            @Override void registerMarkerOverlay(ScreenMarkerOverlay o){}
            @Override void removeMarkerOverlay(ScreenMarkerOverlay o){}
        };
        inject(plugin,"active",true);inject(plugin,"client",game.client);
        List<WorldMarkerAnchor.Selection> selections=WorldMarkerAnchor.menuTargets(game.client,game.entries());
        ScreenMarkerOverlay object=plugin.addWorldMarker(selections.get(0));
        ScreenMarkerOverlay tile=plugin.addWorldMarker(selections.get(2));
        TriggerEngine.Rule rule=new TriggerEngine.Rule();
        TriggerEngine.Effect effect=new TriggerEngine.Effect();effect.target=tile.getMarker().getId();rule.effects.add(effect);
        object.getMarker().getRules().add(rule);
        MenuOpened event=new MenuOpened();event.setMenuEntries(game.entries());
        plugin.onMenuOpened(event);
        Entry tileEntry=game.added.stream().filter(e->"Tile".equals(e.target)).findFirst().get();
        assertEquals("Remove Dynamic Markers",tileEntry.option);assertEquals(3,tileEntry.insertIndex);
        tileEntry.callback.accept(tileEntry.entry);SwingUtilities.invokeAndWait(()->{});
        assertEquals(1,plugin.getScreenMarkers().size());assertSame(object,plugin.getScreenMarkers().get(0));
        assertTrue(rule.effects.isEmpty());
    }

}
