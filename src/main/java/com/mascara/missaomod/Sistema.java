package com.mascara.missaomod;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.network.PacketDistributor;

public class Sistema {
    static final String[] ATRIBUTOS = {"forca", "agilidade", "vitalidade", "poder"};

    static int nivel(ServerPlayer p) { return Math.max(1, Missoes.dados(p).getInt("nivel")); }
    static int estagio(ServerPlayer p) { int n = nivel(p); return n >= 20 ? 3 : n >= 10 ? 2 : 1; }
    static int pontosEm(ServerPlayer p, int i) { return Missoes.dados(p).getInt(ATRIBUTOS[i]); }

    static void ganharXp(ServerPlayer p, int xp) {
        CompoundTag d = Missoes.dados(p);
        if (!d.getString("guilda").isEmpty()) xp += xp / 4;
        int n = nivel(p), total = d.getInt("xp") + xp;
        while (total >= n * 50) {
            total -= n * 50;
            n++;
            d.putInt("pontos", d.getInt("pontos") + 3);
            d.putInt("fichas", d.getInt("fichas") + 1);
            Missoes.falar(p, "§eSUBIU DE NÍVEL! Nível " + n);
            if (n == 10 || n == 20) Missoes.falar(p, "§eSuas espadas evoluíram!");
            p.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1f, 1f);
        }
        d.putInt("nivel", n);
        d.putInt("xp", total);
        enviar(p);
    }

    static void gastar(ServerPlayer p, int i) {
        CompoundTag d = Missoes.dados(p);
        if (d.getInt("pontos") <= 0 || pontosEm(p, i) >= 30) return;
        d.putInt("pontos", d.getInt("pontos") - 1);
        d.putInt(ATRIBUTOS[i], pontosEm(p, i) + 1);
        aplicar(p);
        enviar(p);
    }

    static void enviar(ServerPlayer p) {
        CompoundTag d = Missoes.dados(p);
        int[] v = {nivel(p), d.getInt("xp"), d.getInt("pontos"), pontosEm(p, 0), pontosEm(p, 1), pontosEm(p, 2), pontosEm(p, 3), d.getInt("fichas")};
        Rede.CANAL.send(PacketDistributor.PLAYER.with(() -> p), new Rede.Estado(v));
    }

    static void aplicar(ServerPlayer p) {
        Missoes.modificar(p, Attributes.ATTACK_DAMAGE, "sis_forca", pontosEm(p, 0) * 0.5, pontosEm(p, 0) > 0);
        Missoes.modificar(p, Attributes.MOVEMENT_SPEED, "sis_agi", pontosEm(p, 1) * 0.001, pontosEm(p, 1) > 0);
        Missoes.modificar(p, Attributes.MAX_HEALTH, "sis_vit", pontosEm(p, 2), pontosEm(p, 2) > 0);
    }

    static boolean inimigo(ServerPlayer p, LivingEntity x) {
        return x != p && x.isAlive() && !x.isAlliedTo(p) && !(x instanceof ArmorStand)
                && !(x instanceof TamableAnimal t && t.isOwnedBy(p));
    }

    static void habilidade(ServerPlayer p) {
        EspadaVoadora voadora = EspadaVoadora.ESCOLHIDA.get(p.getUUID());
        int tipo;
        if (voadora != null && voadora.isAlive()) tipo = voadora.tipo();
        else if (p.getMainHandItem().getItem() instanceof EspadaMagica m) tipo = m.tipo;
        else { Missoes.falar(p, "Segure uma espada gigante ou escolha uma (V)."); return; }
        var item = EspadaVoadora.espada(tipo);
        if (p.getCooldowns().isOnCooldown(item)) return;
        p.getCooldowns().addCooldown(item, 160);
        int est = estagio(p);
        Vec3 olhar = p.getLookAngle();
        // Sol: raio em linha; Gelo: nova ao redor; Fogo: onda em cone; Void: buraco negro que puxa
        double raio = tipo == EspadaMagica.SOL ? 14 + 4 * est : 5 + 2 * est;
        for (LivingEntity x : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(raio), alvo -> inimigo(p, alvo))) {
            Vec3 ate = x.getBoundingBox().getCenter().subtract(p.getEyePosition());
            double frente = ate.dot(olhar);
            if (tipo == EspadaMagica.SOL && (frente < 0 || ate.subtract(olhar.scale(frente)).length() > 1.5 + x.getBbWidth())) continue;
            if (tipo == EspadaMagica.FOGO && ate.normalize().dot(olhar) < 0.5) continue;
            x.hurt(p.damageSources().playerAttack(p), 8f * est + pontosEm(p, 3) * 0.5f);
            EspadaMagica.efeito(tipo, x, est);
            if (tipo == EspadaMagica.VOID) {
                x.setDeltaMovement(p.position().subtract(x.position()).normalize().scale(1.2).add(0, 0.3, 0));
                x.hurtMarked = true;
            }
        }
        var nivelServidor = p.serverLevel();
        if (tipo == EspadaMagica.SOL || tipo == EspadaMagica.FOGO) {
            for (int i = 2; i < raio; i++) {
                Vec3 q = p.getEyePosition().add(olhar.scale(i));
                double espalha = tipo == EspadaMagica.FOGO ? i * 0.25 : 0.15;
                nivelServidor.sendParticles(tipo == EspadaMagica.SOL ? ParticleTypes.END_ROD : ParticleTypes.FLAME,
                        q.x, q.y - 0.3, q.z, 12, espalha, espalha, espalha, 0.01);
            }
        } else {
            nivelServidor.sendParticles(tipo == EspadaMagica.GELO ? ParticleTypes.SNOWFLAKE : ParticleTypes.REVERSE_PORTAL,
                    p.getX(), p.getY() + 1, p.getZ(), 300, raio / 2, 0.5, raio / 2, 0.05);
        }
        p.playNotifySound(SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1f, 0.6f);
    }

    @SubscribeEvent
    public void morte(LivingDeathEvent e) {
        if (e.getSource().getEntity() instanceof ServerPlayer p && e.getEntity() != p)
            ganharXp(p, Math.max(1, (int) (e.getEntity().getMaxHealth() / 2)));
    }

    @SubscribeEvent
    public void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase == TickEvent.Phase.END && e.player instanceof ServerPlayer p && p.tickCount % 20 == 0) aplicar(p);
    }
}
