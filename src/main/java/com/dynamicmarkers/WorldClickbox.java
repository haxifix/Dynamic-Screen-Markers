package com.dynamicmarkers;

import java.awt.Shape;
import java.awt.geom.Area;
import net.runelite.api.Client;
import net.runelite.api.Model;
import net.runelite.api.NPC;
import net.runelite.api.Perspective;
import net.runelite.api.TileObject;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.geometry.Shapes;

/** Use the client's interaction geometry rather than the visible mesh silhouette. */
final class WorldClickbox {
    private WorldClickbox(){}

    static Shape object(TileObject object){
        return object.getClickbox();
    }

    /** A native composite uses union containment, even if its component paths overlap. */
    static Area area(Shape shape){
        if(shape instanceof Shapes<?>){
            Area result=new Area();
            for(Shape component:((Shapes<?>)shape).getShapes())result.add(area(component));
            return result;
        }
        return new Area(shape);
    }

    static Shape actor(Client client,NPC npc){
        LocalPoint location=npc.getLocalLocation();
        WorldView view=npc.getWorldView();
        Model model=npc.getModel();
        if(location==null||view==null||model==null)return null;
        int z=Perspective.getFootprintTileHeight(client,location,view.getPlane(),npc.getFootprintSize())-npc.getAnimationHeightOffset();
        // Actors do not expose getClickbox(). Use the same native model-clickbox
        // projection as objects, including the model's bounding-box picking flag.
        return Perspective.getClickbox(client,view,model,npc.getCurrentOrientation()&2047,
            location.getX(),location.getY(),z);
    }
}
