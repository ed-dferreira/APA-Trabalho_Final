package org.sbpo2025.challenge.core;

import org.apache.commons.lang3.time.StopWatch;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * Utilitário para experimentação e calibração sistemática dos parâmetros
 * da solução sobre um subconjunto representativo do Dataset A.
 */
public class CalibradorDeParametros {

    private record InstanciaDados(
            String nome,
            Instancia instancia,
            List<Map<Integer, Integer>> orders,
            List<Map<Integer, Integer>> aisles,
            int nItems,
            int waveSizeLB,
            int waveSizeUB) {}

    public static void main(String[] args) throws Exception {
        String[] caminhos = {
            "APA-Trabalho_Final/datasets/a/instance_0001.txt",
            "APA-Trabalho_Final/datasets/a/instance_0005.txt",
            "APA-Trabalho_Final/datasets/a/instance_0010.txt"
        };

        List<InstanciaDados> subconjunto = new ArrayList<>();
        for (String c : caminhos) {
            subconjunto.add(carregar(c));
        }

        System.out.println("=== CALIBRAÇÃO DE PARÂMETROS - SUBCONJUNTO DATASET A ===");
        System.out.println("Subconjunto: instance_0001.txt, instance_0005.txt, instance_0010.txt\n");

        long tempoPorInstanciaMs = 8_000L; // 8 segundos por execução

        // 1. Configuração Inicial (Baseline)
        Configuracao configPadrao = new Configuracao(0.25, 10, 300, 1000);
        double scorePadrao = avaliar(subconjunto, configPadrao, tempoPorInstanciaMs);
        System.out.printf(Locale.ROOT, "Configuração Inicial (Baseline): RCL=%.2f, TABU=%d, LAHC=%d, SEM_MELHORA=%d -> Score Médio: %.4f%n%n",
                configPadrao.tamanhoRcl, configPadrao.tenureTabu, configPadrao.historicoLahc, configPadrao.iteracoesSemMelhora, scorePadrao);

        // 2. Variação de TAMANHO_RCL
        System.out.println("--- Rodada 1: Variação de TAMANHO_RCL ---");
        double[] rcls = {0.10, 0.15, 0.20, 0.25};
        double melhorRcl = configPadrao.tamanhoRcl;
        double melhorScoreRcl = scorePadrao;
        for (double rcl : rcls) {
            Configuracao cfg = new Configuracao(rcl, configPadrao.tenureTabu, configPadrao.historicoLahc, configPadrao.iteracoesSemMelhora);
            double sc = avaliar(subconjunto, cfg, tempoPorInstanciaMs);
            System.out.printf(Locale.ROOT, "  TAMANHO_RCL = %.2f -> Score Médio: %.4f (%+.2f%%)%n",
                    rcl, sc, ((sc - scorePadrao) / scorePadrao) * 100);
            if (sc > melhorScoreRcl) {
                melhorScoreRcl = sc;
                melhorRcl = rcl;
            }
        }
        System.out.printf(Locale.ROOT, "Melhor TAMANHO_RCL: %.2f%n%n", melhorRcl);

        // 3. Variação de TENURE_TABU
        System.out.println("--- Rodada 2: Variação de TENURE_TABU ---");
        int[] tabus = {7, 10, 15};
        int melhorTabu = configPadrao.tenureTabu;
        double melhorScoreTabu = melhorScoreRcl;
        for (int tabu : tabus) {
            Configuracao cfg = new Configuracao(melhorRcl, tabu, configPadrao.historicoLahc, configPadrao.iteracoesSemMelhora);
            double sc = avaliar(subconjunto, cfg, tempoPorInstanciaMs);
            System.out.printf(Locale.ROOT, "  TENURE_TABU = %d -> Score Médio: %.4f (%+.2f%%)%n",
                    tabu, sc, ((sc - scorePadrao) / scorePadrao) * 100);
            if (sc > melhorScoreTabu) {
                melhorScoreTabu = sc;
                melhorTabu = tabu;
            }
        }
        System.out.printf(Locale.ROOT, "Melhor TENURE_TABU: %d%n%n", melhorTabu);

        // 4. Variação de HISTORICO_LAHC
        System.out.println("--- Rodada 3: Variação de HISTORICO_LAHC ---");
        int[] lahcs = {100, 300, 500};
        int melhorLahc = configPadrao.historicoLahc;
        double melhorScoreLahc = melhorScoreTabu;
        for (int lahc : lahcs) {
            Configuracao cfg = new Configuracao(melhorRcl, melhorTabu, lahc, configPadrao.iteracoesSemMelhora);
            double sc = avaliar(subconjunto, cfg, tempoPorInstanciaMs);
            System.out.printf(Locale.ROOT, "  HISTORICO_LAHC = %d -> Score Médio: %.4f (%+.2f%%)%n",
                    lahc, sc, ((sc - scorePadrao) / scorePadrao) * 100);
            if (sc > melhorScoreLahc) {
                melhorScoreLahc = sc;
                melhorLahc = lahc;
            }
        }
        System.out.printf(Locale.ROOT, "Melhor HISTORICO_LAHC: %d%n%n", melhorLahc);

        // 5. Variação de ITERACOES_SEM_MELHORA
        System.out.println("--- Rodada 4: Variação de ITERACOES_SEM_MELHORA ---");
        int[] semMelhoras = {500, 1000, 1500};
        int melhorSemMelhora = configPadrao.iteracoesSemMelhora;
        double melhorScoreFinal = melhorScoreLahc;
        for (int sm : semMelhoras) {
            Configuracao cfg = new Configuracao(melhorRcl, melhorTabu, melhorLahc, sm);
            double sc = avaliar(subconjunto, cfg, tempoPorInstanciaMs);
            System.out.printf(Locale.ROOT, "  ITERACOES_SEM_MELHORA = %d -> Score Médio: %.4f (%+.2f%%)%n",
                    sm, sc, ((sc - scorePadrao) / scorePadrao) * 100);
            if (sc > melhorScoreFinal) {
                melhorScoreFinal = sc;
                melhorSemMelhora = sm;
            }
        }
        System.out.printf(Locale.ROOT, "Melhor ITERACOES_SEM_MELHORA: %d%n%n", melhorSemMelhora);

        // Comparação Final
        System.out.println("=== CONFIGURAÇÃO FINAL RECOMENDADA ===");
        System.out.printf(Locale.ROOT, "TAMANHO_RCL:             %.2f (anterior: %.2f)%n", melhorRcl, configPadrao.tamanhoRcl);
        System.out.printf(Locale.ROOT, "TENURE_TABU:             %d (anterior: %d)%n", melhorTabu, configPadrao.tenureTabu);
        System.out.printf(Locale.ROOT, "HISTORICO_LAHC:          %d (anterior: %d)%n", melhorLahc, configPadrao.historicoLahc);
        System.out.printf(Locale.ROOT, "ITERACOES_SEM_MELHORA:   %d (anterior: %d)%n", melhorSemMelhora, configPadrao.iteracoesSemMelhora);
        System.out.printf(Locale.ROOT, "Score Inicial:           %.4f%n", scorePadrao);
        System.out.printf(Locale.ROOT, "Score Final:             %.4f (Ganho: %+.2f%%)%n",
                melhorScoreFinal, ((melhorScoreFinal - scorePadrao) / scorePadrao) * 100);
    }

