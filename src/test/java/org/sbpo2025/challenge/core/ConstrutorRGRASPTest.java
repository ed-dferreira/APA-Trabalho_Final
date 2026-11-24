package org.sbpo2025.challenge.core;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.*;

class ConstrutorRGRASPTest {

    @Test
    void construirGeraSolucaoViavel() {
        List<Map<Integer, Integer>> orders = List.of(
                Map.of(0, 2, 1, 1),
                Map.of(1, 2)
        );
        List<Map<Integer, Integer>> aisles = List.of(
                Map.of(0, 5, 1, 5)
        );

        Instancia instancia = Instancia.criar(orders, aisles, 2, 2, 10);
        CoberturaDeCorredores cobertura = new CoberturaDeCorredores();
        ConstrutorRGRASP construtor = new ConstrutorRGRASP(instancia, cobertura, new SplittableRandom(42L));

        Solucao solucao = construtor.construir();

        assertNotNull(solucao);
        assertTrue(solucao.viavel(), "A solução construída pelo R-GRASP deve ser viável.");
        assertTrue(solucao.totalUnidades() >= instancia.lb(), "Total deve atingir LB.");
        assertTrue(solucao.totalUnidades() <= instancia.ub(), "Total não pode exceder UB.");
    }

    @Test
    void atualizacaoReativaAdaptaPesosConformeDesempenho() {
        List<Map<Integer, Integer>> orders = List.of(Map.of(0, 1));
        List<Map<Integer, Integer>> aisles = List.of(Map.of(0, 2));
        Instancia instancia = Instancia.criar(orders, aisles, 1, 1, 5);

        ConstrutorRGRASP construtor = new ConstrutorRGRASP(instancia);

        // Registra pontuação muito alta para a estratégia de sinergia
        for (int i = 0; i < 20; i++) {
            construtor.registrarResultado(ConstrutorRGRASP.Estrategia.SINERGIA, 100.0);
            construtor.registrarResultado(ConstrutorRGRASP.Estrategia.GANHO_DE_UNIDADES, 1.0);
        }
        construtor.atualizarPesos();

        assertTrue(
                construtor.probabilidade(ConstrutorRGRASP.Estrategia.SINERGIA) >
                construtor.probabilidade(ConstrutorRGRASP.Estrategia.GANHO_DE_UNIDADES),
                "A estratégia com maior média deve ter maior probabilidade."
        );
    }
}
