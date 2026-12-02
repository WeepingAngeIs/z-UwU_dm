package dev.uwu.afterglow;

import com.mojang.blaze3d.platform.NativeImage;
import dev.uwu.lotusclientcheck.CandidateJarProbe;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.opengl.GL11;

@Mod("uwu_afterglow_check")
public final class AfterglowProbe {
    private static final Path OUT=Path.of(System.getProperty("uwu.afterglow.evidence"));
    private static final boolean BENCH=Boolean.getBoolean("uwu.afterglow.bench");
    private static final ResourceKey<Level> REACH=ResourceKey.create(Registries.DIMENSION,ResourceLocation.fromNamespaceAndPath("uwudimension","sakura_reach"));
    private static final String PACK="UwU Afterglow.zip";
    private record View(String name,ResourceKey<Level> dim,int quality,int moon,int liquid,float yaw,float pitch,boolean rain) {}
    private static final List<View> views=new ArrayList<>();
    private static final Set<ResourceKey<Level>> prepared=new HashSet<>();
    private static int index,ticks,frames;
    private static String optionsKey="";
    private static volatile boolean ready;
    private static boolean opened,started,running,finished;
    private static volatile Throwable serverError;
    private static long start,firstBench,lastBench;
    private static int motionFrame;
    private static final ArrayList<Long> frameTimes=new ArrayList<>();

    public AfterglowProbe() throws Exception {
        CandidateJarProbe.verify();
        Files.createDirectories(OUT);
        if(BENCH) {
            for(int round=0;round<3;round++) for(int i=0;i<3;i++) {
                int quality=(i+round)%3;
                views.add(new View("bench-"+round+"-"+quality,REACH,quality,0,90,180,14,true));
            }
        } else {
            for(boolean rain:List.of(false,true)) for(String scene:List.of("shore","distance","wall","storage")){
                for(String version:List.of("before","low","default")){
                    float yaw=scene.equals("wall")?-90:scene.equals("storage")?0:180;
                    float pitch=switch(scene){case "shore"->23; case "storage"->16; case "wall"->4; default->5;};
                    views.add(new View((rain?"rain":"clear")+"-"+scene+"-"+version,Level.OVERWORLD,
                        version.equals("low")?1:2,0,90,yaw,pitch,rain));
                }
            }
            for(String scene:List.of("wall","shore"))for(String version:List.of("before","default")){
                views.add(new View("motion-"+scene+"-"+version, Level.OVERWORLD,2,0,90,scene.equals("wall")?-90:180,scene.equals("wall")?4:23,true));
            }
            for(String preset:List.of("before","default"))
                views.add(new View("clear-hud-"+preset,Level.OVERWORLD,2,0,90,180,5,false));
        }
        NeoForge.EVENT_BUS.addListener(AfterglowProbe::tick);
        NeoForge.EVENT_BUS.addListener(AfterglowProbe::beforeFrame);
        NeoForge.EVENT_BUS.addListener(AfterglowProbe::afterFrame);
    }

