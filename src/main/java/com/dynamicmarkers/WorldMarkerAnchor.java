package com.dynamicmarkers;

import java.awt.Shape;
import java.awt.geom.Area;
import java.util.*;
import net.runelite.api.*;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;

/** Persistent world identity; live NPC references are never serialized. */
public final class WorldMarkerAnchor {
    public enum Kind { OBJECT, NPC, TILE }
    private final Kind kind;
    private final int id,x,y,plane;
    private final boolean instanced;

    WorldMarkerAnchor(Kind kind,int id,WorldPoint point,boolean instanced){
        this.kind=kind;this.id=id;this.x=point.getX();this.y=point.getY();this.plane=point.getPlane();this.instanced=instanced;
    }
    public Kind getKind(){return kind;}
    public int getId(){return id;}
    WorldPoint point(){return new WorldPoint(x,y,plane);}
    boolean valid(){return kind!=null&&x>=0&&x<16384&&y>=0&&y<16384&&plane>=0&&plane<=3
        &&(kind==Kind.TILE?id==-1:id>=0);}
    @Override public boolean equals(Object other){
        if(!(other instanceof WorldMarkerAnchor))return false;
        WorldMarkerAnchor a=(WorldMarkerAnchor)other;
        return kind==a.kind&&id==a.id&&x==a.x&&y==a.y&&plane==a.plane&&instanced==a.instanced;
    }
    @Override public int hashCode(){return Objects.hash(kind,id,x,y,plane,instanced);}

    static final class Selection {
        final WorldMarkerAnchor anchor;
        final String name,target;
        final NPC npc;
        final WorldPoint actual;
        Selection(WorldMarkerAnchor anchor,String name,String target,NPC npc,WorldPoint actual){
            this.anchor=anchor;this.name=name;this.target=target;this.npc=npc;this.actual=actual;
        }
    }

