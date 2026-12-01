package dev.uwu.weaponcheck;

import dev.uwu.dimension.KeeperRenderer;
import java.lang.reflect.Field;
import java.util.*;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;

/** Diagnostic exposures omit identified polygons on the fixture's client for one draw only. */
final class FaceControl {
    record Backup(Object[] target, Object[] original) {}
    static final List<Backup> changes = new ArrayList<>();
    private static Object field(Object value, String name) throws ReflectiveOperationException {
        Field f=value.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(value);
    }
    static void restore(){
        for(var b:changes)System.arraycopy(b.original,0,b.target,0,b.target.length);
        changes.clear();
    }
    private static void mask(ModelPart part, int cube, String surface) throws Exception {
        var cubes=(List<?>)field(part,"cubes");
        Object[] polys=(Object[])field(cubes.get(cube),"polygons");
        Object[] original=polys.clone();
        changes.add(new Backup(polys,original));
        List<Integer> selected=new ArrayList<>();
        int spare=-1;
        for(int i=0;i<polys.length;i++){
            Vector3f n=(Vector3f)field(polys[i],"normal");
            boolean selectedFace=switch(surface){
                case "top" -> n.y < -.9f;
                case "bottom" -> n.y > .9f;
                case "walls" -> Math.abs(n.y)<.1f;
                case "frontback" -> Math.abs(n.z)>.9f;
                default -> throw new IllegalArgumentException(surface);
            };
            if(selectedFace)selected.add(i);else spare=i;
        }
        if(selected.isEmpty()||spare<0)throw new AssertionError("Face mask "+surface);
        for(int i:selected)polys[i]=original[spare];
    }
    static void apply(KeeperRenderer.DressModel m, String job, int channel)throws Exception {
        if(channel==0)return;
        boolean first=channel==1;
        var r=m.root(); var head=r.getChild("head");
        switch(job){
            case "none" -> mask(first?head:r.getChild("body"),0,first?"bottom":"top");
            case "shepherd" -> mask(first?r.getChild("body"):r.getChild("shepherd"),0,"top");
            case "armorer" -> {
                for(String side:List.of("right_arm","left_arm")){
                    var arm=r.getChild(side);
                    mask(first?arm:arm.getChild("armorer"),1,"walls");
                }
            }
            case "fletcher" -> mask(head.getChild("fletcher"),first?0:1,"frontback");
            default -> throw new AssertionError(job);
        }
    }
}
