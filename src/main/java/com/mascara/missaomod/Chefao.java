package com.mascara.missaomod;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class Chefao extends Zombie {
    private final ServerBossEvent barra = new ServerBossEvent(Component.empty(),
            BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);

    public Chefao(EntityType<? extends Zombie> tipo, Level level) {
        super(tipo, level);
        xpReward = 100;
    }

    @Override public boolean startRiding(net.minecraft.world.entity.Entity e, boolean forcar) { return false; }
    @Override public boolean isBaby() { return false; }
    @Override protected boolean isSunSensitive() { return false; }
    @Override protected boolean convertsInWater() { return false; }
    @Override public boolean removeWhenFarAway(double d) { return false; }

    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        barra.setName(getDisplayName());
        barra.setProgress(getHealth() / getMaxHealth());
    }

    @Override public void startSeenByPlayer(ServerPlayer p) { super.startSeenByPlayer(p); barra.addPlayer(p); }
    @Override public void stopSeenByPlayer(ServerPlayer p) { super.stopSeenByPlayer(p); barra.removePlayer(p); }

    @Override protected void dropCustomDeathLoot(DamageSource s, int looting, boolean porJogador) {
        var espada = getType() == MissaoMod.GUARDIAO.get() ? MissaoMod.ESPADA_SOL
                : getType() == MissaoMod.GLACIAL.get() ? MissaoMod.ESPADA_GELO
                : getType() == MissaoMod.INFERNAL.get() ? MissaoMod.ESPADA_FOGO : MissaoMod.ESPADA_VOID;
        // versão enfraquecida (rank B) só solta a espada às vezes
        if (getPersistentData().getBoolean("mm_fraco") && random.nextInt(4) != 0) return;
        ItemStack premio = new ItemStack(espada.get());
        // chefão de portal: a espada vai direto para o inventário de quem entrou
                if (getPersistentData().hasUUID("mm_dono") && level().getServer() != null) {
         ServerPlayer p = level().getServer().getPlayerList().getPlayer(getPersistentData().getUUID("mm_dono"));
         if (p != null && p.addItem(premio)) return;
     }
        spawnAtLocation(premio);
    }
}

        spawnAtLocation(premio);
    }
}
