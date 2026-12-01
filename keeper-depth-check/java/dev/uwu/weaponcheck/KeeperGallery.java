package dev.uwu.weaponcheck;

import com.mojang.blaze3d.platform.NativeImage;
import dev.uwu.dimension.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;

@Mod("uwu_keeper_depth_check")
public final class KeeperGallery {
    public record View(Vec3 eye,float yaw,float pitch){}
    record Shot(String name,double angle,double radius,double height,double target,float pitch,int mask){}
    private static final String[] JOBS={"none","shepherd","armorer","fletcher","farmer","butcher","fisherman","mason","cleric","toolsmith"};
    private static final Vec3 ORIGIN=new Vec3(8.5,250,8.5);
    private static View camera;
    public static View view(){return camera;}
    private final List<Shot> shots=new ArrayList<>();
    private boolean opened,done,waiting=true,drawn;
    private int ticks,scene=-1,frame,entityId=-1;
    private CompletableFuture<Integer> work;
    private Shot current;
    private String texture;
    private float modelPitch;
    private int stable;

    public KeeperGallery() throws Exception{
        CandidateJarProbe.verify();Evidence.initialize();
        NeoForge.EVENT_BUS.addListener(this::tick);
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Pre e)->drawn=false);
        NeoForge.EVENT_BUS.addListener((RenderLivingEvent.Pre<?,?> e)->{
            if(!ready(e.getEntity().getId()) || !(e.getEntity() instanceof Keeper k))return;
            if(!(e.getRenderer().getModel() instanceof KeeperRenderer.DressModel m))throw new AssertionError("Keeper renderer");
            k.setXRot(current.pitch);k.xRotO=current.pitch;
            k.setYRot(0);k.yRotO=0;k.yHeadRot=k.yHeadRotO=k.yBodyRot=k.yBodyRotO=0;
            texture=((KeeperRenderer)(Object)e.getRenderer()).getTextureLocation(k).toString();
            try{FaceControl.apply(m,job(),current.mask);}catch(Exception ex){throw new IllegalStateException(ex);}
        });
        NeoForge.EVENT_BUS.addListener((RenderLivingEvent.Post<?,?> e)->{
            if(!ready(e.getEntity().getId()) || !(e.getRenderer().getModel() instanceof KeeperRenderer.DressModel m))return;
            modelPitch=(float)Math.toDegrees(m.root().getChild("head").xRot);
            FaceControl.restore();drawn=true;
        });
        NeoForge.EVENT_BUS.addListener(this::capture);
    }
    private boolean ready(int id){return !done && !waiting && current!=null && id==entityId;}
    private String job(){return JOBS[scene%JOBS.length];}
    private String side(){return scene<JOBS.length?"petal":"dusk";}
    private void plan(){
        shots.clear();frame=0;
        for(int pose=0;pose<2;pose++){
            float pitch=pose==0?0:-32;
            for(int a=0;a<16;a++){
                // Micro-orbits from front, quarter, side and back at neck height.
                double angle=new double[]{0,42,89,175}[a/4]+new double[]{-2,-.45,.45,2}[a%4];
                shots.add(new Shot("orbit"+pose+"_"+a,angle,1.38,1.43,1.40,pitch,0));
            }
            for(int a=0;a<4;a++)shots.add(new Shot("play"+pose+"_"+a,a*62,3.45,1.61,1.41,pitch,0));
        }
        for(int a=0;a<9;a++)shots.add(new Shot("lift"+a,18+a*1.4,1.65,1.57,1.41,-4*a,0));
        if(!"afterglow".equals(System.getenv("KEEPER_SHADER")) && Set.of("none","armorer","shepherd","fletcher").contains(job())){
            for(int a=0;a<5;a++)for(int mask:new int[]{0,1,2,0}){
                var angle=new double[]{0,28,69,115,174}[a];
                boolean hat=job().equals("fletcher");
                boolean sideView=job().equals("armorer");
                shots.add(new Shot("probe"+a+"_"+mask,angle,.95,hat?1.78:sideView?1.40:1.72,hat?1.80:1.30,
                                   job().equals("none")&&a==0?0:-32,mask));
            }
        }
    }
    private void tick(ClientTickEvent.Post e){
        var mc=Minecraft.getInstance();
        if(done)return;
        try{
            if(++ticks>14000)throw new AssertionError("Timeout at "+scene+" "+frame);
            if(!opened && mc.screen instanceof TitleScreen title){
                opened=true;
                mc.createWorldOpenFlows().createFreshLevel("KeeperDepth",new LevelSettings("Keeper depth",GameType.CREATIVE,false,
                    Difficulty.PEACEFUL,true,new GameRules(),WorldDataConfiguration.DEFAULT),
                    new WorldOptions(152045L,false,false),WorldPresets::createNormalWorldDimensions,title);
                return;
            }
            if(mc.player==null){
                if(opened && mc.screen!=null)for(var w:List.copyOf(mc.screen.children()))
                    if(w instanceof Button b && Set.of("Proceed","I know what I'm doing!").contains(b.getMessage().getString())){b.onPress();break;}
                return;
            }
            if(mc.screen!=null || mc.player.tickCount<25)return;
            mc.options.hideGui=true;mc.options.setCameraType(CameraType.FIRST_PERSON);mc.setWindowActive(true);
            if(work!=null){
                if(!work.isDone())return; entityId=work.join();work=null;waiting=false;stable=0;return;
            }
            if(waiting){
                if(++scene==JOBS.length*2){System.out.println("KEEPER DEPTH COMPLETE scenes="+scene);done=true;mc.stop();return;}
                plan();current=null;camera=null;
                var s=mc.getSingleplayerServer();var id=mc.player.getUUID();
                work=s.submit(()->setup(s.getPlayerList().getPlayer(id)));return;
            }
            if(mc.level.dimension()!=ReefLife.REACH || !(mc.level.getEntity(entityId) instanceof Keeper) || ++stable<8)return;
            if(current==null){
                current=shots.get(frame);
                double a=Math.toRadians(current.angle);
                Vec3 eye=ORIGIN.add(Math.sin(a)*current.radius,current.height,Math.cos(a)*current.radius);
                Vec3 d=ORIGIN.add(0,current.target,0).subtract(eye);
                camera=new View(eye,(float)Math.toDegrees(Math.atan2(-d.x,d.z)),(float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance())));
            }
        }catch(Throwable t){fail(t);}
    }
    private int setup(ServerPlayer p){
        var l=p.server.getLevel(ReefLife.REACH);
        if(scene==0){
            p.teleportTo(l,8.5,250,14.5,Set.of(),180,0);
            l.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,l.getServer());l.setDayTime(6000);
            l.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,l.getServer());
            for(var b:BlockPos.betweenClosed(new BlockPos(-1,249,-1),new BlockPos(19,254,17)))
                l.setBlock(b,b.getY()==249?Blocks.SMOOTH_STONE.defaultBlockState():Blocks.AIR.defaultBlockState(),2);
        }
        if(l.getEntity(entityId) instanceof Keeper old)old.discard();
        Keeper k=(scene<JOBS.length?People.PETAL_KEEPER:People.DUSK_KEEPER).get().create(l);
        k.setNoAi(true);k.setNoGravity(true);k.setPersistenceRequired();k.setInvulnerable(true);
        k.setVillagerData(k.getVillagerData().setProfession(BuiltInRegistries.VILLAGER_PROFESSION.get(ResourceLocation.withDefaultNamespace(job()))));
        k.moveTo(ORIGIN.x,ORIGIN.y,ORIGIN.z,0,0);k.setYBodyRot(0);k.setYHeadRot(0);l.addFreshEntity(k);
        return k.getId();
    }
    private void capture(RenderFrameEvent.Post e){
        if(!drawn||current==null||waiting||done)return;
        var mc=Minecraft.getInstance();
        if(mc.screen!=null||camera.eye.distanceToSqr(mc.gameRenderer.getMainCamera().getPosition())>.00001)return;
        try{
            if(frame==0 && "afterglow".equals(System.getenv("KEEPER_SHADER"))){
                var iris=Class.forName("net.irisshaders.iris.Iris");
                var manager=iris.getMethod("getPipelineManager").invoke(null);
                var pipe=manager.getClass().getMethod("getPipelineNullable").invoke(manager);
                if(!(Boolean)iris.getMethod("isPackInUseQuick").invoke(null) || pipe==null
                    || !pipe.getClass().getName().contains("IrisRenderingPipeline"))throw new AssertionError("Shader fallback");
            }
            String expected="uwudimension:textures/entity/"+side()+"_keeper"+(job().equals("none")?"":"/"+job())+".png";
            if(!expected.equals(texture))throw new AssertionError(texture+" vs "+expected);
            if(Math.abs(modelPitch-current.pitch)>.2)throw new AssertionError("pitch "+modelPitch+" vs "+current.pitch);
            String stem=side()+"-"+job()+"-"+String.format(Locale.ROOT,"%03d",frame)+"-"+current.name;
            try(NativeImage image=Screenshot.takeScreenshot(mc.getMainRenderTarget())){
                int w=image.getWidth(),h=image.getHeight(),cw=Math.min(416,w),ch=Math.min(440,h);
                if(frame==0 || frame==16 || frame==36)image.writeToFile(Evidence.OUTPUT.resolve(stem+"-wide.png"));
                try(NativeImage crop=new NativeImage(cw,ch,false)){
                    image.copyRect(crop,(w-cw)/2,(h-ch)/2,0,0,cw,ch,false,false);
                    crop.writeToFile(Evidence.OUTPUT.resolve(stem+".png"));
                }
            }
            Evidence.line("poses.tsv",stem+"\t"+texture+"\t"+modelPitch+"\t"+camera.eye+"\t"+current.mask);
            if(++frame==shots.size()){System.out.println("KEEPER DEPTH "+side()+" "+job()+" "+frame);waiting=true;}
            current=null;drawn=false;
        }catch(Throwable t){fail(t);}
    }
    private void fail(Throwable t){FaceControl.restore();t.printStackTrace();done=true;Minecraft.getInstance().stop();}
}
