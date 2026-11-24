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
        Solucao solLAHC = busca.executarLAHC(solInicial, 200);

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
        System.setProperty("tempo.limite.ms", "300");
        System.setProperty("margem.seguranca.ms", "50");
        ChallengeSolution solPura;
        try {
            solPura = solver.solve(sw);
        } finally {
            System.clearProperty("tempo.limite.ms");
            System.clearProperty("margem.seguranca.ms");
        }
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

    @Test
    void perturbacaoMantemSolucaoViavelEPreservaMelhorGlobal() {
        Instancia instancia = criaInstanciaPequena();
        BuscaLocal busca = new BuscaLocal(instancia);

        // Cria uma solução viável inicial
        Solucao sol = new Solucao(instancia);
        sol.adicionarPedido(0);
        sol.adicionarPedido(1);
        busca.cobertura().completar(sol);
        busca.cobertura().removerRedundantes(sol);

        assertTrue(sol.viavel(), "A solução base deve ser viável.");

        Solucao melhorGlobal = sol.copiar();
        double objetivoAntes = melhorGlobal.objetivo();

        // Aplica perturbação
        Solucao perturbada = sol.copiar();
        busca.perturbar(perturbada, melhorGlobal);

        // Critério 1: Perturbação mantém a solução viável
        assertTrue(perturbada.viavel(), "A solução perturbada deve ser viável.");

        // Critério 2: Melhor global é preservado durante a perturbação
        assertEquals(objetivoAntes, melhorGlobal.objetivo(), 1e-9, "O objetivo do melhor global deve ser preservado.");
        assertEquals(sol.totalUnidades(), melhorGlobal.totalUnidades(), "As unidades do melhor global devem ser preservadas.");
        for (int p = 0; p < instancia.numeroDePedidos(); p++) {
            assertEquals(sol.pedidoSelecionado(p), melhorGlobal.pedidoSelecionado(p), "Os pedidos do melhor global devem ser preservados.");
        }
    }

    @Test
    void contadorReiniciaAposMelhoria() {
        Instancia instancia = criaInstanciaPequena();
        BuscaLocal busca = new BuscaLocal(instancia);

        assertEquals(0, busca.getIteracoesSemMelhora());

        // Registra uma melhoria inicial para definir a baseline
        busca.atualizarMelhorGlobal(10.0);
        assertEquals(0, busca.getIteracoesSemMelhora());
        assertEquals(10.0, busca.getMelhorObjetivoGlobal());

        // Simula iterações sem melhora: avança iteração sem superar o melhor atual (10.0)
        // Para isso, chamamos atualizarMelhorGlobal com um valor menor (não melhora)
        // e incrementamos o contador manualmente via avancarIteracao.
        busca.avancarIteracao(); // itera 1
        // Como não há método público para incrementar iteracoesSemMelhora diretamente,
        // usamos buscarCombinada com uma solução ruim para gerar iterações sem melhora;
        // mas aqui testamos apenas o comportamento do atualizarMelhorGlobal.

        // Tentativa com valor menor não atualiza e não zera o contador
        boolean naoMelhorou = busca.atualizarMelhorGlobal(8.0);
        assertFalse(naoMelhorou);
        assertEquals(10.0, busca.getMelhorObjetivoGlobal());

        // Nova melhoria atualiza o objetivo e zera o contador de sem-melhora
        boolean melhorou = busca.atualizarMelhorGlobal(15.0);
        assertTrue(melhorou);
        assertEquals(0, busca.getIteracoesSemMelhora());
        assertEquals(15.0, busca.getMelhorObjetivoGlobal());

        // Nova tentativa com valor menor não atualiza
        boolean naoMelhorou2 = busca.atualizarMelhorGlobal(12.0);
        assertFalse(naoMelhorou2);
        assertEquals(15.0, busca.getMelhorObjetivoGlobal());
    }
}
