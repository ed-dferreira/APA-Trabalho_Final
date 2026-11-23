package org.sbpo2025.challenge.core;

import org.apache.commons.lang3.time.StopWatch;
import org.sbpo2025.challenge.ChallengeSolution;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryUsage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * Utilitário de profiling para medir o tempo gasto em cada fase do algoritmo
 * e o consumo de memória sob diferentes tamanhos de instâncias.
 */
public class ProfilerFases {

    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("Uso: java -Xmx16g org.sbpo2025.challenge.core.ProfilerFases <caminho_instancia> [iteracoes]");
            System.exit(1);
        }

        String caminho = args[0];
        int maxIteracoes = args.length > 1 ? Integer.parseInt(args[1]) : 5;

        System.out.printf(Locale.ROOT, "=== Profiling de Fases: %s ===%n", caminho);

        // 1. Carga da instância do arquivo
        long tInicio = System.nanoTime();
        DadosArquivo dados = lerInstancia(caminho);
        long tLeitura = System.nanoTime() - tInicio;

        // 2. Criação da representação esparsa da Instancia
        tInicio = System.nanoTime();
        Instancia instancia = Instancia.criar(
                dados.orders, dados.aisles, dados.nItems, dados.waveSizeLB, dados.waveSizeUB);
        long tInstancia = System.nanoTime() - tInicio;

        CoberturaDeCorredores cobertura = new CoberturaDeCorredores();
        SplittableRandom aleatorio = new SplittableRandom(42L);
        ConstrutorRGRASP construtor = new ConstrutorRGRASP(instancia, cobertura, aleatorio);
        BuscaLocal buscaLocal = new BuscaLocal(instancia, cobertura);

        long tempoConstrucaoTotal = 0;
        long tempoBuscaLocalTotal = 0;
        long tempoConversaoTotal = 0;
        long iteracoesConcluidas = 0;

        Solucao melhorSolucao = null;
        StopWatch cronometro = StopWatch.createStarted();

        for (int i = 0; i < maxIteracoes; i++) {
            // Fase de Construção R-GRASP
            long tInicioConstrucao = System.nanoTime();
            Solucao construida = construtor.construir(aleatorio, () -> true);
            long duracaoConstrucao = System.nanoTime() - tInicioConstrucao;
            tempoConstrucaoTotal += duracaoConstrucao;

            if (construida != null && construida.viavel()) {
                if (melhorSolucao == null || construida.objetivo() > melhorSolucao.objetivo()) {
                    melhorSolucao = construida.copiar();
                }

                // Fase de Busca Local (1 rodada)
                long tInicioBusca = System.nanoTime();
                construida = executarBuscaLocalLimitada(buscaLocal, construida, cronometro, 50);
                long duracaoBusca = System.nanoTime() - tInicioBusca;
                tempoBuscaLocalTotal += duracaoBusca;

                if (construida.objetivo() > melhorSolucao.objetivo()) {
                    melhorSolucao = construida.copiar();
                }
            }
            iteracoesConcluidas++;
        }

        // Fase de Conversão
        SolucionadorDeWave solucionador = new SolucionadorDeWave(
                dados.orders, dados.aisles, dados.nItems, dados.waveSizeLB, dados.waveSizeUB);
        tInicio = System.nanoTime();
        ChallengeSolution solucaoFinal = melhorSolucao != null ? solucionador.paraChallengeSolution(melhorSolucao) : null;
        long tConversao = System.nanoTime() - tInicio;
        tempoConversaoTotal += tConversao;

        // Memória
        System.gc();
        MemoryMXBean memBean = ManagementFactory.getMemoryMXBean();
        MemoryUsage heapUsage = memBean.getHeapMemoryUsage();
        double heapUsadaMB = (double) heapUsage.getUsed() / (1024 * 1024);
        double heapCommittedMB = (double) heapUsage.getCommitted() / (1024 * 1024);
        double heapMaxMB = (double) heapUsage.getMax() / (1024 * 1024);

        long tempoTotalNano = tLeitura + tInstancia + tempoConstrucaoTotal + tempoBuscaLocalTotal + tempoConversaoTotal;
        double tempoTotalMs = tempoTotalNano / 1_000_000.0;

        double pctLeitura = 100.0 * tLeitura / tempoTotalNano;
        double pctInstancia = 100.0 * tInstancia / tempoTotalNano;
        double pctConstrucao = 100.0 * tempoConstrucaoTotal / tempoTotalNano;
        double pctBusca = 100.0 * tempoBuscaLocalTotal / tempoTotalNano;
        double pctConversao = 100.0 * tempoConversaoTotal / tempoTotalNano;

        System.out.println("\n--- RELATÓRIO DE TEMPO POR FASE ---");
        System.out.printf(Locale.ROOT, "1. Leitura do arquivo:       %8.2f ms (%5.2f%%)%n", tLeitura / 1e6, pctLeitura);
        System.out.printf(Locale.ROOT, "2. Criação da Instância:     %8.2f ms (%5.2f%%)%n", tInstancia / 1e6, pctInstancia);
        System.out.printf(Locale.ROOT, "3. Construção R-GRASP:       %8.2f ms (%5.2f%%)%n", tempoConstrucaoTotal / 1e6, pctConstrucao);
        System.out.printf(Locale.ROOT, "4. Busca Local (vizinhança): %8.2f ms (%5.2f%%)%n", tempoBuscaLocalTotal / 1e6, pctBusca);
        System.out.printf(Locale.ROOT, "5. Conversão final:          %8.2f ms (%5.2f%%)%n", tempoConversaoTotal / 1e6, pctConversao);
        System.out.printf(Locale.ROOT, "Tempo total medido:          %8.2f ms%n", tempoTotalMs);

        System.out.println("\n--- CONSUMO DE MEMÓRIA (JVM) ---");
        System.out.printf(Locale.ROOT, "Heap Usada:     %8.2f MB%n", heapUsadaMB);
        System.out.printf(Locale.ROOT, "Heap Alocada:   %8.2f MB%n", heapCommittedMB);
        System.out.printf(Locale.ROOT, "Heap Máxima:    %8.2f MB (-Xmx)%n", heapMaxMB);

        System.out.println("\n--- MÉTRICAS DA SOLUÇÃO ---");
        if (solucaoFinal != null) {
            System.out.printf(Locale.ROOT, "Pedidos selecionados: %d%n", solucaoFinal.orders().size());
            System.out.printf(Locale.ROOT, "Corredores visitados: %d%n", solucaoFinal.aisles().size());
            System.out.printf(Locale.ROOT, "Objetivo alcançado:   %.4f%n", melhorSolucao.objetivo());
        } else {
            System.out.println("Nenhuma solução viável encontrada.");
        }
    }

    private static Solucao executarBuscaLocalLimitada(
            BuscaLocal buscaLocal, Solucao solucao, StopWatch cronometro, int maxPassos) {
        Instancia instancia = solucao.instancia();
        Solucao melhor = solucao.copiar();
        double melhorObjetivo = melhor.objetivo();

        for (int passo = 0; passo < maxPassos; passo++) {
            BuscaLocal.Movimento melhorMovimento = null;
            double melhorNovoObjetivo = melhorObjetivo;

            // Remoção
            for (int pedido = 0; pedido < instancia.numeroDePedidos(); pedido++) {
                if (!solucao.pedidoSelecionado(pedido)) continue;
                BuscaLocal.Movimento m = buscaLocal.avaliarRemover(solucao, pedido);
                if (m.viavel() && m.novoObjetivo() > melhorNovoObjetivo) {
                    melhorNovoObjetivo = m.novoObjetivo();
                    melhorMovimento = m;
                    break; // first improvement para profiling
                }
            }

            // Adição
            if (melhorMovimento == null) {
                for (int pedido = 0; pedido < instancia.numeroDePedidos(); pedido++) {
                    if (solucao.pedidoSelecionado(pedido)) continue;
                    BuscaLocal.Movimento m = buscaLocal.avaliarAdicionar(solucao, pedido);
                    if (m.viavel() && m.novoObjetivo() > melhorNovoObjetivo) {
                        melhorNovoObjetivo = m.novoObjetivo();
                        melhorMovimento = m;
                        break;
                    }
                }
            }

            if (melhorMovimento != null) {
                buscaLocal.aplicarMovimento(solucao, melhorMovimento);
                if (solucao.objetivo() > melhorObjetivo) {
                    melhorObjetivo = solucao.objetivo();
                    melhor = solucao.copiar();
                }
            } else {
                break;
            }
        }
        return melhor;
    }

    private static DadosArquivo lerInstancia(String caminho) throws IOException {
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

            return new DadosArquivo(orders, aisles, nItems, waveSizeLB, waveSizeUB);
        }
    }

    private record DadosArquivo(
            List<Map<Integer, Integer>> orders,
            List<Map<Integer, Integer>> aisles,
            int nItems,
            int waveSizeLB,
            int waveSizeUB) {
    }
}
