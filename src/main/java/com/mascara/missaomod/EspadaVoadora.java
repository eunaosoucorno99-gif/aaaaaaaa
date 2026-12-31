package com.mascara.missaomod;

import net.minecraft.core.particles.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import net.minecraftforge.network.NetworkHooks;
import java.util.*;

public class EspadaVoadora extends Entity {
    static final int COSTAS = 0, FRENTE = 1, DISPARO = 2;
    private static final EntityDataAccessor<Integer> TIPO = SynchedEntityData.defineId(EspadaVoadora.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> MODO = SynchedEntityData.defineId(EspadaVoadora.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LUGAR = SynchedEntityData.defineId(EspadaVoadora.class, EntityDataSerializers.INT);
    static final Map<UUID, List<EspadaVoadora>> ATIVAS = new HashMap<>();
    static final Map<UUID, EspadaVoadora> ESCOLHIDA = new HashMap<>();
    static final Set<UUID> MIRANDO = new HashSet<>();

    private UUID dono;
    private int posicao, voo;
    private Vec3 direcao = Vec3.ZERO;
    private final Set<Integer> atingidos = new HashSet<>();

    public EspadaVoadora(EntityType<?> tipo, Level level) {
        super(tipo, level);
        noPhysics = true;
    }

    static Item espada(int tipo) {
        return switch (tipo) {
            case EspadaMagica.GELO -> MissaoMod.ESPADA_GELO.get();
            case EspadaMagica.FOGO -> MissaoMod.ESPADA_FOGO.get();
            case EspadaMagica.VOID -> MissaoMod.ESPADA_VOID.get();
            default -> MissaoMod.ESPADA_SOL.get();
        };
    }
    int tipo() { return entityData.get(TIPO); }
    int modo() { return entityData.get(MODO); }
    Item item() { return espada(tipo()); }
    float leque() { return (entityData.get(LUGAR) - 1.5f) * 18f; }

    static void recolher(ServerPlayer p) {
        List<EspadaVoadora> antigas = ATIVAS.remove(p.getUUID());
        if (antigas != null) antigas.forEach(Entity::discard);
        ESCOLHIDA.remove(p.getUUID());
        MIRANDO.remove(p.getUUID());
        Rede.avisarSelecao(p, false);
    }

    static boolean temAtivas(ServerPlayer p) {
        List<EspadaVoadora> l = ATIVAS.get(p.getUUID());
        return l != null && l.stream().anyMatch(e -> e.isAlive() && e.level() == p.level());
    }

    static void alternar(ServerPlayer p) {
        if (temAtivas(p)) recolher(p); else invocar(p);
    }

    static void invocar(ServerPlayer p) {
        recolher(p);
        List<Integer> tipos = new ArrayList<>();
        for (int t = 0; t < 4; t++) if (p.getInventory().countItem(espada(t)) > 0) tipos.add(t);
        if (tipos.isEmpty()) { Missoes.falar(p, "Derrote um chefão para ganhar uma espada gigante."); return; }
        List<EspadaVoadora> novas = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            EspadaVoadora e = new EspadaVoadora(MissaoMod.VOADORA.get(), p.level());
            e.dono = p.getUUID();
            e.posicao = i;
            e.entityData.set(LUGAR, i);
            e.entityData.set(TIPO, tipos.get(i % tipos.size()));
            e.setPos(p.getX(), p.getY() + 1, p.getZ());
            p.level().addFreshEntity(e);
            novas.add(e);
        }
        ATIVAS.put(p.getUUID(), novas);
    }

    static void escolher(ServerPlayer p, int tipo) {
        if (tipo < 0 || tipo > 3 || p.getInventory().countItem(espada(tipo)) == 0) return;
        if (!temAtivas(p) || ATIVAS.get(p.getUUID()).stream().noneMatch(e -> e.tipo() == tipo)) invocar(p);
        EspadaVoadora antes = ESCOLHIDA.get(p.getUUID());
        if (antes != null) antes.entityData.set(MODO, COSTAS);
        for (EspadaVoadora e : ATIVAS.getOrDefault(p.getUUID(), List.of())) {
            if (e.tipo() == tipo) {
                e.entityData.set(MODO, FRENTE);
                ESCOLHIDA.put(p.getUUID(), e);
                Rede.avisarSelecao(p, true);
                return;
            }
        }
    }

    static void disparar(ServerPlayer p) {
        EspadaVoadora e = ESCOLHIDA.get(p.getUUID());
        if (e == null || !e.isAlive() || e.modo() == DISPARO || !MIRANDO.contains(p.getUUID())) return;
        // mira no que estiver no centro da tela (bloco ou mob)
        Vec3 olho = p.getEyePosition();
        Vec3 alvo = p.pick(48, 1f, false).getLocation();
        EntityHitResult mob = ProjectileUtil.getEntityHitResult(p.level(), p, olho, alvo,
                new AABB(olho, alvo).inflate(1), x -> x instanceof LivingEntity l && Sistema.inimigo(p, l));
        if (mob != null) alvo = mob.getEntity().getBoundingBox().getCenter();
        e.direcao = alvo.subtract(e.centro()).normalize();
        e.voo = 0;
        e.atingidos.clear();
        e.apontar(e.direcao);
        e.entityData.set(MODO, DISPARO);
        p.level().playSound(null, p.blockPosition(), SoundEvents.TRIDENT_THROW, SoundSource.PLAYERS, 1f, 0.6f);
    }

    Vec3 centro() { return position().add(0, 0.5, 0); }

    private void apontar(Vec3 d) {
        setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
        setXRot((float) Math.toDegrees(-Math.atan2(d.y, d.horizontalDistance())));
    }

    private ParticleOptions particula() {
        return switch (tipo()) {
            case EspadaMagica.GELO -> ParticleTypes.SNOWFLAKE;
            case EspadaMagica.FOGO -> ParticleTypes.FLAME;
            case EspadaMagica.VOID -> ParticleTypes.REVERSE_PORTAL;
            default -> ParticleTypes.END_ROD;
        };
    }

    private void ferir(ServerPlayer p, AABB area) {
        int est = Sistema.estagio(p);
        for (LivingEntity x : level().getEntitiesOfClass(LivingEntity.class, area, alvo -> Sistema.inimigo(p, alvo))) {
            if (atingidos.add(x.getId())
                    && x.hurt(damageSources().playerAttack(p), 10f + 6f * est + Sistema.pontosEm(p, 3) * 0.5f))
                EspadaMagica.efeito(tipo(), x, est);
        }
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide) return;
        ServerPlayer p = getServer().getPlayerList().getPlayer(dono);
        if (p == null || !p.isAlive() || p.level() != level() || p.getInventory().countItem(item()) == 0) {
            if (p != null && ESCOLHIDA.remove(dono, this)) Rede.avisarSelecao(p, false);
            discard();
            return;
        }
        if (posicao == 0 && tickCount % 4 == 0) anel(p);
        ServerPlayer dona = p;
        if (modo() == DISPARO) { voar(dona); return; }

        Vec3 alvo;
        if (modo() == FRENTE) {
            boolean mira = MIRANDO.contains(dono);
            Vec3 olhar = mira ? p.getLookAngle() : Vec3.directionFromRotation(0, p.getYRot());
            Vec3 direita = Vec3.directionFromRotation(0, p.getYRot() + 90);
            alvo = p.getEyePosition().add(olhar.scale(3)).add(direita.scale(1.3)).add(0, -0.7, 0);
            setYRot(p.getYRot());
            setXRot(mira ? p.getXRot() : 0);
        } else {
            Vec3 frente = Vec3.directionFromRotation(0, p.getYRot());
            Vec3 lado = new Vec3(-frente.z, 0, frente.x);
            double desvio = posicao - 1.5;
            alvo = p.position().add(frente.scale(-0.9 - posicao * 0.03)).add(lado.scale(desvio * 0.7))
                    .add(0, 2.0 - Math.abs(desvio) * 0.25, 0);
            setYRot(p.getYRot());
            setXRot(0);
        }
        Vec3 delta = alvo.subtract(centro());
        if (delta.length() > 3 && modo() == COSTAS) delta = delta.normalize().scale(3);
        setPos(position().add(delta));
    }

