package org.sbpo2025.challenge.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import org.apache.commons.lang3.time.StopWatch;
import org.sbpo2025.challenge.ChallengeSolution;

/**
 * Fachada do solver: orquestra a construção, a busca local e a conversão da
 * melhor solução para o formato do framework.
 *
 * <p>Esta é a única porta de entrada do pacote {@code core} no framework. O
 * {@code ChallengeSolver} não deve conter lógica de solução: apenas instancia
 * esta classe e delega a execução.
 *
 * <p><b>Integração — diff exato em {@code ChallengeSolver.solve}:</b>
 * <pre>{@code
 * -        // Implement your solution here
 * -        return null;
 * +        return new org.sbpo2025.challenge.core.SolucionadorDeWave(orders, aisles, nItems, waveSizeLB, waveSizeUB).resolver(stopWatch);
 * }</pre>
 * O nome totalmente qualificado evita alterar os imports de
 * {@code ChallengeSolver}. Nenhuma outra mudança fora de {@code core/} é
 * necessária.
 */
public class SolucionadorDeWave {

    private final List<Map<Integer, Integer>> orders;
    private final List<Map<Integer, Integer>> aisles;
    private final int nItems;
    private final int waveSizeLB;
    private final int waveSizeUB;
    private Solucao melhorSolucao;

    /**
     * Cria a fachada com os dados da instância recebidos do framework.
     *
     * <p>As listas são mantidas por referência; o framework não as modifica
     * durante a execução.
     *
     * @param orders     pedidos do backlog; o índice na lista é o identificador
     *                   do pedido e o mapa interno associa item a quantidade
     * @param aisles     corredores; o índice na lista é o identificador do
     *                   corredor e o mapa interno associa item a quantidade
     * @param nItems     tamanho do universo de itens
     * @param waveSizeLB limite inferior do tamanho da wave, em unidades
     * @param waveSizeUB limite superior do tamanho da wave, em unidades
     */
    public SolucionadorDeWave(
            List<Map<Integer, Integer>> orders,
            List<Map<Integer, Integer>> aisles,
            int nItems,
            int waveSizeLB,
            int waveSizeUB) {
        this.orders = orders;
        this.aisles = aisles;
        this.nItems = nItems;
        this.waveSizeLB = waveSizeLB;
        this.waveSizeUB = waveSizeUB;
    }

    /**
     * Converte a melhor solução já registrada para o formato do framework.
     *
     * @return solução pronta para {@code Challenge.writeOutput}
     * @throws IllegalStateException se nenhuma solução tiver sido registrada
     */
    public ChallengeSolution paraChallengeSolution() {
        Solucao copia = melhorSolucao();
        if (copia == null) {
            throw new IllegalStateException("Nenhuma solução disponível para conversão.");
        }
        return paraChallengeSolution(copia);
    }

    /**
     * Converte uma solução interna para o formato do framework.
     *
     * <p>Os conjuntos usam {@link TreeSet} para ordem crescente e estável, sem
     * duplicatas. Somente pedidos e corredores marcados são incluídos. O
     * contrato de {@link ChallengeSolution} não é alterado.
     *
     * @param solucao solução interna a converter
     * @return solução pronta para {@code Challenge.writeOutput}
     * @throws IllegalArgumentException se a solução for nula
     */
    public ChallengeSolution paraChallengeSolution(Solucao solucao) {
        if (solucao == null) {
            throw new IllegalArgumentException("A solução não pode ser nula.");
        }

        Instancia instancia = solucao.instancia();
        Set<Integer> pedidosSelecionados = new TreeSet<>();
        for (int pedido = 0; pedido < instancia.numeroDePedidos(); pedido++) {
            if (solucao.pedidoSelecionado(pedido)) {
                pedidosSelecionados.add(pedido);
            }
        }

        Set<Integer> corredoresVisitados = new TreeSet<>();
        for (int corredor = 0; corredor < instancia.numeroDeCorredores(); corredor++) {
            if (solucao.corredorVisitado(corredor)) {
                corredoresVisitados.add(corredor);
            }
        }

        return new ChallengeSolution(pedidosSelecionados, corredoresVisitados);
    }