    private record Configuracao(
            double tamanhoRcl,
            int tenureTabu,
            int historicoLahc,
            int iteracoesSemMelhora) {}

    private static double avaliar(List<InstanciaDados> subconjunto, Configuracao cfg, long tempoLimiteMs) {
        double soma = 0.0;
        for (InstanciaDados id : subconjunto) {
            soma += resolverInstancia(id, cfg, tempoLimiteMs);
        }
        return soma / subconjunto.size();
    }

    private static double resolverInstancia(InstanciaDados id, Configuracao cfg, long tempoLimiteMs) {
        Instancia inst = id.instancia;
        CoberturaDeCorredores cob = new CoberturaDeCorredores();
        SplittableRandom rand = new SplittableRandom(12345L);
        ConstrutorRGRASP construtor = new ConstrutorRGRASP(inst, cob, rand);
        BuscaLocal buscaLocal = new BuscaLocal(inst, cob);

        StopWatch sw = StopWatch.createStarted();
        Solucao melhor = null;
        double melhorObj = 0.0;

        while (sw.getTime() < tempoLimiteMs) {
            Solucao construida = construtor.construir(rand, () -> sw.getTime() < tempoLimiteMs);
            if (construida != null && construida.viavel()) {
                if (construida.objetivo() > melhorObj) {
                    melhorObj = construida.objetivo();
                    melhor = construida.copiar();
                }

                // Busca local
                int iteracoesSemMelhora = 0;
                while (sw.getTime() < tempoLimiteMs && iteracoesSemMelhora < cfg.iteracoesSemMelhora) {
                    BuscaLocal.Movimento melhorMov = null;
                    double melhorNovoObj = melhorObj;

                    // Remoções
                    for (int p = 0; p < inst.numeroDePedidos() && sw.getTime() < tempoLimiteMs; p++) {
                        if (!construida.pedidoSelecionado(p)) continue;
                        BuscaLocal.Movimento m = buscaLocal.avaliarRemover(construida, p);
                        if (m.viavel() && m.novoObjetivo() > melhorNovoObj) {
                            melhorNovoObj = m.novoObjetivo();
                            melhorMov = m;
                            break;
                        }
                    }

                    // Adições
                    if (melhorMov == null) {
                        for (int p = 0; p < inst.numeroDePedidos() && sw.getTime() < tempoLimiteMs; p++) {
                            if (construida.pedidoSelecionado(p)) continue;
                            BuscaLocal.Movimento m = buscaLocal.avaliarAdicionar(construida, p);
                            if (m.viavel() && m.novoObjetivo() > melhorNovoObj) {
                                melhorNovoObj = m.novoObjetivo();
                                melhorMov = m;
                                break;
                            }
                        }
                    }

                    if (melhorMov != null) {
                        buscaLocal.aplicarMovimento(construida, melhorMov);
                        if (construida.objetivo() > melhorObj) {
                            melhorObj = construida.objetivo();
                            melhor = construida.copiar();
                            iteracoesSemMelhora = 0;
                        } else {
                            iteracoesSemMelhora++;
                        }
                    } else {
                        break;
                    }
                }
            }
        }

        return melhor != null ? melhor.objetivo() : 0.0;
    }

