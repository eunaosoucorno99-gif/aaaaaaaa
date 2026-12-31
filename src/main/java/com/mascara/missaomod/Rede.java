package com.mascara.missaomod;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

public class Rede {
    static final SimpleChannel CANAL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(MissaoMod.ID, "rede"), () -> "1", "1"::equals, "1"::equals);
    static final int VER = 0, ACEITAR = 1, ALTERNAR = 2, MIRAR = 3, SOLTAR = 4, HABILIDADE = 5, PEDIR = 6, GASTAR = 7, DISPARAR = 11, ESCOLHER = 12, GIRAR = 16; // 7..10 atributos, 12..15 espadas

    record Acao(int tipo) {}
    record Estado(int[] v) {}
    record Selecao(boolean ativa) {}

    record Aparencia(java.util.UUID id, int[] v, boolean abrir) {}
    record SalvarAparencia(int[] v) {}
    record Resultado(int rank, int qual) {}

    static void enviarPara(ServerPlayer p, Object msg) {
        CANAL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p), msg);
    }

    static void avisarSelecao(ServerPlayer p, boolean ativa) {
        CANAL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p), new Selecao(ativa));
    }

    static void registrar() {
        CANAL.registerMessage(3, Aparencia.class,
                (m, buf) -> { buf.writeUUID(m.id()); buf.writeVarIntArray(m.v()); buf.writeBoolean(m.abrir()); },
                buf -> new Aparencia(buf.readUUID(), buf.readVarIntArray(), buf.readBoolean()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(
                            net.minecraftforge.api.distmarker.Dist.CLIENT, () -> () -> {
                                if (m.abrir()) Visual.abrirTela = true; else Visual.definir(m.id(), m.v());
                            }));
                    ctx.get().setPacketHandled(true);
                });
        CANAL.registerMessage(4, SalvarAparencia.class,
                (m, buf) -> buf.writeVarIntArray(m.v()),
                buf -> new SalvarAparencia(buf.readVarIntArray(8)),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> { if (ctx.get().getSender() != null) Jogador.salvar(ctx.get().getSender(), m.v()); });
                    ctx.get().setPacketHandled(true);
                });
        CANAL.registerMessage(5, Resultado.class,
                (m, buf) -> { buf.writeVarInt(m.rank()); buf.writeVarInt(m.qual()); },
                buf -> new Resultado(buf.readVarInt(), buf.readVarInt()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(
                            net.minecraftforge.api.distmarker.Dist.CLIENT, () -> () -> TelaRoleta.resultado(m.rank(), m.qual())));
                    ctx.get().setPacketHandled(true);
                });
        CANAL.registerMessage(2, Selecao.class,
                (m, buf) -> buf.writeBoolean(m.ativa()),
                buf -> new Selecao(buf.readBoolean()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(
                            net.minecraftforge.api.distmarker.Dist.CLIENT, () -> () -> Cliente.selecionada = m.ativa()));
                    ctx.get().setPacketHandled(true);
                });
        CANAL.registerMessage(1, Estado.class,
                (m, buf) -> buf.writeVarIntArray(m.v()),
                buf -> new Estado(buf.readVarIntArray()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(
                            net.minecraftforge.api.distmarker.Dist.CLIENT, () -> () -> TelaSistema.v = m.v()));
                    ctx.get().setPacketHandled(true);
                });
        CANAL.registerMessage(0, Acao.class,
                (m, buf) -> buf.writeVarInt(m.tipo()),
                buf -> new Acao(buf.readVarInt()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> {
                        ServerPlayer p = ctx.get().getSender();
                        if (p == null) return;
                        switch (m.tipo()) {
                            case VER -> Missoes.ver(p);
                            case ACEITAR -> Missoes.aceitar(p);
                            case ALTERNAR -> EspadaVoadora.alternar(p);
                            case MIRAR -> EspadaVoadora.MIRANDO.add(p.getUUID());
                            case DISPARAR -> EspadaVoadora.disparar(p);
                            case SOLTAR -> EspadaVoadora.MIRANDO.remove(p.getUUID());
                            case HABILIDADE -> Sistema.habilidade(p);
                            case GIRAR -> Ranks.girar(p);
                            case PEDIR -> Sistema.enviar(p);
                            default -> {
                                if (m.tipo() >= GASTAR && m.tipo() < GASTAR + 4) Sistema.gastar(p, m.tipo() - GASTAR);
                                if (m.tipo() >= ESCOLHER && m.tipo() < ESCOLHER + 4) EspadaVoadora.escolher(p, m.tipo() - ESCOLHER);
                            }
                        }
                    });
                    ctx.get().setPacketHandled(true);
                });
    }
}