    /** Select menu targets once, before the mouse moves to the menu itself. */
    static List<Selection> menuTargets(Client client,MenuEntry[] entries){
        WorldView view=client.getTopLevelWorldView();
        if(view==null||view.getScene()==null||entries==null)return Collections.emptyList();
        List<Selection> result=new ArrayList<>();
        Set<String> seen=new HashSet<>();
        Set<TileObject> namedObjects=Collections.newSetFromMap(new IdentityHashMap<>());
        Tile hoveredGround=null;
        for(MenuEntry entry:entries){
            if(entry==null||entry.getType()==null)continue;
            int viewId=entry.getWorldViewId();
            if(viewId!=-1&&viewId!=view.getId())continue; // Top-level scene, including instances.
            Selection selection=null;
            switch(entry.getType()){
                case NPC_FIRST_OPTION: case NPC_SECOND_OPTION: case NPC_THIRD_OPTION:
                case NPC_FOURTH_OPTION: case NPC_FIFTH_OPTION: case EXAMINE_NPC:
                case ITEM_USE_ON_NPC: case WIDGET_TARGET_ON_NPC:
                    NPC npc=entry.getNpc();
                    if(npc==null&&view.npcs()!=null)npc=view.npcs().byIndex(entry.getIdentifier());
                    if(npc!=null&&npc.getWorldLocation()!=null){
                        WorldPoint actual=npc.getWorldLocation();
                        WorldPoint saved=canonical(view,npc.getLocalLocation(),actual);
                        String name=plain(npc.getName(),"NPC "+npc.getId());
                        if(saved!=null)selection=new Selection(new WorldMarkerAnchor(Kind.NPC,npc.getId(),saved,view.isInstance()),name,name,npc,actual);
                    }
                    break;
                case GAME_OBJECT_FIRST_OPTION: case GAME_OBJECT_SECOND_OPTION: case GAME_OBJECT_THIRD_OPTION:
                case GAME_OBJECT_FOURTH_OPTION: case GAME_OBJECT_FIFTH_OPTION: case EXAMINE_OBJECT:
                case ITEM_USE_ON_GAME_OBJECT: case WIDGET_TARGET_ON_GAME_OBJECT:
                    Tile tile=tileAt(view,view.getPlane(),entry.getParam0(),entry.getParam1());
                    TileObject object=findObject(client,tile,entry.getIdentifier(),true);
                    if(object!=null&&tile!=null&&tile.getWorldLocation()!=null){
                        namedObjects.add(object);
                        WorldPoint actual=tile.getWorldLocation();
                        WorldPoint saved=canonical(view,tile.getLocalLocation(),actual);
                        String name=plain(entry.getTarget(),"Object "+object.getId());
                        if(saved!=null)selection=new Selection(new WorldMarkerAnchor(Kind.OBJECT,object.getId(),saved,view.isInstance()),name,name,null,actual);
                    }
                    break;
                case WALK:
                    Tile ground=view.getSelectedSceneTile();
                    hoveredGround=ground;
                    if(ground!=null&&ground.getWorldLocation()!=null){
                        WorldPoint actual=ground.getWorldLocation();
                        WorldPoint saved=canonical(view,ground.getLocalLocation(),actual);
                        if(saved!=null)selection=new Selection(new WorldMarkerAnchor(Kind.TILE,-1,saved,view.isInstance()),
                            "Ground tile","Tile ("+saved.getX()+", "+saved.getY()+")",null,actual);
                    }
                    break;
                default:break;
            }
            if(selection!=null&&selection.anchor.valid()){
                String key=selection.anchor.kind+":"+selection.anchor.id+":"+selection.actual
                    +(selection.npc==null?"":":"+selection.npc.getIndex());
                if(seen.add(key))result.add(selection);
            }
        }
        // Non-interactable decorative/ground/wall objects may have no menu entry.
        // Offer them when the cursor hits an object on the selected scene tile.
        if(hoveredGround!=null&&hoveredGround.getWorldLocation()!=null){
            net.runelite.api.Point mouse=client.getMouseCanvasPosition();
            if(mouse!=null){
                for(TileObject object:objectsAt(hoveredGround)){
                    if(object==null||namedObjects.contains(object))continue;
                    Shape shape=objectShape(object);
                    if(shape==null||!shape.contains(mouse.getX(),mouse.getY()))continue;
                    WorldPoint actual=hoveredGround.getWorldLocation();
                    WorldPoint saved=canonical(view,hoveredGround.getLocalLocation(),actual);
                    if(saved==null)continue;
                    ObjectComposition def=client.getObjectDefinition(object.getId());
                    String name=plain(def==null?null:def.getName(),"Object "+object.getId());
                    WorldMarkerAnchor anchor=new WorldMarkerAnchor(Kind.OBJECT,object.getId(),saved,view.isInstance());
                    String key=anchor.kind+":"+anchor.id+":"+actual;
                    if(anchor.valid()&&seen.add(key))result.add(new Selection(anchor,name,name,null,actual));
                }
            }
        }
        return result;
    }

    private static String plain(String s,String fallback){
        if(s==null)return fallback;
        String clean=s.replaceAll("<[^>]*>","").trim();
        return clean.isEmpty()?fallback:clean;
    }
    private static WorldPoint canonical(WorldView view,LocalPoint local,WorldPoint actual){
        if(!view.isInstance())return actual;
        return local==null?null:WorldPoint.fromLocalInstance(view.getScene(),local,actual.getPlane());
    }

    private static Tile tileAt(WorldView view,int plane,int sx,int sy){
        if(view==null||view.getScene()==null||plane<0||sx<0||sy<0)return null;
        Tile[][][] tiles=view.getScene().getTiles();
        if(tiles==null||plane>=tiles.length||tiles[plane]==null||sx>=tiles[plane].length
            ||tiles[plane][sx]==null||sy>=tiles[plane][sx].length)return null;
        return tiles[plane][sx][sy];
    }
    private static Tile tileAt(WorldView view,WorldPoint point){
        return tileAt(view,point.getPlane(),point.getX()-view.getBaseX(),point.getY()-view.getBaseY());
    }
    private static boolean matches(Client client,TileObject object,int id,boolean transformed){
        if(object==null)return false;
        if(object.getId()==id)return true;
        if(!transformed)return false;
        ObjectComposition comp=client.getObjectDefinition(object.getId());
        if(comp==null||comp.getImpostorIds()==null)return false;
        ObjectComposition impostor=comp.getImpostor();
        return impostor!=null&&impostor.getId()==id;
    }
    private static List<TileObject> objectsAt(Tile tile){
        if(tile==null)return Collections.emptyList();
        List<TileObject> objects=new ArrayList<>();
        objects.add(tile.getWallObject());objects.add(tile.getDecorativeObject());objects.add(tile.getGroundObject());
        GameObject[] gameObjects=tile.getGameObjects();
        if(gameObjects!=null)Collections.addAll(objects,gameObjects);
        return objects;
    }
    private static TileObject findObject(Client client,Tile tile,int id,boolean transformed){
        for(TileObject object:objectsAt(tile))if(matches(client,object,id,transformed))return object;
        return null;
    }

