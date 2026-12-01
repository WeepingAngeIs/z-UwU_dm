package dev.uwu.weaponcheck;

import dev.uwu.dimension.People;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod("uwu_keeper_voice_check")
public final class VoiceRoom {
    record Case(String subject,String action) {
        String label(){return subject+"-"+action;}
        String event(){
            if(subject.equals("vanilla"))return "minecraft:entity.zombie_villager."+action;
            if(subject.endsWith("living"))return "uwudimension:"+subject.split("_")[0]+"_voice";
            return "uwudimension:"+subject+"_zombie_"+action;
        }
    }
    private static final List<Case> cases=new ArrayList<>();
    static {
        for(String action:List.of("ambient","hurt","death"))
            for(String subject:List.of("petal","dusk","vanilla"))cases.add(new Case(subject,action));
        cases.add(new Case("petal_living","ambient"));cases.add(new Case("dusk_living","ambient"));
    }
    private boolean opened,room,done;
    private int index,ticks,phase,actorId=-1,heard;
    private long since;
    private Case trial;
    private CompletableFuture<?> serverTask;
    private Process recorder;
    private final Path refs=Evidence.OUTPUT.resolveSibling("reference-only");
    public VoiceRoom()throws Exception {
        CandidateJarProbe.verify();Evidence.initialize();Files.createDirectories(refs);
        NeoForge.EVENT_BUS.addListener(this::tick);
    }
    private void tick(ClientTickEvent.Post e){
        var mc=Minecraft.getInstance();
        if(done)return;
        try{
            if(++ticks>7500)throw new IllegalStateException("voice room timeout");
            if(!opened && mc.screen instanceof TitleScreen title){
                opened=true;
                mc.createWorldOpenFlows().createFreshLevel("UndeadListeningRoom",
                    new LevelSettings("Undead voices",GameType.CREATIVE,false,Difficulty.NORMAL,true,new GameRules(),WorldDataConfiguration.DEFAULT),
                    new WorldOptions(152045L,false,false),WorldPresets::createNormalWorldDimensions,title);return;
            }
            if(mc.player==null){
                if(opened && mc.screen!=null)for(var w:List.copyOf(mc.screen.children()))
                    if(w instanceof Button b && Set.of("Proceed","I know what I'm doing!").contains(b.getMessage().getString())){b.onPress();break;}
                return;
            }
            if(mc.screen!=null||mc.player.tickCount<30)return;
            mc.setWindowActive(true);
            if(serverTask!=null){if(!serverTask.isDone())return;serverTask.join();serverTask=null;}
            var server=mc.getSingleplayerServer();var uuid=mc.player.getUUID();
            if(!room){
                room=true;
                mc.getSoundManager().stop();
                for(var source:SoundSource.values())mc.options.getSoundSourceOptionInstance(source).set(
                    Set.of(SoundSource.MASTER,SoundSource.HOSTILE,SoundSource.NEUTRAL).contains(source)?1.0:0.0);
                mc.getSoundManager().addListener(this::listen);
                serverTask=server.submit(()->{
                    var p=server.getPlayerList().getPlayer(uuid);var level=p.serverLevel();
                    level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,server);
                    level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,server);level.setDayTime(18000);
                    for(var pos:BlockPos.betweenClosed(new BlockPos(3,244,3),new BlockPos(14,249,15)))
                        level.setBlock(pos,pos.getY()==244?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState(),2);
                    p.teleportTo(level,8.5,245,11.5,Set.of(),180,0);return true;
                });return;
            }
            if(phase==0){
                if(index==cases.size()){done=true;System.out.println("NATIVE UNDEAD KEEPER PLAYBACK COMPLETE");mc.stop();return;}
                trial=cases.get(index);
                serverTask=server.submit(()->{
                    var level=server.getPlayerList().getPlayer(uuid).serverLevel();
                    if(level.getEntity(actorId) instanceof Mob old)old.discard();
                    Mob actor=switch(trial.subject){
                        case "petal" -> People.PETAL_ZOMBIE.get().create(level);
                        case "dusk" -> People.DUSK_ZOMBIE.get().create(level);
                        case "vanilla" -> EntityType.ZOMBIE_VILLAGER.create(level);
                        case "petal_living" -> People.PETAL_KEEPER.get().create(level);
                        default -> People.DUSK_KEEPER.get().create(level);
                    };
                    actor.setNoAi(true);actor.setPersistenceRequired();actor.setNoGravity(true);actor.ambientSoundTime=-16000;
                    actor.moveTo(8.5,245,8.5,0,0);level.addFreshEntity(actor);actorId=actor.getId();return true;
                });phase=1;return;
            }
            if(phase==1){
                if(mc.level.getEntity(actorId)==null || mc.player.getY()<244)return;
                heard=0;mc.getSoundManager().stop();
                recorder=new ProcessBuilder("parec","--raw","--device=keeper.monitor","--format=s16le","--rate=24000","--channels=1","--latency-msec=30")
                    .redirectOutput(Evidence.OUTPUT.resolve(trial.label()+".pcm").toFile()).redirectError(ProcessBuilder.Redirect.INHERIT).start();
                since=System.nanoTime();phase=2;return;
            }
            if(phase==2 && elapsed()>.8){
                if(!recorder.isAlive())throw new AssertionError("audio recorder quit");
                phase=3;since=System.nanoTime();
                serverTask=server.submit(()->{
                    var l=server.getPlayerList().getPlayer(uuid).serverLevel();var actor=(Mob)l.getEntity(actorId);
                    switch(trial.action){
                        case "ambient" -> actor.playAmbientSound();
                        case "hurt" -> Evidence.require(actor.hurt(l.damageSources().generic(),2)&&actor.isAlive(),"actual nonlethal damage");
                        case "death" -> Evidence.require(actor.hurt(l.damageSources().generic(),200)&&actor.isDeadOrDying(),"actual lethal damage");
                        default -> throw new AssertionError();
                    }
                    return true;
                });return;
            }
            if(phase==3 && elapsed()>2.75){
                recorder.destroy();recorder.waitFor();recorder=null;
                Evidence.require(heard==1,"Expected one "+trial.event()+" playback for "+trial.label()+", got "+heard);
                System.out.println("KEEPER VOICE RECORDED "+trial.label());phase=0;index++;
            }
        }catch(Throwable ex){failure(ex);}
    }
    private double elapsed(){return (System.nanoTime()-since)*1e-9;}
    private void listen(SoundInstance instance,WeighedSoundEvents event,float range){
        if(phase!=3 || done)return;
        String actual=instance.getLocation().toString();
        if(!actual.contains("zombie_villager.")&&!actual.startsWith("uwudimension:"))return;
        try{
            Evidence.require(actual.equals(trial.event()),trial.label()+" unexpectedly played "+actual);
            heard++;
            var clip=instance.getSound().getPath();
            var caption=event.getSubtitle();Evidence.require(caption!=null,"Missing subtitle");
            String words=caption.getString();Evidence.require(!words.startsWith("subtitles."),"Untranslated "+words);
            var dest=refs.resolve(trial.label()+".ogg");
            try(var stream=Minecraft.getInstance().getResourceManager().getResourceOrThrow(clip).open()){
                Files.copy(stream,dest,StandardCopyOption.REPLACE_EXISTING);
            }
            Evidence.line("voices.tsv",trial.label()+"\t"+actual+"\t"+clip+"\t"+instance.getPitch()+"\t"+words);
        }catch(Throwable t){failure(t);}
    }
    private void failure(Throwable t){
        t.printStackTrace();if(recorder!=null)recorder.destroy();done=true;Minecraft.getInstance().stop();
    }
}