    private static void fail(Throwable t) {
        finished=true;
        System.err.println("AFTERGLOW CHECK FAILED");
        t.printStackTrace();
        Minecraft.getInstance().stop();
    }
    private static void tick(ClientTickEvent.Post ignored) {
        if(finished)return;
        try {
            Minecraft mc=Minecraft.getInstance();
            if(!opened && mc.screen instanceof TitleScreen title) {
                opened=true;
                mc.createWorldOpenFlows().createFreshLevel("AfterglowFixture",new LevelSettings("Afterglow fixture",
                    GameType.CREATIVE,false,Difficulty.PEACEFUL,true,new GameRules(),WorldDataConfiguration.DEFAULT),
                    new WorldOptions(7235147L,false,false),WorldPresets::createNormalWorldDimensions,title);
                return;
            }
            if(mc.player==null || mc.level==null) {
                if(opened && mc.screen!=null) for(var child:List.copyOf(mc.screen.children()))
                    if(child instanceof Button b && Set.of("Proceed","I know what I'm doing!").contains(b.getMessage().getString())) { b.onPress();break; }
                return;
            }
            if(serverError!=null) throw new IllegalStateException("Fixture preparation",serverError);
            View v=views.get(index);
            if(!started) {
                if(mc.screen!=null) return;
                started=true; ready=false; running=false; ticks=0;frames=0;
                var server=mc.getSingleplayerServer();
                var id=mc.player.getUUID();
                server.execute(()->{
                    try {
                        var level=Objects.requireNonNull(server.getLevel(v.dim));
                        var player=Objects.requireNonNull(server.getPlayerList().getPlayer(id));
                        for(var rule:List.of(GameRules.RULE_DAYLIGHT,GameRules.RULE_WEATHER_CYCLE,GameRules.RULE_DOMOBSPAWNING))
                            level.getGameRules().getRule(rule).set(false,server);
                        long time=v.name.startsWith("moon")||v.name.startsWith("overworld-night")?18000L:6000L;
                        server.overworld().setDayTime(time);level.setDayTime(time);
                        server.overworld().setWeatherParameters(v.rain?0:100000,v.rain?100000:0,v.rain,false);
                        level.setRainLevel(v.rain?1f:0f);
                        if(prepared.add(v.dim)) fixture(level);
                        player.setGameMode(GameType.SPECTATOR);
                        if(!player.teleportTo(level,32.5,216,32.5,Set.of(),v.yaw,v.pitch)) throw new IllegalStateException("Teleport "+v.name);
                        ready=true;
                    } catch(Throwable t) {serverError=t;}
                });
            }
            if(!ready || mc.screen!=null || !mc.level.dimension().equals(v.dim) || mc.player.distanceToSqr(32.5,216,32.5)>0.02) return;
            mc.options.hideGui=!v.name.contains("-hud-");
            mc.options.gamma().set(v.name.startsWith("end-pan-") && v.name.endsWith("-100")?1.0:0.5);
            mc.player.setDeltaMovement(Vec3.ZERO);
            mc.level.setRainLevel(v.rain?1f:0f);
            if(!running) {
                if(++ticks<12) return;
                apply(v);
                start=System.nanoTime();firstBench=0;lastBench=0;motionFrame=0;frameTimes.clear();frames=0;running=true;
                System.out.println("AFTERGLOW SCENE "+v.name);
            }
        } catch(Throwable t) { fail(t); }
    }