    private void voar(ServerPlayer p) {
        boolean bateu = false;
        for (int i = 0; i < 3 && !bateu; i++) {
            Vec3 de = centro(), ate = de.add(direcao);
            BlockHitResult bloco = level().clip(new ClipContext(de, ate, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            bateu = bloco.getType() != HitResult.Type.MISS;
            setPos(position().add(direcao));
            ferir(p, getBoundingBox().inflate(0.6));
        }
        p.serverLevel().sendParticles(particula(), getX(), getY() + 0.5, getZ(), 6, 0.2, 0.2, 0.2, 0.02);
        if (bateu || ++voo >= 16) {
            ferir(p, getBoundingBox().inflate(3));
            p.serverLevel().sendParticles(particula(), getX(), getY() + 0.5, getZ(), 80, 1, 1, 1, 0.15);
            level().playSound(null, blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.6f, 1.3f);
            entityData.set(MODO, FRENTE);
        }
    }

    private static void anel(ServerPlayer p) {
        DustParticleOptions luz = new DustParticleOptions(new org.joml.Vector3f(1f, 0.85f, 0.3f), 1.2f);
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI / 12;
            p.serverLevel().sendParticles(luz, p.getX() + Math.cos(a) * 1.8, p.getY() + 0.1,
                    p.getZ() + Math.sin(a) * 1.8, 1, 0, 0, 0, 0);
        }
    }

    @Override protected void defineSynchedData() {
        entityData.define(TIPO, 0);
        entityData.define(MODO, 0);
        entityData.define(LUGAR, 0);
    }
    @Override protected void readAdditionalSaveData(CompoundTag t) {}
    @Override protected void addAdditionalSaveData(CompoundTag t) {}
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket() { return NetworkHooks.getEntitySpawningPacket(this); }
}
