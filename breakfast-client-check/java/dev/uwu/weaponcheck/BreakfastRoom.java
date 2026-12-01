package dev.uwu.weaponcheck;

import com.mojang.authlib.GameProfile;
import dev.uwu.dimension.*;
import io.netty.channel.embedded.EmbeddedChannel;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.*;
import net.minecraft.network.protocol.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.server.network.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.*;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;

@Mod("uwu_breakfast_client")
public final class BreakfastRoom {
    private static final boolean BLOCKED="blocked".equals(System.getenv("BREAKFAST_POPUPS"));
    private static final String PREFIX="activities/pantry/";
    private static final Map<String,Set<Object>> rendered=new HashMap<>();
    private static final Set<String> captured=new HashSet<>();
    private static String nextCapture;
    private static ResourceLocation id(String path){return ResourceLocation.fromNamespaceAndPath("uwudimension",path);}
    public static void drawn(AdvancementHolder h,Object toast,long age){
        if(!h.id().equals(id(PREFIX+"toaster"))&&!h.id().equals(id(PREFIX+"loaf")))return;
        String kind=h.id().getPath().substring(PREFIX.length());
        rendered.computeIfAbsent(kind,k->Collections.newSetFromMap(new IdentityHashMap<>())).add(toast);
        if(age>1800 && age<4400 && !captured.contains(kind))nextCapture=kind;
    }
    private boolean started,done;
    private int phase,ticks,phaseTicks;
    private final Set<String> hiddenWindow=new HashSet<>();
    private long stamp;
    private CompletableFuture<?> task;
    private ServerPlayer primer;
    private EmbeddedChannel transport;
    private volatile BlockPos toaster,standing;
    private volatile UUID original;
    private void stage(int n){phase=n;phaseTicks=0;stamp=System.nanoTime();System.out.println("BREAKFAST HUD STAGE "+n);}
    private boolean waited(double seconds){return (System.nanoTime()-stamp)*1e-9>seconds;}
    public BreakfastRoom()throws Exception{
        CandidateJarProbe.verify();Evidence.initialize();
        check(ModList.get().isLoaded("toastcontrol")&&ModList.get().isLoaded("placebo"),"exact visibility mods loaded");
        NeoForge.EVENT_BUS.addListener(this::tick);
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Post e)->{
            try{if(nextCapture!=null){Evidence.screenshot("visible-"+nextCapture);captured.add(nextCapture);nextCapture=null;}}
            catch(Throwable t){fail(t);}
        });
    }
    private void tick(ClientTickEvent.Post e){
        var mc=Minecraft.getInstance();if(done)return;
        try{
            if(++ticks>12000 || ++phaseTicks>3500)throw new AssertionError("timeout phase "+phase);
            if(!started && mc.screen instanceof TitleScreen title){
                started=true;mc.createWorldOpenFlows().createFreshLevel("FreshBreakfast",new LevelSettings("Village toaster",GameType.SURVIVAL,false,
                    Difficulty.PEACEFUL,true,new GameRules(),WorldDataConfiguration.DEFAULT),new WorldOptions(152045L,false,false),
                    WorldPresets::createNormalWorldDimensions,title);return;
            }
            if(mc.player==null){if(started&&mc.screen!=null)for(var w:List.copyOf(mc.screen.children()))
                if(w instanceof Button b&&Set.of("Proceed","I know what I'm doing!").contains(b.getMessage().getString())){b.onPress();break;}
                return;
            }
            if(mc.screen!=null||mc.player.tickCount<20)return;
            if(task!=null){if(!task.isDone())return;task.join();task=null;}
            mc.options.hideGui=false;mc.setWindowActive(true);
            var server=mc.getSingleplayerServer();var uid=mc.player.getUUID();
            switch(phase){
                case 0 -> {
                    task=server.submit(()->{var p=server.getPlayerList().getPlayer(uid);
                        check(!progress(p,"a_rather_pretty_place","enter_sakura_reach"),"clean parent");
                        state(p,false,false,"fresh player");
                        var item=new ItemEntity(p.serverLevel(),p.getX(),p.getY(),p.getZ(),new ItemStack(Items.BREAD));
                        item.setNoPickUpDelay();p.serverLevel().addFreshEntity(item);
                        var l=server.getLevel(ReefLife.REACH);
                        l.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,server);
                        var plan=BlossomVillage.first(l,false);
                        var home=plan.houses().stream().filter(h->h.job()==Blocks.SMOKER).findFirst().orElseThrow();
                        toaster=plan.site().pos(home.x()+home.width()-2,home.floor()+2,home.z()+home.side()*(home.depth()-1));
                        var c=new ChunkPos(toaster);l.setChunkForced(c.x,c.z,true);l.getChunk(c.x,c.z);
                        check(l.getBlockState(plan.workstation(home)).is(Blocks.SMOKER),"genuine baker house");
                        return true;});stage(1);
                }
                case 1 -> {
                    if(!mc.player.getInventory().contains(new ItemStack(Items.BREAD)))return;
                    task=server.submit(()->{var l=server.getLevel(ReefLife.REACH);
                        var p=server.getPlayerList().getPlayer(uid);state(p,false,false,"ordinary bread pickup");
                        check(armed(l),"fresh generated nonce");standing=findStand(l);
                        primer=new ServerPlayer(server,l,new GameProfile(UUID.randomUUID(),"FirstVisitor"),ClientInformation.createDefault());
                        Connection c=new Connection(PacketFlow.SERVERBOUND);
                        new ServerGamePacketListenerImpl(server,c,primer,CommonListenerCookie.createInitial(primer.getGameProfile(),false)){
                            @Override public void send(Packet<?> packet,PacketSendListener listener){}
                        };
                        transport=new EmbeddedChannel(c);primer.setGameMode(GameType.SURVIVAL);
                        var v=Vec3.atBottomCenterOf(standing);primer.moveTo(v.x,v.y,v.z,0,0);
                        l.addNewPlayer(primer);return true;});stage(2);
                }
                case 2 -> {
                    if(phaseTicks%8!=0)return;
                    task=server.submit(()->{
                        var l=server.getLevel(ReefLife.REACH);if(armed(l))return false;
                        var found=loaves(l);check(found.size()==1,"one generated original loaf, observed "+found.size());
                        original=found.getFirst().getUUID();
                        check(progress(primer,PREFIX+"toaster","done"),"first visitor natural pop award");
                        l.removePlayerImmediately(primer,Entity.RemovalReason.DISCARDED);transport.finishAndReleaseAll();
                        var p=server.getPlayerList().getPlayer(uid);state(p,false,false,"fresh second visitor");
                        var v=Vec3.atBottomCenterOf(standing);
                        p.teleportTo(l,v.x,v.y,v.z,Set.of(),0,0);
                        return true;});
                    stage(3);
                }
                case 3 -> {
                    if(original==null){stage(2);return;}
                    if(mc.level.dimension()!=ReefLife.REACH || !waited(6.3))return;
                    aim(mc);
                    if(!(mc.hitResult instanceof BlockHitResult hit) || !hit.getBlockPos().equals(toaster))return;
                    check(BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(toaster).getBlock()).equals(id("baker_toaster")),"crosshair target");
                    task=server.submit(()->{var p=server.getPlayerList().getPlayer(uid);state(p,false,false,"spent before click");
                        check(progress(p,"a_rather_pretty_place","enter_sakura_reach"),"root granted on dimension entry");return true;});
                    stage(4);
                }
                case 4 -> {
                    click(mc);stage(5);
                }
                case 5 -> {
                    if(BLOCKED && waited(2.1) && hiddenWindow.add("toaster"))Evidence.screenshot("blocked-toaster-window");
                    if(!waited(6.4))return;

                    task=server.submit(()->{
                        var p=server.getPlayerList().getPlayer(uid);state(p,true,false,"spent click");
                        var l=p.serverLevel();var found=loaves(l);
                        check(!armed(l)&&found.size()==1&&original.equals(found.getFirst().getUUID()),"spent stayed spent and original loaf remained");
                        var loaf=found.getFirst();p.teleportTo(l,loaf.getX(),loaf.getY(),loaf.getZ(),Set.of(),p.getYRot(),15);return true;});
                    stage(6);
                }
                case 6 -> {
                    if(BLOCKED && waited(2.1) && hiddenWindow.add("loaf"))Evidence.screenshot("blocked-loaf-window");
                    var bread=BuiltInRegistries.ITEM.get(id("uwu_bread"));
                    if(!mc.player.getInventory().contains(new ItemStack(bread))||!waited(6.4))return;

                    var tree=mc.getConnection().getAdvancements().getTree();
                    for(var name:List.of("loaf","toaster")){
                        var node=tree.get(id(PREFIX+name));check(node!=null && node.parent()!=null
                           && node.parent().holder().id().equals(id("a_rather_pretty_place")),"client tree parent "+name);
                    }
                    task=server.submit(()->{var p=server.getPlayerList().getPlayer(uid);
                        state(p,true,true,"fresh physical UwU Bread pickup");
                        check(p.serverLevel().getEntity(original)==null,"loaf entity collected");
                        var v=Vec3.atBottomCenterOf(standing);p.teleportTo(p.serverLevel(),v.x,v.y,v.z,Set.of(),0,0);
                        int slot=p.getInventory().findSlotMatchingItem(new ItemStack(bread));
                        check(slot>=0,"player retained original loaf");
                        var again=p.drop(p.getInventory().removeItem(slot,1),false);
                        again.moveTo(p.getX(),p.getY(),p.getZ());again.setNoPickUpDelay();return true;});
                    stage(7);
                }
                case 7 -> {
                    if(!mc.player.getInventory().contains(new ItemStack(BuiltInRegistries.ITEM.get(id("uwu_bread"))))||!waited(1.2))return;
                    aim(mc);
                    if(!(mc.hitResult instanceof BlockHitResult hit)||!hit.getBlockPos().equals(toaster))return;
                    click(mc);stage(8);
                }
                case 8 -> {
                    if(!waited(6.3))return;
                    for(String name:List.of("toaster","loaf")){
                        int n=rendered.getOrDefault(name,Set.of()).size();check(n==(BLOCKED?0:1),"native rendered instance count "+name+" = "+n);
                        check(BLOCKED || captured.contains(name),"retained visible screenshot "+name);
                    }
                    task=server.submit(()->{var p=server.getPlayerList().getPlayer(uid);state(p,true,true,"repeat click and pickup");
                        check(!armed(p.serverLevel())&&loaves(p.serverLevel()).isEmpty(),"no extra loaf");return true;});stage(9);
                }
                case 9 -> {System.out.println("BREAKFAST HUD COMPLETE blocked="+BLOCKED+" rendered="+rendered.keySet());done=true;mc.stop();}
                default -> throw new AssertionError(phase);
            }
        }catch(Throwable t){fail(t);}
    }
    private static void aim(Minecraft mc){
        Vec3 d=Vec3.atLowerCornerOf(toaster).add(.5,.34,.5).subtract(mc.player.getEyePosition());
        float y=(float)Math.toDegrees(Math.atan2(-d.x,d.z)),x=(float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance()));
        mc.player.setYRot(y);mc.player.yRotO=y;mc.player.setXRot(x);mc.player.xRotO=x;
    }
    private static void click(Minecraft mc){
        check(mc.hitResult instanceof BlockHitResult h && h.getType()==HitResult.Type.BLOCK && h.getBlockPos().equals(toaster),"native crosshair ray");
        mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,(BlockHitResult)mc.hitResult);
    }
    private static boolean armed(ServerLevel l){
        var be=l.getBlockEntity(toaster);
        check(be!=null && BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType()).equals(id("baker_toaster")),"baker block entity");
        return be.saveWithFullMetadata(l.registryAccess()).hasUUID("UwUGeneratedToast");
    }
    private static List<ItemEntity> loaves(ServerLevel l){
        return l.getEntitiesOfClass(ItemEntity.class,new AABB(toaster).inflate(5),i->i.getItem().is(BuiltInRegistries.ITEM.get(id("uwu_bread"))));
    }
    private static BlockPos findStand(ServerLevel l){
        var spots=new ArrayList<BlockPos>();var mid=toaster.below();
        for(var b:BlockPos.betweenClosed(mid.offset(-3,0,-3),mid.offset(3,0,3))){
            Vec3 v=Vec3.atBottomCenterOf(b);double d=v.distanceToSqr(Vec3.atCenterOf(toaster));
            if(d<3.5||d>15||!l.getBlockState(b.below()).isFaceSturdy(l,b.below(),Direction.UP)
                ||!l.noCollision(new AABB(v.x-.3,v.y,v.z-.3,v.x+.3,v.y+1.8,v.z+.3)))continue;
            var ray=l.clip(new ClipContext(v.add(0,1.62,0),Vec3.atLowerCornerOf(toaster).add(.5,.34,.5),ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,net.minecraft.world.phys.shapes.CollisionContext.empty()));
            if(ray.getBlockPos().equals(toaster)&&ray.getType()==HitResult.Type.BLOCK)spots.add(b.immutable());
        }
        var preferred=toaster.below().relative(l.getBlockState(toaster).getValue(HorizontalDirectionalBlock.FACING),2);
        return spots.stream().min(Comparator.comparingDouble(b->b.distSqr(preferred))).orElseThrow();
    }
    private static boolean progress(ServerPlayer p,String name,String criterion){
        var h=p.server.getAdvancements().get(id(name));check(h!=null,"loaded "+name);
        var progress=p.getAdvancements().getOrStartProgress(h);
        check(progress.getCriterion(criterion)!=null,"criterion "+criterion);
        check(progress.isDone()==progress.getCriterion(criterion).isDone(),"criterion completion");
        return progress.isDone();
    }
    private static void state(ServerPlayer p,boolean toaster,boolean loaf,String action){
        check(progress(p,PREFIX+"toaster","done")==toaster && progress(p,PREFIX+"loaf","done")==loaf,action);
        System.out.println("BREAKFAST ACTUAL "+action+" toaster="+toaster+" loaf="+loaf+" player="+p.getUUID());
    }
    private static void check(boolean value,String msg){if(!value)throw new AssertionError(msg);}
    private void fail(Throwable t){done=true;t.printStackTrace();Minecraft.getInstance().stop();}
}
