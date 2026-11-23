package org.sbpo2025.challenge.core;

import org.apache.commons.lang3.time.StopWatch;
import org.junit.jupiter.api.Test;
import org.sbpo2025.challenge.ChallengeSolution;
import org.sbpo2025.challenge.ChallengeSolver;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class BuscaLocalTest {

    /** Monta uma instância pequena (2 pedidos, 2 corredores, 3 itens). */
    private Instancia criaInstanciaPequena() {
        // Pedidos: lista de mapas (item → quantidade)
        List<Map<Integer, Integer>> orders = List.of(
                Map.of(0, 2, 1, 1),   // pedido 0
                Map.of(1, 3, 2, 2)    // pedido 1
        );

        // Corredores: lista de mapas (item → quantidade)
        List<Map<Integer, Integer>> aisles = List.of(
                Map.of(0, 5, 1, 5),   // corredor 0
                Map.of(1, 4, 2, 6)    // corredor 1
        );

        int nItems = 3;
        int lb = 4;   // limite inferior da wave
        int ub = 12;  // limite superior da wave

        return Instancia.criar(orders, aisles, nItems, lb, ub);
    }

    @Test
    void buscaCombinadaNuncaPioraAConstrucaoPura() {
        Instancia instancia = criaInstanciaPequena();

        // Solução inicial vazia (pode ser trocada por heurística inicial)
        Solucao solInicial = new Solucao(instancia);

        // ---------- Busca Tabu + LAHC ----------
        BuscaLocal busca = new BuscaLocal(instancia);
        // 5 000 iterações ≈ 50 ms (tempo suficiente para pequenas instâncias)
        Solucao solLAHC = busca.executarLAHC(solInicial, 5000);

        // ---------- Solução “construção pura” (greedy) ----------
        StopWatch sw = new StopWatch();
        sw.start();
        // Usa os mesmos dados que criamos acima (orders/aisles)
        ChallengeSolver solver = new ChallengeSolver(
                List.of(
                        Map.of(0, 2, 1, 1),
                        Map.of(1, 3, 2, 2)
                ),
                List.of(
                        Map.of(0, 5, 1, 5),
                        Map.of(1, 4, 2, 6)
                ),
                3,               // nItems
                instancia.lb(),
                instancia.ub()
        );
        ChallengeSolution solPura = solver.solve(sw);
        sw.stop();

        // Converte a solução “pura” para o objeto interno Solucao
        Solucao solPuraInterna = new Solucao(instancia);
        for (int p : solPura.orders()) {
            solPuraInterna.adicionarPedido(p);
        }
        for (int a : solPura.aisles()) {
            solPuraInterna.adicionarCorredor(a);
        }

        // -------------------------------------------------
        // Verifica o critério da issue: a solução LAHC nunca tem objetivo menor.
        assertTrue(
                solLAHC.objetivo() >= solPuraInterna.objetivo(),
                "Objetivo LAHC (" + solLAHC.objetivo() + ") não pode ser menor que o da construção pura (" +
                solPuraInterna.objetivo() + ")"
        );
    }
}