    /**
     * Registra uma cópia da melhor solução para conversão posterior de forma thread-safe.
     *
     * @param solucao melhor solução encontrada, ou {@code null} para limpar
     */
    synchronized void registrarMelhorSolucao(Solucao solucao) {
        if (solucao == null || !solucao.viavel()) {
            return;
        }
        if (this.melhorSolucao == null || solucao.objetivo() > this.melhorSolucao.objetivo()) {
            this.melhorSolucao = solucao.copiar();
        }
    }

    /**
     * Retorna uma cópia da melhor solução interna registrada até o momento.
     *
     * @return cópia da melhor solução, ou {@code null} se nenhuma foi registrada
     */
    public synchronized Solucao melhorSolucao() {
        return melhorSolucao == null ? null : melhorSolucao.copiar();
    }

    /**
     * Resolve a instância e devolve a wave no formato do framework,
     * respeitando o limite de tempo global com margem de segurança.
     *
     * @param cronometro cronômetro iniciado pelo framework, usado para
     *                   controlar o tempo restante
     * @return melhor solução viável encontrada, ou {@code null} se nenhuma for viável
     */
    public ChallengeSolution resolver(StopWatch cronometro) {
        long tempoDecorrido = (cronometro != null && cronometro.isStarted())
                ? cronometro.getTime(TimeUnit.MILLISECONDS)
                : 0L;
        long tempoLimite = Long.getLong("tempo.limite.ms", Parametros.TEMPO_LIMITE_MS);
        long margemSeguranca = Long.getLong("margem.seguranca.ms", Parametros.MARGEM_SEGURANCA_MS);
        long tempoDisponivel = Math.max(
                0L,
                (tempoLimite - margemSeguranca) - tempoDecorrido);
        return resolver(cronometro, tempoDisponivel);
    }

