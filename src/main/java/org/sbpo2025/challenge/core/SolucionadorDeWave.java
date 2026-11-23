package org.sbpo2025.challenge.core;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;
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
        if (melhorSolucao == null) {
            throw new IllegalStateException("Nenhuma solução disponível para conversão.");
        }
        return paraChallengeSolution(melhorSolucao);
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
     * Registra uma cópia da melhor solução para conversão posterior.
     *
     * @param solucao melhor solução encontrada, ou {@code null} para limpar
     */
    void registrarMelhorSolucao(Solucao solucao) {
        this.melhorSolucao = solucao == null ? null : solucao.copiar();
    }

    /**
     * Retorna uma cópia da melhor solução interna registrada até o momento.
     *
     * @return cópia da melhor solução, ou {@code null} se nenhuma foi registrada
     */
    public Solucao melhorSolucao() {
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
        long tempoDisponivel = Math.max(
                0L,
                (Parametros.TEMPO_LIMITE_MS - Parametros.MARGEM_SEGURANCA_MS) - tempoDecorrido);
        return resolver(cronometro, tempoDisponivel);
    }

    /**
     * Resolve a instância com um orçamento de tempo explícito em milissegundos.
     *
     * <p>Orquestra o loop principal do solucionador:
     * <ol>
     *   <li>Cria a {@link Instancia} uma única vez;</li>
     *   <li>Repete: construir via R-GRASP, refinar via busca local, atualizar
     *       a melhor solução global e os pesos reativos;</li>
     *   <li>Garante pelo menos uma construção mesmo quando o orçamento de
     *       tempo for nulo ou reduzido;</li>
     *   <li>Converte a melhor solução viável encontrada com
     *       {@link #paraChallengeSolution()};</li>
     *   <li>Garante término sem laço infinito e nunca retorna solução inviável.</li>
     * </ol>
     *
     * @param cronometro    cronômetro para controle de tempo (pode ser {@code null})
     * @param tempoLimiteMs tempo máximo disponível para esta execução, em ms
     * @return melhor solução viável encontrada, ou {@code null} se nenhuma for viável
     */
    public ChallengeSolution resolver(StopWatch cronometro, long tempoLimiteMs) {
        this.melhorSolucao = null;

        // 1. Criar a Instancia uma única vez
        Instancia instancia = Instancia.criar(orders, aisles, nItems, waveSizeLB, waveSizeUB);

        // Prepara o cronômetro para contagem de tempo
        StopWatch relogio;
        if (cronometro == null || cronometro.isStopped()) {
            relogio = StopWatch.createStarted();
        } else {
            relogio = cronometro;
            if (!relogio.isStarted()) {
                relogio.start();
            } else if (relogio.isSuspended()) {
                relogio.resume();
            }
        }

        long inicioMs = relogio.getTime(TimeUnit.MILLISECONDS);
        long deadlineMs = inicioMs + Math.max(0L, tempoLimiteMs);

        SplittableRandom aleatorio = new SplittableRandom();
        ConstrutorRGRASP construtor = new ConstrutorRGRASP(instancia, new CoberturaDeCorredores(), aleatorio);
        BuscaLocal busca = new BuscaLocal(instancia);

        // 2. Repetir: construir, buscar, atualizar melhor global e pesos reativos
        // O loop do-while garante pelo menos uma construção mesmo com pouco tempo disponível
        do {
            // Construção Aisle-Centric com R-GRASP
            ConstrutorRGRASP.Estrategia estrategia = construtor.selecionarEstrategia(aleatorio);
            Solucao solucaoConstruida = construtor.construir(aleatorio, estrategia);

            if (solucaoConstruida != null && solucaoConstruida.viavel()) {
                if (melhorSolucao == null || solucaoConstruida.objetivo() > melhorSolucao.objetivo()) {
                    registrarMelhorSolucao(solucaoConstruida);
                }

                // Refinamento com busca local enquanto houver tempo restante
                long agora = relogio.getTime(TimeUnit.MILLISECONDS);
                long tempoRestante = deadlineMs - agora;

                if (tempoRestante > 10L) {
                    busca.reiniciarMemoriaDeCurtoPrazo();
                    long tempoBusca = Math.min(tempoRestante, Parametros.TEMPO_BUSCA_LOCAL_POR_ITERACAO_MS);
                    Solucao solucaoMelhorada = busca.executarLAHC(solucaoConstruida, tempoBusca);

                    if (solucaoMelhorada != null && solucaoMelhorada.viavel()) {
                        if (melhorSolucao == null || solucaoMelhorada.objetivo() > melhorSolucao.objetivo()) {
                            registrarMelhorSolucao(solucaoMelhorada);
                        }
                        construtor.registrarResultado(estrategia, solucaoMelhorada.objetivo());
                    }
                }
            }

            // Atualização dos pesos reativos do R-GRASP
            construtor.atualizarPesos();

        } while (relogio.getTime(TimeUnit.MILLISECONDS) < deadlineMs);

        // 3. Converter com paraChallengeSolution() e retornar a melhor viável
        if (melhorSolucao != null && melhorSolucao.viavel()) {
            return paraChallengeSolution();
        }

        return null;
    }
}
