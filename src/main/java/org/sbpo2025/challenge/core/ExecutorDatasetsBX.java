package org.sbpo2025.challenge.core;

import org.apache.commons.lang3.time.StopWatch;
import org.sbpo2025.challenge.Challenge;
import org.sbpo2025.challenge.ChallengeSolution;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * Executor dos datasets B e X para validação de generalização (Issue #035).
 */
public class ExecutorDatasetsBX {

    private record DadosArquivo(
            List<Map<Integer, Integer>> orders,
            List<Map<Integer, Integer>> aisles,
            int nItems,
            int waveSizeLB,
            int waveSizeUB) {}

    public static void main(String[] args) throws Exception {
        String baseDir = args.length > 0 ? args[0] : ".";
        File dirTmp = new File(baseDir, "tmp/saidas");
        dirTmp.mkdirs();

        String[] datasets = {"b", "x"};

        System.out.println("=== EXECUÇÃO DOS DATASETS B E X (30 INSTÂNCIAS) ===");
        System.out.println("| Dataset | Instância | Tempo (s) | Objetivo | Viável |");
        System.out.println("| :---: | :--- | ---: | ---: | :---: |");

        int viaveisCount = 0;
        int totalCount = 0;
        Challenge challengeIo = new Challenge();

        for (String ds : datasets) {
            for (int i = 1; i <= 15; i++) {
                String nomeInstancia = String.format(Locale.ROOT, "instance_%04d.txt", i);
                File arquivoEntrada = new File(baseDir, "datasets/" + ds + "/" + nomeInstancia);
                File arquivoSaida = new File(dirTmp, "saida_" + ds + "_" + nomeInstancia);

                if (!arquivoEntrada.exists()) {
                    System.err.println("Arquivo não encontrado: " + arquivoEntrada.getAbsolutePath());
                    continue;
                }

                totalCount++;

                // 1. Ler entrada
                DadosArquivo dados = lerInstancia(arquivoEntrada.getAbsolutePath());

                // 2. Executar SolucionadorDeWave
                StopWatch cronometro = StopWatch.createStarted();
                SolucionadorDeWave solucionador = new SolucionadorDeWave(
                        dados.orders, dados.aisles, dados.nItems, dados.waveSizeLB, dados.waveSizeUB);

                ChallengeSolution solucao = resolverInstanciaComLimite(solucionador, dados, 15_000L);
                cronometro.stop();

                double tempoSegundos = cronometro.getTime() / 1000.0;

                // 3. Escrever saída
                challengeIo.writeOutput(solucao, arquivoSaida.getAbsolutePath());

                // 4. Validar com checker.py oficial
                ResultadoChecker chk = validarComChecker(baseDir, arquivoEntrada, arquivoSaida);

                if (chk.viavel) {
                    viaveisCount++;
                }

                System.out.printf(Locale.ROOT, "| %s | %s | %7.2f | %10.4f | %s |%n",
                        ds.toUpperCase(), nomeInstancia, tempoSegundos, chk.objetivo, chk.viavel ? "Sim" : "NÃO");
            }
        }

        System.out.printf(Locale.ROOT, "%nTotal executado: %d de %d instâncias viáveis.%n", viaveisCount, totalCount);
    }

    private static ChallengeSolution resolverInstanciaComLimite(
            SolucionadorDeWave solucionador, DadosArquivo dados, long tempoMaximoMs) {

        Instancia instancia = Instancia.criar(
                dados.orders, dados.aisles, dados.nItems, dados.waveSizeLB, dados.waveSizeUB);

        CoberturaDeCorredores cobertura = new CoberturaDeCorredores();
        SplittableRandom aleatorio = new SplittableRandom(42L);
        ConstrutorRGRASP construtor = new ConstrutorRGRASP(instancia, cobertura, aleatorio);
        BuscaLocal buscaLocal = new BuscaLocal(instancia, cobertura);

        StopWatch sw = StopWatch.createStarted();
        Solucao melhorSolucao = null;
        double melhorObj = -1.0;

        while (sw.getTime() < tempoMaximoMs) {
            Solucao construida = construtor.construir(aleatorio, () -> sw.getTime() < tempoMaximoMs);
            if (construida != null && construida.viavel()) {
                construida = executarBuscaLocalLimitada(buscaLocal, construida, sw, tempoMaximoMs);
                if (construida.objetivo() > melhorObj) {
                    melhorObj = construida.objetivo();
                    melhorSolucao = construida.copiar();
                }
            }

            if (melhorSolucao != null) {
                break;
            }
        }

        if (melhorSolucao == null) {
            return solucionador.resolver(StopWatch.createStarted());
        }

        return solucionador.paraChallengeSolution(melhorSolucao);
    }

    private static Solucao executarBuscaLocalLimitada(
            BuscaLocal buscaLocal, Solucao solucao, StopWatch sw, long tempoMaximoMs) {
        Instancia instancia = solucao.instancia();
        Solucao melhor = solucao.copiar();
        double melhorObjetivo = melhor.objetivo();

        for (int iter = 0; iter < 100 && sw.getTime() < tempoMaximoMs; iter++) {
            BuscaLocal.Movimento melhorMovimento = null;
            double melhorNovoObjetivo = melhorObjetivo;

            for (int p = 0; p < instancia.numeroDePedidos() && sw.getTime() < tempoMaximoMs; p++) {
                if (!solucao.pedidoSelecionado(p)) continue;
                BuscaLocal.Movimento m = buscaLocal.avaliarRemover(solucao, p);
                if (m.viavel() && m.novoObjetivo() > melhorNovoObjetivo) {
                    melhorNovoObjetivo = m.novoObjetivo();
                    melhorMovimento = m;
                    break;
                }
            }

            if (melhorMovimento == null) {
                for (int p = 0; p < instancia.numeroDePedidos() && sw.getTime() < tempoMaximoMs; p++) {
                    if (solucao.pedidoSelecionado(p)) continue;
                    BuscaLocal.Movimento m = buscaLocal.avaliarAdicionar(solucao, p);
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

    private record ResultadoChecker(boolean viavel, double objetivo) {}

    private static ResultadoChecker validarComChecker(String baseDir, File entrada, File saida) {
        try {
            ProcessBuilder pb = new ProcessBuilder(
                    "python",
                    new File(baseDir, "checker.py").getAbsolutePath(),
                    entrada.getAbsolutePath(),
                    saida.getAbsolutePath());
            pb.redirectErrorStream(true);
            Process proc = pb.start();

            boolean viavel = false;
            double objetivo = 0.0;

            try (BufferedReader reader = new BufferedReader(new InputStreamReader(proc.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.contains("Is solution feasible: True")) {
                        viavel = true;
                    }
                    if (line.contains("Objective function value:")) {
                        String[] parts = line.split(":");
                        if (parts.length > 1) {
                            objetivo = Double.parseDouble(parts[1].trim());
                        }
                    }
                }
            }
            proc.waitFor();
            return new ResultadoChecker(viavel, objetivo);
        } catch (Exception e) {
            return new ResultadoChecker(false, 0.0);
        }
    }
}
