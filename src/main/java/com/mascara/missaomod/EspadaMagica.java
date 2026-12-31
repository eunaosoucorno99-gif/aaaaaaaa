package com.mascara.missaomod;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;

public class EspadaMagica extends SwordItem {
    public static final int SOL = 0, GELO = 1, FOGO = 2, VOID = 3;
    final int tipo;

    public EspadaMagica(int tipo) {
        super(Tiers.NETHERITE, 8, -2.8f, new Item.Properties().fireResistant());
        this.tipo = tipo;
    }

    static void efeito(int tipo, LivingEntity alvo, int estagio) {
        int t = 60 * estagio;
        switch (tipo) {
            case SOL -> alvo.addEffect(new MobEffectInstance(MobEffects.GLOWING, t));
            case GELO -> { alvo.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, t, estagio)); alvo.setTicksFrozen(200); }
            case FOGO -> alvo.setSecondsOnFire(3 * estagio);
            case VOID -> alvo.addEffect(new MobEffectInstance(MobEffects.WITHER, t, estagio - 1));
        }
    }

    @Override public boolean hurtEnemy(ItemStack s, LivingEntity alvo, LivingEntity quem) {
        if (quem instanceof net.minecraft.server.level.ServerPlayer p) efeito(tipo, alvo, Sistema.estagio(p));
        return super.hurtEnemy(s, alvo, quem);
    }
}