    /**
     * Resolve a instância com um orçamento de tempo explícito em milissegundos.
     *
     * <p>Orquestra pré-processamento, construção R-GRASP, busca local (LAHC)
     * e fallback determinístico. Casos extremos tratados:
     * <ul>
     *   <li>Pedidos impossíveis (vazios, acima de UB, item sem oferta
     *       suficiente) são identificados no pré-processamento;</li>
     *   <li>Se LB for inalcançável com os pedidos viáveis, retorna
     *       {@code null} (ou wave vazia com um corredor quando LB = 0);</li>
     *   <li>Se LB = 0 e nenhuma construção produzir resultado, devolve uma
     *       wave vazia com um corredor (solução trivial viável);</li>
     *   <li>Se o R-GRASP não produzir solução viável, um fallback guloso
     *       determinístico é tentado;</li>
     *   <li>Garante pelo menos uma construção mesmo com orçamento nulo;</li>
     *   <li>Nunca retorna solução inviável.</li>
     * </ul>
     *
     * @param cronometro    cronômetro para controle de tempo (pode ser {@code null})
     * @param tempoLimiteMs tempo máximo disponível para esta execução, em ms
     * @return melhor solução viável encontrada, ou {@code null} se nenhuma for viável
     */
    public ChallengeSolution resolver(StopWatch cronometro, long tempoLimiteMs) {
        this.melhorSolucao = null;

        // 1. Criar a Instancia uma única vez
        Instancia instancia = Instancia.criar(orders, aisles, nItems, waveSizeLB, waveSizeUB);

        // 2. Pré-processamento: pedidos individualmente impossíveis
        boolean[] pedidosImpossiveis = identificarPedidosImpossiveis(instancia);

        if (!lbAlcancavel(instancia, pedidosImpossiveis)) {
            // LB = 0 permite wave vazia; caso contrário não existe solução viável
            if (waveSizeLB == 0 && instancia.numeroDeCorredores() > 0) {
                return construirSolucaoVaziaComCorredor();
            }
            return null;
        }

        if (waveSizeLB == 0 && instancia.numeroDeCorredores() > 0
                && !existePedidoPossivel(pedidosImpossiveis)) {
            return construirSolucaoVaziaComCorredor();
        }

        // Prepara o cronômetro para contagem de tempo
        StopWatch relogio;
        if (cronometro == null || cronometro.isStopped()) {
            relogio = StopWatch.createStarted();
        } else {
            relogio = cronometro;
            if (relogio.isSuspended()) {
                relogio.resume();
            }
        }

        long inicioMs = relogio.getTime(TimeUnit.MILLISECONDS);
        long deadlineMs = inicioMs + Math.max(0L, tempoLimiteMs);

        int numThreads = Parametros.QUANTIDADE_THREADS;
        SplittableRandom aleatorioBase = new SplittableRandom();

        // 3. Execução das iterações R-GRASP + Busca Local (sequencial ou paralela)
        if (numThreads <= 1) {
            executarWorker(instancia, aleatorioBase, relogio, deadlineMs, true);
        } else {
            ExecutorService executor = Executors.newFixedThreadPool(numThreads, new WaveThreadFactory());
            List<Future<?>> tarefas = new ArrayList<>(numThreads);
            for (int t = 0; t < numThreads; t++) {
                final int threadId = t;
                SplittableRandom workerRandom = aleatorioBase.split();
                tarefas.add(executor.submit(() -> {
                    executarWorker(instancia, workerRandom, relogio, deadlineMs, threadId == 0);
                }));
            }
            executor.shutdown();
            try {
                long tempoRestante = Math.max(100L, deadlineMs - relogio.getTime(TimeUnit.MILLISECONDS));
                if (!executor.awaitTermination(tempoRestante + 500L, TimeUnit.MILLISECONDS)) {
                    executor.shutdownNow();
                    executor.awaitTermination(200L, TimeUnit.MILLISECONDS);
                }
            } catch (InterruptedException e) {
                executor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }

        // 4. Fallback 1: guloso determinístico se o R-GRASP não achou nada viável
        if (melhorSolucao() == null && tempoGlobalDisponivel(relogio, deadlineMs)) {
            CoberturaDeCorredores cobertura = new CoberturaDeCorredores(
                    instancia.numeroDePedidos() >= Parametros.LIMIAR_INSTANCIA_GRANDE);
            Solucao fallback = construirFallbackGuloso(
                    instancia, cobertura, pedidosImpossiveis, relogio, deadlineMs);
            if (fallback != null) {
                registrarMelhorSolucao(fallback);
            }
        }

        // 5. Converter e retornar a melhor viável
        Solucao melhor = melhorSolucao();
        if (melhor != null && melhor.viavel()) {
            return paraChallengeSolution(melhor);
        }

        // Fallback 2: wave vazia quando LB = 0
        if (waveSizeLB == 0 && instancia.numeroDeCorredores() > 0) {
            return construirSolucaoVaziaComCorredor();
        }

        return null;
    }

    /**
     * Fábrica de threads daemon: a JVM pode encerrar assim que o framework
     * escrever a saída, mesmo que uma iteração longa ainda esteja em execução.
     */
    private static final class WaveThreadFactory implements ThreadFactory {

        private final AtomicInteger contador = new AtomicInteger();

        @Override
        public Thread newThread(Runnable tarefa) {
            Thread thread = new Thread(tarefa, "wave-worker-" + contador.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        }
    }

    /**
     * Executa o ciclo contínuo de construção R-GRASP e busca local para uma thread de trabalho.
     */
    private void executarWorker(
            Instancia instancia,
            SplittableRandom aleatorio,
            StopWatch relogio,
            long deadlineMs,
            boolean isMestra) {
        boolean instanciaGrande = instancia.numeroDePedidos() >= Parametros.LIMIAR_INSTANCIA_GRANDE;
        CoberturaDeCorredores cobertura = new CoberturaDeCorredores(instanciaGrande);
        ConstrutorRGRASP construtor = new ConstrutorRGRASP(instancia, cobertura, aleatorio);
        BuscaLocal busca = new BuscaLocal(instancia);

        long fatiaConstrucaoMs = calcularFatiaConstrucaoInicial(relogio, deadlineMs);

        // Aquecimento determinístico apenas em instâncias pequenas/médias: em
        // instâncias grandes uma única construção já consome toda a fatia, e a
        // diversidade vem das threads paralelas.
        if (isMestra && !instanciaGrande) {
            for (ConstrutorRGRASP.Estrategia est : ConstrutorRGRASP.Estrategia.values()) {
                long agora = relogio.getTime(TimeUnit.MILLISECONDS);
                if (agora >= deadlineMs) break;
                long fimConstrucao = Math.min(deadlineMs, agora + fatiaConstrucaoMs);
                Solucao det = construtor.construir(null, est,
                        () -> relogio.getTime(TimeUnit.MILLISECONDS) < fimConstrucao);
                if (det != null && det.viavel()) {
                    cobertura.podarCorredoresIneficientes(det);
                    registrarMelhorSolucao(det);
                    long restante = Math.max(10L, deadlineMs - relogio.getTime(TimeUnit.MILLISECONDS));
                    Solucao ref = busca.executarLAHC(det, Math.min(restante, 500L));
                    if (ref != null && ref.viavel()) {
                        cobertura.podarCorredoresIneficientes(ref);
                        registrarMelhorSolucao(ref);
                    }
                }
            }
        }

        do {
            if (Thread.currentThread().isInterrupted()) {
                return;
            }

            Solucao solucaoConstruida = null;
            ConstrutorRGRASP.Estrategia estrategia = null;

            // Cooperação entre threads (ILS): 60% das vezes reutiliza e perturba a melhor solução global
            Solucao elite = melhorSolucao();
            if (elite != null && elite.viavel() && aleatorio.nextDouble() < 0.60) {
                Solucao perturbada = elite.copiar();
                busca.perturbar(perturbada, elite);
                busca.saturarCorredoresAbertos(perturbada);
                if (perturbada.viavel()) {
                    solucaoConstruida = perturbada;
                }
            }

            if (solucaoConstruida == null) {
                // Construção Aisle-Centric com R-GRASP para diversificação global
                long agora = relogio.getTime(TimeUnit.MILLISECONDS);
                if (agora >= deadlineMs) break;
                long fimConstrucao = Math.min(deadlineMs, agora + fatiaConstrucaoMs);
                estrategia = construtor.selecionarEstrategia(aleatorio);
                final long limiteConstrucao = fimConstrucao;
                solucaoConstruida = construtor.construir(aleatorio, estrategia,
                        () -> relogio.getTime(TimeUnit.MILLISECONDS) < limiteConstrucao);

                if (solucaoConstruida == null || !solucaoConstruida.viavel()) {
                    long restante = Math.max(0L, deadlineMs - relogio.getTime(TimeUnit.MILLISECONDS));
                    if (restante > 0L) {
                        fatiaConstrucaoMs = Math.min(
                                Math.max(
                                        (long) (fatiaConstrucaoMs
                                                * Parametros.FATOR_CRESCIMENTO_FATIA_CONSTRUCAO),
                                        2_000L),
                                restante);
                    }
                }
            }

            if (solucaoConstruida != null && solucaoConstruida.viavel()) {
                registrarMelhorSolucao(solucaoConstruida);

                // Refinamento com busca local enquanto houver tempo restante
                long agora = relogio.getTime(TimeUnit.MILLISECONDS);
                long tempoRestante = deadlineMs - agora;

                if (tempoRestante > 10L) {
                    busca.reiniciarMemoriaDeCurtoPrazo();
                    long tempoBusca = Math.min(tempoRestante, Parametros.TEMPO_BUSCA_LOCAL_POR_ITERACAO_MS);
                    Solucao solucaoMelhorada = busca.executarLAHC(solucaoConstruida, tempoBusca);

                    if (solucaoMelhorada != null && solucaoMelhorada.viavel()) {
                        registrarMelhorSolucao(solucaoMelhorada);
                        if (estrategia != null) {
                            construtor.registrarResultado(estrategia, solucaoMelhorada.objetivo());
                        }
                    }
                }
            }

            // Atualização dos pesos reativos do R-GRASP
            construtor.atualizarPesos();

        } while (!Thread.currentThread().isInterrupted()
                && relogio.getTime(TimeUnit.MILLISECONDS) < deadlineMs);
    }

    /**
     * Fatia inicial de tempo por construção: parte do orçamento restante,
     * limitada por {@link Parametros#TEMPO_MAX_CONSTRUCAO_MS}.
     */
    private long calcularFatiaConstrucaoInicial(StopWatch relogio, long deadlineMs) {
        long restante = Math.max(1L, deadlineMs - relogio.getTime(TimeUnit.MILLISECONDS));
        long fracao = (long) (restante * Parametros.FRACAO_ORCAMENTO_POR_CONSTRUCAO);
        return Math.max(1_000L, Math.min(Parametros.TEMPO_MAX_CONSTRUCAO_MS, fracao));
    }

    // ── Pré-processamento de pedidos impossíveis ────────────────────────

    /**
     * Identifica pedidos que são individualmente impossíveis e devem ser
     * excluídos da busca.
     *
     * <p>Um pedido é impossível se seu total é zero, se excede UB, ou se exige
     * um item cuja oferta total (soma de todos os corredores) é insuficiente
     * ou inexistente.
     *
     * @param instancia dados da instância
     * @return vetor booleano onde {@code true} indica pedido impossível
     */
    private boolean[] identificarPedidosImpossiveis(Instancia instancia) {
        int numeroDePedidos = instancia.numeroDePedidos();
        boolean[] impossiveis = new boolean[numeroDePedidos];

        long[] ofertaTotalPorItem = calcularOfertaTotalPorItem(instancia);

        for (int pedido = 0; pedido < numeroDePedidos; pedido++) {
            int totalDoPedido = instancia.totalPorPedido(pedido);

            if (totalDoPedido <= 0 || totalDoPedido > instancia.ub()) {
                impossiveis[pedido] = true;
                continue;
            }

            int quantidadeDeItens = instancia.quantidadeDeItensDoPedido(pedido);
            for (int posicao = 0; posicao < quantidadeDeItens; posicao++) {
                int item = instancia.itemDoPedido(pedido, posicao);
                int quantidade = instancia.quantidadeDoItemDoPedido(pedido, posicao);

                if (ofertaTotalPorItem[item] < quantidade) {
                    impossiveis[pedido] = true;
                    break;
                }
            }
        }

        return impossiveis;
    }

    /**
     * Calcula a oferta total de cada item somando as quantidades de todos
     * os corredores.
     */
    private long[] calcularOfertaTotalPorItem(Instancia instancia) {
        long[] ofertaTotal = new long[instancia.nItens()];
        for (int corredor = 0; corredor < instancia.numeroDeCorredores(); corredor++) {
            int quantidadeDeItens = instancia.quantidadeDeItensDoCorredor(corredor);
            for (int posicao = 0; posicao < quantidadeDeItens; posicao++) {
                int item = instancia.itemDoCorredor(corredor, posicao);
                int quantidade = instancia.quantidadeDoItemDoCorredor(corredor, posicao);
                ofertaTotal[item] += quantidade;
            }
        }
        return ofertaTotal;
    }

    /**
     * Verifica se o LB é alcançável somando os totais dos pedidos viáveis.
     *
     * @param instancia          dados da instância
     * @param pedidosImpossiveis vetor de pedidos impossíveis
     * @return {@code true} se a soma dos pedidos viáveis atinge LB
     */
    private boolean lbAlcancavel(Instancia instancia, boolean[] pedidosImpossiveis) {
        long somaViavel = 0;
        for (int pedido = 0; pedido < instancia.numeroDePedidos(); pedido++) {
            if (!pedidosImpossiveis[pedido]) {
                somaViavel += instancia.totalPorPedido(pedido);
                if (somaViavel >= instancia.lb()) {
                    return true;
                }
            }
        }
        return somaViavel >= instancia.lb();
    }

    /**
     * Indica se existe ao menos um pedido não marcado como impossível.
     */
    private boolean existePedidoPossivel(boolean[] pedidosImpossiveis) {
        for (boolean impossivel : pedidosImpossiveis) {
            if (!impossivel) {
                return true;
            }
        }
        return false;
    }

    // ── Controle de tempo ───────────────────────────────────────────────

    /**
     * Verifica se ainda há tempo disponível antes do prazo real da execução.
     *
     * @param cronometro cronômetro em uso
     * @param deadlineMs instante limite, em milissegundos do cronômetro
     * @return {@code true} se o tempo decorrido ainda é menor que o limite
     */
    private boolean tempoGlobalDisponivel(StopWatch cronometro, long deadlineMs) {
        return cronometro.getTime(TimeUnit.MILLISECONDS) < deadlineMs;
    }

    // ── Fallback guloso determinístico ──────────────────────────────────

    /**
     * Constrói uma solução viável de forma gulosa e determinística, como
     * último recurso quando o R-GRASP não produziu solução.
     *
     * <p>Adiciona pedidos em ordem crescente de índice, cada um seguido de
     * cobertura de corredores. Para ao atingir LB ou ao esgotar o tempo.
     * Retorna {@code null} se o resultado não for viável.
     *
     * @param instancia          dados da instância
     * @param cobertura          estratégia de cobertura de corredores
     * @param pedidosImpossiveis pedidos a ignorar
     * @param cronometro         cronômetro em uso
     * @param deadlineMs         instante limite, em milissegundos do cronômetro
     * @return solução viável, ou {@code null} se não for possível
     */
    private Solucao construirFallbackGuloso(
            Instancia instancia,
            CoberturaDeCorredores cobertura,
            boolean[] pedidosImpossiveis,
            StopWatch cronometro,
            long deadlineMs) {

        Solucao solucao = new Solucao(instancia);

        for (int pedido = 0;
                pedido < instancia.numeroDePedidos() && tempoGlobalDisponivel(cronometro, deadlineMs);
                pedido++) {
            if (pedidosImpossiveis[pedido]) {
                continue;
            }

            int totalDoPedido = instancia.totalPorPedido(pedido);
            if (solucao.totalUnidades() + totalDoPedido > instancia.ub()) {
                continue;
            }

            Solucao tentativa = solucao.copiar();
            tentativa.adicionarPedido(pedido);

            if (cobertura.completar(tentativa) && tentativa.totalUnidades() <= instancia.ub()) {
                solucao = tentativa;

                if (solucao.totalUnidades() >= instancia.lb()) {
                    break;
                }
            }
        }

        // Remove corredores redundantes e verifica viabilidade
        cobertura.removerRedundantes(solucao);

        if (solucao.viavel() && !solucao.vazia()) {
            return solucao;
        }

        return null;
    }

    // ── Solução vazia para LB = 0 ──────────────────────────────────────

    /**
     * Constrói uma solução trivial com zero pedidos e um corredor, válida
     * apenas quando LB = 0.
     *
     * <p>O contrato do checker exige pelo menos um corredor para evitar
     * divisão por zero. Com LB = 0, a solução é viável com objetivo 0.0.
     * Usa o corredor de menor índice para determinismo.
     *
     * @return solução com 0 pedidos e 1 corredor
     */
    private ChallengeSolution construirSolucaoVaziaComCorredor() {
        Set<Integer> pedidosVazios = new TreeSet<>();
        Set<Integer> umCorredor = new TreeSet<>();
        umCorredor.add(0);
        return new ChallengeSolution(pedidosVazios, umCorredor);
    }
}