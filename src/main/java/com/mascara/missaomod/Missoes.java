package com.mascara.missaomod;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import java.util.UUID;

public class Missoes {
    record Missao(String chave, EntityType<?> alvo, int qtd, String texto) {}

    static final Missao[] LISTA = {
        new Missao("vida", EntityType.ZOMBIE, 10, "Mate 10 zumbis. Ganha: +10 corações. Preço: seu MEDO (escuridão e sussurros até amanhecer)."),
        new Missao("velocidade", EntityType.SKELETON, 8, "Mate 8 esqueletos. Ganha: velocidade. Preço: 2 corações."),
        new Missao("forca", EntityType.SPIDER, 5, "Mate 5 aranhas. Ganha: +4 de dano. Preço: 5 níveis de XP."),
        new Missao("armadura", EntityType.ENDERMAN, 3, "Mate 3 endermen. Ganha: +6 de armadura. Preço: um pouco de lentidão.")
    };

    static CompoundTag dados(Player p) {
        CompoundTag raiz = p.getPersistentData();
        CompoundTag salvo = raiz.getCompound(Player.PERSISTED_NBT_TAG); // sobrevive à morte
        raiz.put(Player.PERSISTED_NBT_TAG, salvo);
        CompoundTag d = salvo.getCompound("missaomod");
        salvo.put("missaomod", d);
        return d;
    }

    static long hoje(ServerPlayer p) { return p.server.overworld().getDayTime() / 24000L; }

    static boolean usando(Player p) { return p.getItemBySlot(EquipmentSlot.HEAD).is(MissaoMod.MASCARA.get()); }

    static void falar(Player p, String s) { p.sendSystemMessage(Component.literal("§8[§6Máscara§8] §f" + s)); }

    /** Sorteia a missão do dia, se ainda não houver. */
    static void atualizar(ServerPlayer p) {
        CompoundTag d = dados(p);
        if (d.contains("dia") && d.getLong("dia") == hoje(p)) return;
        java.util.List<Integer> livres = new java.util.ArrayList<>();
        for (int i = 0; i < LISTA.length; i++) if (!d.getBoolean("ganhou_" + LISTA[i].chave())) livres.add(i);
        d.putLong("dia", hoje(p));
        d.putBoolean("aceita", false);
        d.putBoolean("feita", false);
        d.putInt("progresso", 0);
        d.putInt("missao", livres.isEmpty() ? -1 : livres.get(p.getRandom().nextInt(livres.size())));
        ver(p);
    }

    static void ver(ServerPlayer p) {
        if (!usando(p)) { falar(p, "Coloque a máscara primeiro."); return; }
        CompoundTag d = dados(p);
        if (!d.contains("dia") || d.getLong("dia") != hoje(p)) { atualizar(p); return; }
        int i = d.getInt("missao");
        if (i < 0) { falar(p, "Você já conquistou tudo que eu tinha."); return; }
        String estado = d.getBoolean("feita") ? "§aConcluída."
                : d.getBoolean("aceita") ? "§eProgresso: " + d.getInt("progresso") + "/" + LISTA[i].qtd()
                : "§7Aperte K para aceitar.";
        falar(p, LISTA[i].texto() + " " + estado);
    }

    static void aceitar(ServerPlayer p) {
        if (!usando(p)) { falar(p, "Coloque a máscara primeiro."); return; }
        atualizar(p);
        CompoundTag d = dados(p);
        int i = d.getInt("missao");
        if (i < 0 || d.getBoolean("aceita")) { ver(p); return; }
        String c = LISTA[i].chave();
        if (c.equals("forca")) {
            if (p.experienceLevel < 5) { falar(p, "Você precisa de 5 níveis de XP."); return; }
            p.giveExperienceLevels(-5);
        } else if (c.equals("vida")) {
            d.putLong("medo", hoje(p) + 1); // guarda dia+1 para 0 significar "sem medo"
        } else {
            d.putBoolean("pagou_" + c, true);
        }
        d.putBoolean("aceita", true);
        aplicar(p);
        falar(p, "Pacto feito. O preço já foi cobrado. Agora entre num portal para cumprir.");
    }

    @SubscribeEvent
    public void morte(LivingDeathEvent e) {
        if (!(e.getSource().getEntity() instanceof ServerPlayer p)) return;
        CompoundTag d = dados(p);
        int i = d.getInt("missao");
        if (i < 0 || !d.getBoolean("aceita") || d.getBoolean("feita") || d.getLong("dia") != hoje(p)) return;
        Missao m = LISTA[i];
        if (p.level().dimension() != Masmorra.MUNDO || e.getEntity().getType() != m.alvo()) return;
        d.putInt("progresso", d.getInt("progresso") + 1);
        if (d.getInt("progresso") >= m.qtd()) {
            d.putBoolean("feita", true);
            d.putBoolean("ganhou_" + m.chave(), true);
            aplicar(p);
            if (m.chave().equals("vida")) p.setHealth(p.getMaxHealth());
            falar(p, "§aMissão concluída! A recompensa é sua.");
            Sistema.ganharXp(p, 100);
        } else {
            p.displayClientMessage(Component.literal(d.getInt("progresso") + "/" + m.qtd()), true);
        }
    }

    static void modificar(ServerPlayer p, Attribute a, String nome, double valor, boolean ativo) {
        AttributeInstance inst = p.getAttribute(a);
        UUID id = UUID.nameUUIDFromBytes(nome.getBytes());
        if (inst == null) return;
        AttributeModifier atual = inst.getModifier(id);
        if (atual != null && atual.getAmount() != valor) { inst.removeModifier(id); atual = null; }
        boolean tem = atual != null;
        if (ativo && !tem) inst.addPermanentModifier(new AttributeModifier(id, nome, valor, AttributeModifier.Operation.ADDITION));
        if (!ativo && tem) inst.removeModifier(id);
    }

    static void aplicar(ServerPlayer p) {
        CompoundTag d = dados(p);
        modificar(p, Attributes.MAX_HEALTH, "mm_vida", 20, d.getBoolean("ganhou_vida"));
        modificar(p, Attributes.MOVEMENT_SPEED, "mm_vel", 0.02, d.getBoolean("ganhou_velocidade"));
        modificar(p, Attributes.ATTACK_DAMAGE, "mm_forca", 4, d.getBoolean("ganhou_forca"));
        modificar(p, Attributes.ARMOR, "mm_armadura", 6, d.getBoolean("ganhou_armadura"));
        modificar(p, Attributes.MAX_HEALTH, "mm_preco_vida", -4, d.getBoolean("pagou_velocidade"));
        modificar(p, Attributes.MOVEMENT_SPEED, "mm_preco_vel", -0.01, d.getBoolean("pagou_armadura"));
    }

    @SubscribeEvent
    public void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p) || p.tickCount % 20 != 0) return;
        aplicar(p);
        if (usando(p)) atualizar(p);
        String guilda = dados(p).getString("guilda");
        var bonus = guilda.equals("Aurora") ? MobEffects.DAMAGE_BOOST : guilda.equals("Lobos de Gelo") ? MobEffects.DAMAGE_RESISTANCE
                : guilda.equals("Abismo") ? MobEffects.MOVEMENT_SPEED : null;
        if (bonus != null) p.addEffect(new MobEffectInstance(bonus, 240, 0, true, false));
        if (dados(p).getLong("medo") == hoje(p) + 1 && p.getRandom().nextInt(30) == 0) {
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 120));
            p.playNotifySound(SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT, 1f, 1f);
        }
    }
}
