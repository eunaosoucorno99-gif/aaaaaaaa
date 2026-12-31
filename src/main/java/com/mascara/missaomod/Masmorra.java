package com.mascara.missaomod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public class Masmorra {
    static final ResourceKey<Level> MUNDO = ResourceKey.create(Registries.DIMENSION,
            new ResourceLocation(MissaoMod.ID, "masmorra"));

    static boolean entrar(ServerPlayer p, int rank) {
        ServerLevel m = p.server.getLevel(MUNDO);
        if (m == null || p.level().dimension() == MUNDO) return false;
        if (p.level().getDifficulty() == Difficulty.PEACEFUL) {
            p.displayClientMessage(net.minecraft.network.chat.Component.literal("Saia do modo pacífico para entrar."), true);
            return false;
        }
        CompoundTag d = Missoes.dados(p);
        d.putString("volta_mundo", p.level().dimension().location().toString());
        d.putDouble("volta_x", p.getX());
        d.putDouble("volta_y", p.getY());
        d.putDouble("volta_z", p.getZ());

        int cx = Math.floorMod(p.getUUID().hashCode(), 2000) * 64;
        BlockPos.MutableBlockPos b = new BlockPos.MutableBlockPos();
        for (int x = -12; x <= 12; x++) for (int z = -12; z <= 12; z++) for (int y = 63; y <= 72; y++) {
            boolean parede = Math.abs(x) == 12 || Math.abs(z) == 12 || y == 63 || y == 72;
            boolean luz = parede && Math.floorMod(x, 4) == 0 && Math.floorMod(z, 4) == 0;
            m.setBlock(b.set(cx + x, y, z), (luz ? Blocks.SEA_LANTERN : parede ? Blocks.DEEPSLATE_BRICKS : Blocks.AIR).defaultBlockState(), 2);
        }
        for (Mob velho : m.getEntitiesOfClass(Mob.class, new net.minecraft.world.phys.AABB(cx - 13, 60, -13, cx + 13, 75, 13)))
            velho.discard();
        p.teleportTo(m, cx + 0.5, 64, -9.5, 0, 0);

        int total = 0;
        EntityType<?>[] comuns = {EntityType.ZOMBIE, EntityType.SPIDER, EntityType.SKELETON, EntityType.HUSK};
        for (int i = 0; i < 5 + rank * 3; i++) total += criar(p, m, comuns[p.getRandom().nextInt(Math.min(4, 2 + rank))], cx);
        int missao = d.getInt("missao");
        if (d.getBoolean("aceita") && !d.getBoolean("feita") && missao >= 0 && d.getLong("dia") == Missoes.hoje(p)) {
            Missoes.Missao alvo = Missoes.LISTA[missao];
            for (int i = d.getInt("progresso"); i < alvo.qtd(); i++) total += criar(p, m, alvo.alvo(), cx);
        }
        if (rank == 1) total += chefinho(p, m, EntityType.VINDICATOR, cx, 60, "§9Capitão do Portal");
        if (rank == 2) {
            EntityType<?>[] fracos = {MissaoMod.GUARDIAO.get(), MissaoMod.GLACIAL.get(), MissaoMod.INFERNAL.get()};
            total += chefinho(p, m, fracos[p.getRandom().nextInt(3)], cx, 90, "§5Chefe Enfraquecido");
        }
        if (rank >= 3) {
            EntityType<?>[] chefes = {MissaoMod.GUARDIAO.get(), MissaoMod.GLACIAL.get(), MissaoMod.INFERNAL.get(), MissaoMod.CEIFADOR.get()};
            total += criar(p, m, chefes[p.getRandom().nextInt(4)], cx);
        }
        d.putInt("restam", total);
        d.putInt("rank", rank);
        d.putBoolean("na_masmorra", true);
        Missoes.falar(p, "Portal Rank " + PortalEntidade.RANKS[rank] + ": derrote " + total + " inimigos.");
        return true;
    }

    private static int criar(ServerPlayer p, ServerLevel m, EntityType<?> tipo, int cx) {
        if (!(tipo.create(m) instanceof Mob mob)) return 0;
        mob.moveTo(cx - 8 + p.getRandom().nextInt(17), 64, p.getRandom().nextInt(10), 180, 0);
        mob.finalizeSpawn(m, m.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.EVENT, null, null);
        mob.setPersistenceRequired();
        mob.getPersistentData().putUUID("mm_dono", p.getUUID());
        mob.setTarget(p);
        return m.addFreshEntity(mob) ? 1 : 0;
    }

    private static int chefinho(ServerPlayer p, ServerLevel m, EntityType<?> tipo, int cx, double vida, String nome) {
        if (!(tipo.create(m) instanceof Mob mob)) return 0;
        mob.moveTo(cx + 0.5, 64, 8.5, 180, 0);
        mob.finalizeSpawn(m, m.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.EVENT, null, null);
        mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(vida);
        mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE).setBaseValue(6);
        mob.setHealth((float) vida);
        mob.setCustomName(net.minecraft.network.chat.Component.literal(nome));
        mob.setPersistenceRequired();
        mob.getPersistentData().putUUID("mm_dono", p.getUUID());
        mob.getPersistentData().putBoolean("mm_fraco", true);
        mob.setTarget(p);
        return m.addFreshEntity(mob) ? 1 : 0;
    }

    static void sair(ServerPlayer p) {
        CompoundTag d = Missoes.dados(p);
        d.putBoolean("na_masmorra", false);
        ServerLevel destino = p.server.getLevel(ResourceKey.create(Registries.DIMENSION, new ResourceLocation(d.getString("volta_mundo"))));
        if (destino == null) destino = p.server.overworld();
        p.teleportTo(destino, d.getDouble("volta_x"), d.getDouble("volta_y"), d.getDouble("volta_z"), p.getYRot(), 0);
    }

    static void abrirPortal(ServerLevel mundo, double x, double y, double z, int rank) {
        PortalEntidade portal = new PortalEntidade(MissaoMod.PORTAL.get(), mundo);
        portal.definir(rank);
        portal.setPos(x, y, z);
        mundo.addFreshEntity(portal);
    }

    static int sortearRank(ServerPlayer p) {
        int n = p.getRandom().nextInt(100);
        return n < 35 ? 0 : n < 60 ? 1 : n < 80 ? 2 : n < 93 ? 3 : 4;
    }

    @SubscribeEvent
    public void morte(LivingDeathEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            if (p.level().dimension() != MUNDO) return;
            // morrer no portal não mata: você é expulso e não perde os itens
            e.setCanceled(true);
            p.setHealth(p.getMaxHealth() / 2);
            p.clearFire();
            p.invulnerableTime = 60;
            CompoundTag dd = Missoes.dados(p);
            dd.putBoolean("na_masmorra", false);
            dd.putInt("sair_em", 0);
            dd.putBoolean("expulsar", true);
            return;
        }
        CompoundTag t = e.getEntity().getPersistentData();
        if (!t.hasUUID("mm_dono") || e.getEntity().getServer() == null) return;
        ServerPlayer p = e.getEntity().getServer().getPlayerList().getPlayer(t.getUUID("mm_dono"));
        if (p == null) return;
        CompoundTag d = Missoes.dados(p);
        if (!d.getBoolean("na_masmorra")) return;
        d.putInt("restam", d.getInt("restam") - 1);
        p.displayClientMessage(net.minecraft.network.chat.Component.literal("Restam " + d.getInt("restam")), true);
        if (d.getInt("restam") <= 0) d.putInt("sair_em", 100);
    }

    @SubscribeEvent
    public void teleporte(EntityTeleportEvent.EnderEntity e) {
        if (e.getEntityLiving().getPersistentData().hasUUID("mm_dono")) e.setCanceled(true);
    }

    @SubscribeEvent
    public void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p) || !p.isAlive()) return;
        CompoundTag d = Missoes.dados(p);
        if (d.getBoolean("expulsar")) {
            d.putBoolean("expulsar", false);
            sair(p);
            Missoes.falar(p, "§cVocê falhou no portal.");
            return;
        }
        if (d.getInt("sair_em") > 0) {
            d.putInt("sair_em", d.getInt("sair_em") - 1);
            if (d.getInt("sair_em") == 0 && p.level().dimension() == MUNDO) {
                int rank = d.getInt("rank");
                sair(p);
                Sistema.ganharXp(p, 100 * (rank + 1) * (rank + 1));
                ItemStack premio = new ItemStack(rank >= 3 ? Items.DIAMOND : Items.GOLD_INGOT, 2 + rank);
                if (!p.addItem(premio)) p.drop(premio, false);
                ItemStack moedas = new ItemStack(Items.EMERALD, (rank + 1) * 3);
                if (!p.addItem(moedas)) p.drop(moedas, false);
                if (rank >= 2) d.putInt("fichas", d.getInt("fichas") + 1);
                Missoes.falar(p, "§aPortal concluído!");
            }
            return;
        }
        // portais aparecem sozinhos no mundo normal, mais ou menos a cada 5 minutos
        if (p.level().dimension() == Level.OVERWORLD && p.tickCount % 6000 == 1200) {
            double a = p.getRandom().nextDouble() * Math.PI * 2;
            int x = (int) (p.getX() + Math.cos(a) * 24), z = (int) (p.getZ() + Math.sin(a) * 24);
            int y = p.serverLevel().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            abrirPortal(p.serverLevel(), x + 0.5, y, z + 0.5, sortearRank(p));
            Missoes.falar(p, "§dUm portal se abriu perto de você (x " + x + ", z " + z + ").");
        }
    }
}