    private static void fixture(ServerLevel l) {
        for(int x=23;x<=41;x++) for(int z=17;z<=36;z++) {
            for(int y=214;y<=220;y++) l.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState(),2);
            l.setBlock(new BlockPos(x,213,z),(l.dimension()==Level.END?Blocks.END_STONE:Blocks.SMOOTH_STONE).defaultBlockState(),2);
        }
        if(l.dimension().equals(Level.OVERWORLD)){
            for(int x=21;x<=45;x++)for(int z=-30;z<=35;z++){
                var floor=x<29?Blocks.OAK_PLANKS:x>35?Blocks.COBBLESTONE:Blocks.STONE_BRICKS;
                l.setBlock(new BlockPos(x,213,z),floor.defaultBlockState(),2);
                if(z<29 && z>17 && x>=25 && x<=38 && x!=32){
                    int depth=x<32?1:5;
                    for(int n=0;n<depth;n++)l.setBlock(new BlockPos(x,213-n,z),Blocks.WATER.defaultBlockState(),2);
                    l.setBlock(new BlockPos(x,213-depth,z),((z%4==0 || x%5==0)?Blocks.PRISMARINE:Blocks.CUT_SANDSTONE).defaultBlockState(),2);
                }
                if(z%8==0 && (x==23||x==40)){
                    for(int n=1;n<=3;n++)l.setBlock(new BlockPos(x,213+n,z),Blocks.STONE_BRICKS.defaultBlockState(),2);
                    l.setBlock(new BlockPos(x,217,z),Blocks.SHROOMLIGHT.defaultBlockState(),2);
                }
            }
            // Two sections of one west-facing wall. The right section sits below a solid roof.
            for(int z=26;z<=39;z++)for(int y=214;y<=220;y++)
                l.setBlock(new BlockPos(40,y,z),Blocks.STONE_BRICKS.defaultBlockState(),2);
            for(int x=35;x<=41;x++)for(int z=34;z<=41;z++)
                l.setBlock(new BlockPos(x,221,z),Blocks.SMOOTH_STONE.defaultBlockState(),2);
            for(int x=24;x<=40;x++) for(int z=36;z<=42;z++)
                l.setBlock(new BlockPos(x,214,z),Blocks.POLISHED_ANDESITE.defaultBlockState(),2);
            java.util.List<String> registry=new java.util.ArrayList<>();
            for(var id:BuiltInRegistries.BLOCK.keySet())if(id.getNamespace().equals("anyastorage"))registry.add("block "+id);
            for(var id:BuiltInRegistries.ITEM.keySet())if(id.getNamespace().equals("anyastorage"))registry.add("item "+id);
            java.util.Collections.sort(registry);
            try{Files.write(OUT.resolve("storage-registry.txt"),registry);}
            catch(java.io.IOException ex){throw new java.io.UncheckedIOException(ex);}
            String[] blocks={"outdoor_camera","chest","home_void_cube","uwu_cube","placed_backpack"};
            for(int i=0;i<blocks.length;i++){
                var id=ResourceLocation.fromNamespaceAndPath("anyastorage",blocks[i]);
                var block=BuiltInRegistries.BLOCK.get(id);
                if(block==Blocks.AIR)throw new IllegalStateException("Missing Storage block "+id);
                var pos=new BlockPos(28+2*i,215,38);
                l.setBlock(pos,block.defaultBlockState(),3);
                if(blocks[i].equals("placed_backpack")){
                    var be=java.util.Objects.requireNonNull(l.getBlockEntity(pos));
                    var bag=BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("anyastorage","backpack"));
                    var tag=new net.minecraft.nbt.CompoundTag();
                    tag.put("Bag",new net.minecraft.world.item.ItemStack(bag).save(l.registryAccess()));
                    be.loadWithComponents(tag,l.registryAccess());
                    be.setChanged();l.sendBlockUpdated(pos,block.defaultBlockState(),block.defaultBlockState(),2);
                }
            }
            var tablet=new net.minecraft.world.entity.decoration.ArmorStand(l,35,215,37.2);
            var item=BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("anyastorage","cupid_tablet"));
            if(item==net.minecraft.world.item.Items.AIR)throw new IllegalStateException("Missing Storage tablet");
            tablet.setYRot(180);tablet.setNoGravity(true);tablet.setShowArms(true);
            tablet.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,new net.minecraft.world.item.ItemStack(item));
            l.addFreshEntity(tablet);
            var stand=new net.minecraft.world.entity.decoration.ArmorStand(l,32.5,214,28.9);
            var weapon=BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("uwudimension","vesper_scythe"));
            if(weapon==net.minecraft.world.item.Items.AIR)throw new IllegalStateException("Missing Vesper Scythe");
            stand.setShowArms(true);stand.setYRot(15);stand.setNoGravity(true);
            stand.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,new net.minecraft.world.item.ItemStack(weapon));
            l.addFreshEntity(stand);
            return;
        }
        if(!l.dimension().equals(REACH))return;
        for(int x=27;x<=37;x++)for(int z=22;z<=26;z++) {
            if(x==32)continue;
            l.setBlock(new BlockPos(x,213,z),(x<32?Blocks.WATER:Blocks.LAVA).defaultBlockState(),2);
            l.setBlock(new BlockPos(x,212,z),Blocks.SMOOTH_STONE.defaultBlockState(),2);
        }
        var lamp=BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("uwudimension","moonpearl_lamp"));
        if(lamp==Blocks.AIR)throw new IllegalStateException("Missing Moonpearl lamp");
        l.setBlock(new BlockPos(28,216,25),lamp.defaultBlockState(),2);
        l.setBlock(new BlockPos(36,216,25),Blocks.SHROOMLIGHT.defaultBlockState(),2);
    }
    private static Class<?> iris() throws Exception { return Class.forName("net.irisshaders.iris.Iris"); }
    private static void apply(View v) throws Exception {
        String pack=switch(v.name) {
            case "overworld-neutral" -> "Neutral Iris control";
            case "overworld-previous" -> "Afterglow d227 diagnostic.zip";
            default -> v.name.endsWith("-before")?"Approved baseline.zip":PACK;
        };
        String key=v.name.endsWith("-bare")+"/"+pack+"/"+v.quality+"/"+v.moon+"/"+v.liquid;
        if(key.equals(optionsKey))return;
        optionsKey=key;
        var iris=iris();var cfg=iris.getMethod("getIrisConfig").invoke(null);
        cfg.getClass().getMethod("setShaderPackName",String.class).invoke(cfg,pack);
        cfg.getClass().getMethod("setShadersEnabled",boolean.class).invoke(cfg,v.quality!=0);
        cfg.getClass().getMethod("save").invoke(cfg);
        if(v.quality!=0 && pack.equals(PACK)) {
            Properties p=new Properties();
            p.setProperty("CUSTOM_FINISH",v.name.endsWith("-bare")?"0":"1");
            p.setProperty("REACH_MOON",Integer.toString(v.moon));
            p.setProperty("AFTERGLOW_QUALITY",Integer.toString(v.quality));
            p.setProperty("LIQUID_BRIGHTNESS",Integer.toString(v.liquid));
            iris.getMethod("queueShaderPackOptionsFromProperties",Properties.class).invoke(null,p);
        }
        iris.getMethod("reload").invoke(null);
    }
    private static void beforeFrame(RenderFrameEvent.Pre ignored) {
        if(!running||finished)return;
        var mc=Minecraft.getInstance();
        if(mc.player==null)return;
        var v=views.get(index);
        double phase=BENCH && firstBench!=0?Math.min(1.0,(System.nanoTime()-firstBench)/60e9):0;
        float yaw=v.yaw+(BENCH?(float)(12*Math.sin(2*Math.PI*phase)):0);
        mc.player.setYRot(yaw);mc.player.yRotO=yaw;
        mc.player.setXRot(v.pitch);mc.player.xRotO=v.pitch;
    }
    private static void afterFrame(RenderFrameEvent.Post ignored) {
        if(!running||finished)return;
        try {
            Minecraft mc=Minecraft.getInstance();if(mc.screen!=null)return;
            View v=views.get(index);
            long now=System.nanoTime();
            if(v.name.startsWith("motion-") && motionFrame<22 && now-start>(1.0+motionFrame*.14)*1e9){
                try(NativeImage shot=Screenshot.takeScreenshot(mc.getMainRenderTarget())){
                    shot.writeToFile(OUT.resolve(v.name+"-frame-"+motionFrame+".png"));
                }
                motionFrame++;
            }
            if(now-start>2.0e9 && lastBench!=0)frameTimes.add(now-lastBench);
            lastBench=now;
            if(++frames<24 || now-start<8.0e9)return;
            if(!BENCH) Files.write(OUT.resolve(v.name+".timings"),frameTimes.stream().map(String::valueOf).toList());
            if(BENCH) {
                if(firstBench==0){firstBench=lastBench=now;return;}
                frameTimes.add(now-lastBench);lastBench=now;
                if(now-firstBench<60_000_000_000L)return;
                var lines=frameTimes.stream().map(String::valueOf).toList();
                Files.write(OUT.resolve(v.name+".ns"),lines);
            }
            var iris=iris();var manager=iris.getMethod("getPipelineManager").invoke(null);
            Object pipe=manager.getClass().getMethod("getPipelineNullable").invoke(manager);
            String path=pipe==null?"none":pipe.getClass().getName();
            boolean active=(boolean)iris.getMethod("isPackInUseQuick").invoke(null);
            if((v.quality!=0)!=active) throw new IllegalStateException("Wrong Iris pack state for "+v.name+" "+path+" active="+active);
            if(v.quality!=0 && !path.contains("IrisRenderingPipeline"))
                throw new IllegalStateException("Iris fell back in "+v.name+": "+path);
            try(NativeImage shot=Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                if(v.dim.equals(Level.NETHER)){
                    // The sky clears before Sodium uploads the new dimension's platform mesh.
                    int y=shot.getHeight()*9/10, x=shot.getWidth()/2;
                    boolean visible=false;
                    for(int dx=-25;dx<=25;dx++)
                        visible|=shot.getPixelRGBA(x+dx,y)!=shot.getPixelRGBA(x+dx,shot.getHeight()/8);
                    if(!visible && now-start<60_000_000_000L)return;
                    if(!visible)throw new IllegalStateException("Nether comparison platform never became visible");
                }
                shot.writeToFile(OUT.resolve(v.name+".png"));
            }
            var camera=mc.gameRenderer.getMainCamera();
            var eye=camera.getPosition();
            String info=v.name+"\t"+v.dim.location()+"\t"+path+"\t"+GL11.glGetString(GL11.GL_RENDERER)+"\t"+
                mc.getWindow().getWidth()+"x"+mc.getWindow().getHeight()+"\t"+v.quality+"\t"+mc.level.getRainLevel(1)+"\t"+mc.level.getDayTime()+
                "\t"+eye.x+"\t"+eye.y+"\t"+eye.z+"\t"+camera.getYRot()+"\t"+camera.getXRot()+"\t"+mc.options.fov().get()+"\n";
            Files.writeString(OUT.resolve("views.tsv"),info,StandardOpenOption.CREATE,StandardOpenOption.APPEND);
            System.out.println("AFTERGLOW VIEW PASS "+info.trim());
            if(++index==views.size()) {
                finished=true;System.out.println("AFTERGLOW CLIENT FINISHED");mc.stop();
            } else {running=false;started=false;ready=false;}
        } catch(Throwable t) { fail(t); }
    }
}
