package com.dynamicmarkers;

import java.awt.Shape;
import java.awt.geom.Area;
import java.awt.geom.Path2D;
import net.runelite.api.*;
import net.runelite.api.coords.LocalPoint;

/** Project actual visible mesh faces, not a convex hull or a bounding box. */
final class ModelSilhouette {
    private ModelSilhouette(){}

    static Shape actor(Client client,NPC npc){
        LocalPoint location=npc.getLocalLocation();
        WorldView view=npc.getWorldView();
        if(location==null||view==null)return null;
        int z=Perspective.getFootprintTileHeight(client,location,view.getPlane(),npc.getFootprintSize())-npc.getAnimationHeightOffset();
        return project(client,view,npc.getModel(),location.getX(),location.getY(),z,npc.getCurrentOrientation());
    }

    static Shape object(Client client,TileObject object){
        WorldView view=object.getWorldView();
        if(view==null)return null;
        int x=object.getX(),y=object.getY(),z=object.getZ();
        if(object instanceof GameObject){
            GameObject game=(GameObject)object;
            return renderable(client,view,game.getRenderable(),x,y,z,game.getModelOrientation());
        }
        if(object instanceof GroundObject)return renderable(client,view,((GroundObject)object).getRenderable(),x,y,z,0);
        if(object instanceof WallObject){
            WallObject wall=(WallObject)object;
            return combine(renderable(client,view,wall.getRenderable1(),x,y,z,0),
                renderable(client,view,wall.getRenderable2(),x,y,z,0));
        }
        if(object instanceof DecorativeObject){
            DecorativeObject decor=(DecorativeObject)object;
            return combine(renderable(client,view,decor.getRenderable(),x+decor.getXOffset(),y+decor.getYOffset(),z,0),
                renderable(client,view,decor.getRenderable2(),x+decor.getXOffset2(),y+decor.getYOffset2(),z,0));
        }
        return null;
    }

    private static Shape renderable(Client client,WorldView view,Renderable r,int x,int y,int z,int orientation){
        if(r==null)return null;
        Model model=r instanceof Model?(Model)r:r.getModel();
        return project(client,view,model,x,y,z-r.getAnimationHeightOffset(),orientation);
    }
    private static Shape combine(Shape a,Shape b){
        if(a==null)return b;if(b==null)return a;
        Area area=new Area(a);area.add(new Area(b));return area;
    }

    private static Shape project(Client client,WorldView view,Model model,int x,int y,int z,int orientation){
        if(model==null||model.getVerticesCount()<=0)return null;
        int count=model.getVerticesCount();
        float[] vx=model.getVerticesX(),vy=model.getVerticesY(),vz=model.getVerticesZ();
        if(vx==null||vy==null||vz==null||vx.length<count||vy.length<count||vz.length<count)return null;
        int[] px=new int[count],py=new int[count];
        // The projection API takes horizontal X/Z followed by model height Y.
        Perspective.modelToCanvas(client,view,count,x,y,z,orientation&2047,vx,vz,vy,px,py);
        return faces(model,px,py);
    }

    /** Union projected front-facing, non-hidden triangles; concave gaps remain empty. */
    static Shape faces(Model model,int[] x,int[] y){
        int[] a=model.getFaceIndices1(),b=model.getFaceIndices2(),c=model.getFaceIndices3();
        if(a==null||b==null||c==null)return null;
        int[] colors=model.getFaceColors3();
        byte[] alpha=model.getFaceTransparencies();
        int count=Math.min(model.getFaceCount(),Math.min(a.length,Math.min(b.length,c.length)));
        int vertices=Math.min(x.length,y.length);
        Path2D.Double path=new Path2D.Double(Path2D.WIND_NON_ZERO,Math.max(1,count*4));
        for(int i=0;i<count;i++){
            if((alpha!=null&&i<alpha.length&&(alpha[i]&255)>=254)||(colors!=null&&i<colors.length&&colors[i]==-2))continue;
            int v1=a[i],v2=b[i],v3=c[i];
            if(v1<0||v2<0||v3<0||v1>=vertices||v2>=vertices||v3>=vertices)continue;
            if(x[v1]==Integer.MIN_VALUE||x[v2]==Integer.MIN_VALUE||x[v3]==Integer.MIN_VALUE||
                y[v1]==Integer.MIN_VALUE||y[v2]==Integer.MIN_VALUE||y[v3]==Integer.MIN_VALUE)continue;
            double cross=((double)x[v2]-x[v1])*((double)y[v3]-y[v1])-((double)y[v2]-y[v1])*((double)x[v3]-x[v1]);
            if(cross>=0)continue; // Match the client's front-face winding; no back/edge-on faces.
            path.moveTo(x[v1],y[v1]);path.lineTo(x[v2],y[v2]);path.lineTo(x[v3],y[v3]);path.closePath();
        }
        Area result=new Area(path);
        return result.isEmpty()?null:result;
    }
}
