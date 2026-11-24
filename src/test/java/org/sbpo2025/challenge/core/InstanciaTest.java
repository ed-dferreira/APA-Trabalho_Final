package org.sbpo2025.challenge.core;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class InstanciaTest {

    @Test
    void criarMontaEstruturaCSREIndicesInvertidosCorretamente() {
        List<Map<Integer, Integer>> orders = List.of(
                Map.of(0, 2, 1, 4), // Pedido 0
                Map.of(1, 1)        // Pedido 1
        );
        List<Map<Integer, Integer>> aisles = List.of(
                Map.of(0, 10),      // Corredor 0
                Map.of(0, 5, 1, 8)  // Corredor 1
        );

        Instancia instancia = Instancia.criar(orders, aisles, 2, 3, 10);

        assertEquals(2, instancia.nItens());
        assertEquals(3, instancia.lb());
        assertEquals(10, instancia.ub());
        assertEquals(2, instancia.numeroDePedidos());
        assertEquals(2, instancia.numeroDeCorredores());

        // Totais por pedido
        assertEquals(6, instancia.totalPorPedido(0));
        assertEquals(1, instancia.totalPorPedido(1));

        // Totais por corredor
        assertEquals(10, instancia.totalPorCorredor(0));
        assertEquals(13, instancia.totalPorCorredor(1));

        // Índice invertido: onde está o item 0?
        assertEquals(2, instancia.quantidadeDeCorredoresComItem(0));
        // Onde está o item 1?
        assertEquals(1, instancia.quantidadeDeCorredoresComItem(1));
        assertEquals(1, instancia.corredorComItem(1, 0));
    }

    @Test
    void validacaoRejeitaParametrosInvalidos() {
        List<Map<Integer, Integer>> orders = List.of(Map.of(0, 1));
        List<Map<Integer, Integer>> aisles = List.of(Map.of(0, 1));

        // LB > UB
        assertThrows(IllegalArgumentException.class, () ->
                Instancia.criar(orders, aisles, 1, 10, 5));

        // Lista nula
        assertThrows(IllegalArgumentException.class, () ->
                Instancia.criar(null, aisles, 1, 0, 5));

        // nItens negativo
        assertThrows(IllegalArgumentException.class, () ->
                Instancia.criar(orders, aisles, -1, 0, 5));
    }
}