    private static Shape combine(Shape a,Shape b){
        if(a==null)return b;if(b==null)return a;
        Area area=new Area(a);area.add(new Area(b));return area;
    }
    private static Shape objectShape(TileObject object){
        Shape shape=null;
        if(object instanceof GameObject)shape=((GameObject)object).getConvexHull();
        else if(object instanceof WallObject){
            WallObject wall=(WallObject)object;shape=combine(wall.getConvexHull(),wall.getConvexHull2());
        }else if(object instanceof DecorativeObject){
            DecorativeObject decor=(DecorativeObject)object;shape=combine(decor.getConvexHull(),decor.getConvexHull2());
        }else if(object instanceof GroundObject)shape=((GroundObject)object).getConvexHull();
        if(shape==null)shape=object.getClickbox();
        return shape!=null?shape:object.getCanvasTilePoly();
    }

    /** One tracker per marker: retain the exact live NPC, not just its type or reusable index. */
    static final class Tracker {
        private NPC npc;
        private WorldPoint preferred;
        void seed(Selection selection){npc=selection.npc;preferred=selection.actual;}

        Shape shape(Client client,WorldMarkerAnchor anchor){
            if(client==null||anchor==null||!anchor.valid()||client.getGameState()!=GameState.LOGGED_IN)return null;
            WorldView view=client.getTopLevelWorldView();
            if(view==null||view.getScene()==null||view.isInstance()!=anchor.instanced)return null;
            if(anchor.kind==Kind.NPC&&npc!=null&&view.npcs()!=null&&view.npcs().byIndex(npc.getIndex())==npc){
                WorldPoint location=npc.getWorldLocation();
                if(location==null||location.getPlane()!=view.getPlane())return null;
                Shape hull=npc.getConvexHull();return hull!=null?hull:npc.getCanvasTilePoly();
            }
            npc=null;
            List<WorldPoint> locations=new ArrayList<>(anchor.instanced?WorldPoint.toLocalInstance(view,anchor.point()):Collections.singleton(anchor.point()));
            locations.removeIf(p->p.getPlane()!=view.getPlane());
            WorldPoint reference=preferred;
            if(reference==null&&client.getLocalPlayer()!=null)reference=client.getLocalPlayer().getWorldLocation();
            final WorldPoint near=reference;
            locations.sort(Comparator.comparingInt((WorldPoint p)->near==null?0:p.distanceTo2D(near))
                .thenComparingInt(WorldPoint::getX).thenComparingInt(WorldPoint::getY));
            if(anchor.kind==Kind.NPC){
                if(view.npcs()==null)return null;
                int best=9;
                // After a scene reload, reacquire only a nearby NPC of the same definition.
                for(NPC candidate:view.npcs()){
                    if(candidate==null||candidate.getId()!=anchor.id||candidate.getWorldLocation()==null)continue;
                    for(WorldPoint location:locations){
                        int distance=candidate.getWorldLocation().distanceTo(location);
                        if(distance<best){best=distance;npc=candidate;preferred=location;}
                    }
                }
                if(npc==null)return null;
                Shape hull=npc.getConvexHull();return hull!=null?hull:npc.getCanvasTilePoly();
            }
            for(WorldPoint location:locations){
                Tile tile=tileAt(view,location);
                if(tile==null)continue;
                Shape shape;
                if(anchor.kind==Kind.TILE){
                    LocalPoint point=tile.getLocalLocation();
                    shape=point==null?null:Perspective.getCanvasTilePoly(client,point);
                }else{
                    TileObject object=findObject(client,tile,anchor.id,false);
                    if(object==null)continue;
                    shape=objectShape(object);
                }
                // Once a real target is found, do not jump to a duplicate instance chunk just because it is off-screen.
                preferred=location;
                return shape;
            }
            return null;
        }
    }
}