    private static InstanciaDados carregar(String caminho) throws IOException {
        try (BufferedReader reader = new BufferedReader(new FileReader(caminho))) {
            String line = reader.readLine();
            String[] firstLine = line.trim().split("\\s+");
            int nOrders = Integer.parseInt(firstLine[0]);
            int nItems = Integer.parseInt(firstLine[1]);
            int nAisles = Integer.parseInt(firstLine[2]);

            List<Map<Integer, Integer>> orders = new ArrayList<>(nOrders);
            for (int i = 0; i < nOrders; i++) {
                line = reader.readLine();
                String[] tokens = line.trim().split("\\s+");
                int itemCount = Integer.parseInt(tokens[0]);
                Map<Integer, Integer> order = new HashMap<>(itemCount);
                for (int j = 0; j < itemCount; j++) {
                    order.put(Integer.parseInt(tokens[1 + 2 * j]), Integer.parseInt(tokens[2 + 2 * j]));
                }
                orders.add(order);
            }

            List<Map<Integer, Integer>> aisles = new ArrayList<>(nAisles);
            for (int i = 0; i < nAisles; i++) {
                line = reader.readLine();
                String[] tokens = line.trim().split("\\s+");
                int itemCount = Integer.parseInt(tokens[0]);
                Map<Integer, Integer> aisle = new HashMap<>(itemCount);
                for (int j = 0; j < itemCount; j++) {
                    aisle.put(Integer.parseInt(tokens[1 + 2 * j]), Integer.parseInt(tokens[2 + 2 * j]));
                }
                aisles.add(aisle);
            }

            line = reader.readLine();
            String[] bounds = line.trim().split("\\s+");
            int waveSizeLB = Integer.parseInt(bounds[0]);
            int waveSizeUB = Integer.parseInt(bounds[1]);

            Instancia instancia = Instancia.criar(orders, aisles, nItems, waveSizeLB, waveSizeUB);
            return new InstanciaDados(caminho, instancia, orders, aisles, nItems, waveSizeLB, waveSizeUB);
        }
    }
}
