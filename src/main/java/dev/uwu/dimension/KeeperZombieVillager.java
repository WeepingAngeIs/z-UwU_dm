package dev.uwu.dimension;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.ZombieVillager;
import net.minecraft.world.level.Level;

/** Dedicated resident-undead type so these villagers never revert to vanilla zombie villagers. */
public final class KeeperZombieVillager extends ZombieVillager {
    public KeeperZombieVillager(EntityType<? extends KeeperZombieVillager> type, Level level) {
        super(type, level);
    }

    private boolean isDuskKeeper() {
        return getType() == People.DUSK_ZOMBIE.get();
    }

    @Override
    public SoundEvent getAmbientSound() {
        return (isDuskKeeper() ? People.DUSK_ZOMBIE_AMBIENT : People.PETAL_ZOMBIE_AMBIENT).get();
    }

    @Override
    public SoundEvent getHurtSound(DamageSource source) {
        return (isDuskKeeper() ? People.DUSK_ZOMBIE_HURT : People.PETAL_ZOMBIE_HURT).get();
    }

    @Override
    public SoundEvent getDeathSound() {
        return (isDuskKeeper() ? People.DUSK_ZOMBIE_DEATH : People.PETAL_ZOMBIE_DEATH).get();
    }
}
