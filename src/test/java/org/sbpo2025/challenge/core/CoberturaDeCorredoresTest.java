package org.sbpo2025.challenge.core;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CoberturaDeCorredoresTest {

    @Test
    void completarAdicionaCorredoresParaCobrirDeficit() {
        // Pedido 0 precisa de: item 0 (2 un), item 1 (3 un)
        List<Map<Integer, Integer>> orders = List.of(
                Map.of(0, 2, 1, 3)
        );
        // Corredor 0 tem: item 0 (2 un)
        // Corredor 1 tem: item 1 (4 un)
        List<Map<Integer, Integer>> aisles = List.of(
                Map.of(0, 2),
                Map.of(1, 4)
        );

        Instancia instancia = Instancia.criar(orders, aisles, 2, 0, 10);
        Solucao solucao = new Solucao(instancia);
        solucao.adicionarPedido(0);

        CoberturaDeCorredores cobertura = new CoberturaDeCorredores();
        boolean coberto = cobertura.completar(solucao);

        assertTrue(coberto, "Deveria cobrir todo o déficit.");
        assertTrue(solucao.corredorVisitado(0), "Corredor 0 deve ser visitado para o item 0.");
        assertTrue(solucao.corredorVisitado(1), "Corredor 1 deve ser visitado para o item 1.");
        assertEquals(2, solucao.quantidadeCorredores());
        assertTrue(solucao.viavel(), "A solução deve ser viável após completar a cobertura.");
    }

    @Test
    void removerRedundantesEliminaCorredorDesnecessario() {
        // Pedido 0 precisa apenas do item 0 (2 un)
        List<Map<Integer, Integer>> orders = List.of(
                Map.of(0, 2)
        );
        // Corredor 0 tem: item 0 (5 un)
        // Corredor 1 tem: item 0 (3 un)
        List<Map<Integer, Integer>> aisles = List.of(
                Map.of(0, 5),
                Map.of(0, 3)
        );

        Instancia instancia = Instancia.criar(orders, aisles, 1, 0, 10);
        Solucao solucao = new Solucao(instancia);
        solucao.adicionarPedido(0);

        // Adiciona ambos os corredores
        solucao.adicionarCorredor(0);
        solucao.adicionarCorredor(1);
        assertEquals(2, solucao.quantidadeCorredores());

        CoberturaDeCorredores cobertura = new CoberturaDeCorredores();
        cobertura.removerRedundantes(solucao);

        // Um dos corredores deve ter sido removido, pois o outro já supre a demanda de 2
        assertEquals(1, solucao.quantidadeCorredores(), "Deveria restar apenas 1 corredor.");
        assertTrue(solucao.viavel(), "A solução deve continuar viável.");
    }

    @Test
    void pontuarCorredorCalculaEstoqueUtilCorretamente() {
        List<Map<Integer, Integer>> orders = List.of(
                Map.of(0, 5, 1, 2)
        );
        List<Map<Integer, Integer>> aisles = List.of(
                Map.of(0, 10, 1, 1),
                Map.of(1, 5)
        );

        Instancia instancia = Instancia.criar(orders, aisles, 2, 0, 20);
        Solucao solucao = new Solucao(instancia);
        solucao.adicionarPedido(0);

        CoberturaDeCorredores cobertura = new CoberturaDeCorredores();
        // Corredor 0: item 0 tem deficit 5 (corredor tem 10 -> util 5), item 1 tem deficit 2 (corredor tem 1 -> util 1) = pontuação 6
        int pontuacao0 = cobertura.pontuarCorredor(0, solucao);
        assertEquals(6, pontuacao0);

        // Corredor 1: item 1 tem deficit 2 (corredor tem 5 -> util 2) = pontuação 2
        int pontuacao1 = cobertura.pontuarCorredor(1, solucao);
        assertEquals(2, pontuacao1);
    }
}
