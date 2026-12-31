package com.mascara.missaomod;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class Secundarias {
    record Pedido(Item item, int qtd, String nome, int esmeraldas, int xp) {}

    static void falarCom(ServerPlayer p) {
        Pedido[] lista = {
            new Pedido(Items.WHEAT, 20, "trigos", 4, 40), new Pedido(Items.OAK_LOG, 32, "troncos de carvalho", 4, 40),
            new Pedido(Items.IRON_INGOT, 10, "barras de ferro", 8, 80), new Pedido(Items.BONE, 16, "ossos", 6, 70),
            new Pedido(Items.STRING, 16, "linhas", 6, 70), new Pedido(Items.ENDER_PEARL, 4, "pérolas do End", 14, 150)};
        var d = Missoes.dados(p);
        int i = d.getInt("secundaria") - 1;
        if (i < 0) {
            i = p.getRandom().nextInt(lista.length);
            d.putInt("secundaria", i + 1);
        } else if (p.getInventory().countItem(lista[i].item()) >= lista[i].qtd()) {
            Item pedido = lista[i].item();
            p.getInventory().clearOrCountMatchingItems(s -> s.is(pedido), lista[i].qtd(), p.inventoryMenu.getCraftSlots());
            ItemStack premio = new ItemStack(Items.EMERALD, lista[i].esmeraldas());
            if (!p.addItem(premio)) p.drop(premio, false);
            d.putInt("secundaria", 0);
            Missoes.falar(p, "§aEntrega feita! Volte para outra missão.");
            Sistema.ganharXp(p, lista[i].xp());
            return;
        }
        Missoes.falar(p, "Traga " + lista[i].qtd() + " " + lista[i].nome() + ". Pago " + lista[i].esmeraldas() + " esmeraldas.");
    }
}
