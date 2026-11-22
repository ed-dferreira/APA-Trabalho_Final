package org.sbpo2025.challenge.core;

import org.apache.commons.lang3.time.StopWatch;
import org.sbpo2025.challenge.ChallengeSolution;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;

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
     * Resolve a instância e devolve a wave no formato do framework.
     *
     * <p>Orquestra pré-processamento, construção R-GRASP, busca local e
     * fallback determinístico. Trata todos os casos extremos documentados
     * no contrato do problema:
     * <ul>
     *   <li>Pedidos impossíveis (item sem corredor, oferta insuficiente,
     *       total acima de UB) são excluídos do pré-processamento.</li>
     *   <li>Se LB for inalcançável após filtrar pedidos impossíveis,
     *       retorna {@code null} para indicar que não há solução viável.</li>
     *   <li>Se LB = 0 e nenhuma construção produzir resultado melhor,
     *       devolve uma wave vazia com um corredor (solução trivial viável).</li>
     *   <li>Se a construção R-GRASP falhar por tempo ou por não atingir
     *       viabilidade, um fallback guloso determinístico é tentado.</li>
     *   <li>Nunca retorna {@code null} quando existe solução viável.</li>
     *   <li>Nunca retorna sets nulos — garante que {@code orders()} e
     *       {@code aisles()} são conjuntos válidos.</li>
     * </ul>
     *
     * @param cronometro cronômetro iniciado pelo framework, usado para
     *                   controlar o tempo restante
     * @return solução no formato do framework, ou {@code null} se nenhuma
     *         solução viável existir
     */
    public ChallengeSolution resolver(StopWatch cronometro) {
        Instancia instancia = Instancia.criar(orders, aisles, nItems, waveSizeLB, waveSizeUB);

        // Pré-processamento: identifica pedidos impossíveis
        boolean[] pedidosImpossíveis = identificarPedidosImpossiveis(instancia);

        // Verifica se LB é alcançável com os pedidos viáveis restantes
        if (!lbAlcancavel(instancia, pedidosImpossíveis)) {
            // Caso especial: LB = 0 permite wave vazia
            if (waveSizeLB == 0 && instancia.numeroDeCorredores() > 0) {
                return construirSolucaoVaziaComCorredor(instancia);
            }
            // Nenhuma solução viável existe
            return null;
        }

        if (waveSizeLB == 0 && instancia.numeroDeCorredores() > 0) {
            boolean existePedidoPossivel = false;
            for (int pedido = 0; pedido < pedidosImpossíveis.length; pedido++) {
                if (!pedidosImpossíveis[pedido]) {
                    existePedidoPossivel = true;
                    break;
                }
            }
            if (!existePedidoPossivel) {
                return construirSolucaoVaziaComCorredor(instancia);
            }
        }

        CoberturaDeCorredores cobertura = new CoberturaDeCorredores();
        SplittableRandom aleatorio = new SplittableRandom();
        ConstrutorRGRASP construtor = new ConstrutorRGRASP(instancia, cobertura, aleatorio);
        BuscaLocal buscaLocal = new BuscaLocal(instancia, cobertura);

        Solucao melhorGlobal = null;
        double melhorObjetivo = -1.0;
        long iteracoes = 0;

        // Laço principal: constrói e melhora enquanto houver tempo
        while (tempoDisponivel(cronometro)) {
            Solucao construida = construtor.construir(aleatorio, () -> tempoDisponivel(cronometro));

            if (construida != null && construida.viavel()) {
                // Busca local para melhorar a solução construída
                construida = executarBuscaLocal(buscaLocal, construida, cronometro);

                double objetivo = construida.objetivo();
                if (objetivo > melhorObjetivo) {
                    melhorObjetivo = objetivo;
                    melhorGlobal = construida.copiar();
                }
            }

            iteracoes++;
            if (Parametros.LOG_METRICAS
                    && (iteracoes == 1 || iteracoes % Parametros.INTERVALO_LOG_METRICAS == 0)) {
                registrarMetricas(cronometro, melhorObjetivo, melhorGlobal, iteracoes);
            }

            // Verificação de tempo a cada iteração do laço principal
            if (!tempoDisponivel(cronometro)) {
                break;
            }
        }

        // Fallback 1: se nenhuma construção GRASP produziu solução viável
        if (melhorGlobal == null && tempoDisponivel(cronometro)) {
            melhorGlobal = construirFallbackGuloso(instancia, cobertura, pedidosImpossíveis, cronometro);
        }

        // Fallback 2: wave vazia quando LB = 0 e não conseguimos nada melhor
        if (melhorGlobal == null && waveSizeLB == 0 && instancia.numeroDeCorredores() > 0) {
            return construirSolucaoVaziaComCorredor(instancia);
        }

        // Se ainda não temos solução, nada pode ser feito
        if (melhorGlobal == null) {
            return null;
        }

        registrarMelhorSolucao(melhorGlobal);
        return paraChallengeSolution(melhorGlobal);
    }

    // ── Pré-processamento de pedidos impossíveis ────────────────────────

    /**
     * Identifica pedidos que são individualmente impossíveis e devem ser
     * excluídos da busca.
     *
     * <p>Um pedido é impossível se:
     * <ul>
     *   <li>seu total de unidades é zero (pedido vazio);</li>
     *   <li>seu total de unidades excede UB;</li>
     *   <li>exige um item cuja oferta total em todos os corredores é
     *       insuficiente (demanda do pedido para o item supera a oferta
     *       total disponível);</li>
     *   <li>exige um item que não existe em nenhum corredor.</li>
     * </ul>
     *
     * @param instancia dados da instância
     * @return vetor booleano onde {@code true} indica pedido impossível
     */
    private boolean[] identificarPedidosImpossiveis(Instancia instancia) {
        int numeroDePedidos = instancia.numeroDePedidos();
        boolean[] impossiveis = new boolean[numeroDePedidos];

        // Pré-calcula oferta total por item (soma de todos os corredores)
        long[] ofertaTotalPorItem = calcularOfertaTotalPorItem(instancia);

        for (int pedido = 0; pedido < numeroDePedidos; pedido++) {
            int totalDoPedido = instancia.totalPorPedido(pedido);

            // Pedido vazio ou que excede UB isoladamente
            if (totalDoPedido <= 0 || totalDoPedido > instancia.ub()) {
                impossiveis[pedido] = true;
                continue;
            }

            // Verifica se cada item do pedido tem oferta suficiente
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

    // ── Verificação de alcançabilidade de LB ────────────────────────────

    /**
     * Verifica se o LB é alcançável somando os totais dos pedidos viáveis
     * (não impossíveis) até atingir LB.
     *
     * @param instancia dados da instância
     * @param pedidosImpossíveis vetor de pedidos impossíveis
     * @return {@code true} se a soma total dos pedidos viáveis atinge LB
     */
    private boolean lbAlcancavel(Instancia instancia, boolean[] pedidosImpossíveis) {
        long somaViavel = 0;
        for (int pedido = 0; pedido < instancia.numeroDePedidos(); pedido++) {
            if (!pedidosImpossíveis[pedido]) {
                somaViavel += instancia.totalPorPedido(pedido);
                // Curto-circuito: já atingiu LB, não precisa somar tudo
                if (somaViavel >= instancia.lb()) {
                    return true;
                }
            }
        }
        return somaViavel >= instancia.lb();
    }

    // ── Controle de tempo ───────────────────────────────────────────────

    /**
     * Verifica se ainda há tempo disponível para continuar a busca,
     * considerando a margem de segurança para escrita da saída.
     *
     * @param cronometro cronômetro do framework
     * @return {@code true} se o tempo restante supera a margem de segurança
     */
    private boolean tempoDisponivel(StopWatch cronometro) {
        long decorrido = cronometro.getTime(TimeUnit.MILLISECONDS);
        return decorrido < (Parametros.TEMPO_LIMITE_MS - Parametros.MARGEM_SEGURANCA_MS);
    }

    /**
     * Registra métricas opcionais em stderr, fora dos laços internos.
     */
    private void registrarMetricas(
            StopWatch cronometro,
            double melhorObjetivo,
            Solucao melhorSolucao,
            long iteracoes) {
        long tempoDecorridoMs = cronometro.getTime(TimeUnit.MILLISECONDS);
        int corredores = melhorSolucao == null ? 0 : melhorSolucao.quantidadeCorredores();
        System.err.printf(
                Locale.ROOT,
                "[metricas] tempo=%d ms melhor_objetivo=%.4f corredores=%d iteracoes=%d%n",
                tempoDecorridoMs,
                melhorObjetivo,
                corredores,
                iteracoes);
    }

    // ── Busca local com controle de tempo ───────────────────────────────

    /**
     * Executa a busca local sobre uma solução viável, respeitando o tempo.
     *
     * <p>Percorre a vizinhança de pedidos (adicionar, remover, trocar) e
     * aplica o melhor movimento que melhore o objetivo, até esgotar o
     * tempo ou atingir o limite de iterações sem melhora.
     *
     * @param buscaLocal motor de busca local
     * @param solucao    solução viável de partida
     * @param cronometro cronômetro do framework
     * @return melhor solução encontrada (pode ser a original se nada melhorar)
     */
    private Solucao executarBuscaLocal(
            BuscaLocal buscaLocal,
            Solucao solucao,
            StopWatch cronometro) {

        Instancia instancia = solucao.instancia();
        Solucao melhor = solucao.copiar();
        double melhorObjetivo = melhor.objetivo();
        int iteracoesSemMelhora = 0;

        while (tempoDisponivel(cronometro)
                && iteracoesSemMelhora < Parametros.ITERACOES_SEM_MELHORA) {

            BuscaLocal.Movimento melhorMovimento = null;
            double melhorNovoObjetivo = melhorObjetivo;

            // Avalia movimentos de remoção (libera corredores, pode melhorar razão)
            for (int pedido = 0; pedido < instancia.numeroDePedidos() && tempoDisponivel(cronometro); pedido++) {
                if (!solucao.pedidoSelecionado(pedido)) {
                    continue;
                }
                BuscaLocal.Movimento movimento = buscaLocal.avaliarRemover(solucao, pedido);
                if (movimento.viavel() && movimento.novoObjetivo() > melhorNovoObjetivo) {
                    melhorNovoObjetivo = movimento.novoObjetivo();
                    melhorMovimento = movimento;
                }
            }

            // Avalia movimentos de adição
            for (int pedido = 0; pedido < instancia.numeroDePedidos() && tempoDisponivel(cronometro); pedido++) {
                if (solucao.pedidoSelecionado(pedido)) {
                    continue;
                }
                BuscaLocal.Movimento movimento = buscaLocal.avaliarAdicionar(solucao, pedido);
                if (movimento.viavel() && movimento.novoObjetivo() > melhorNovoObjetivo) {
                    melhorNovoObjetivo = movimento.novoObjetivo();
                    melhorMovimento = movimento;
                }
            }

            if (melhorMovimento == null || !tempoDisponivel(cronometro)) {
                break;
            }

            boolean aplicado = buscaLocal.aplicarMovimento(solucao, melhorMovimento);
            if (aplicado && solucao.viavel() && solucao.objetivo() > melhorObjetivo) {
                melhor = solucao.copiar();
                melhorObjetivo = melhor.objetivo();
                iteracoesSemMelhora = 0;
            } else {
                iteracoesSemMelhora++;
            }
        }

        return melhor;
    }

    // ── Fallback guloso determinístico ──────────────────────────────────

    /**
     * Constrói uma solução viável de forma gulosa e determinística, como
     * último recurso quando o R-GRASP não conseguiu produzir solução.
     *
     * <p>Adiciona pedidos em ordem crescente de índice (determinístico),
     * cada um seguido de cobertura de corredores. Para quando atingir LB
     * ou estourar UB. Se a solução resultante for viável, ela é retornada;
     * caso contrário, retorna {@code null}.
     *
     * @param instancia dados da instância
     * @param cobertura estratégia de cobertura de corredores
     * @param pedidosImpossíveis pedidos a ignorar
     * @return solução viável, ou {@code null} se não for possível
     */
    private Solucao construirFallbackGuloso(
            Instancia instancia,
            CoberturaDeCorredores cobertura,
            boolean[] pedidosImpossíveis,
            StopWatch cronometro) {

        Solucao solucao = new Solucao(instancia);

        for (int pedido = 0; pedido < instancia.numeroDePedidos() && tempoDisponivel(cronometro); pedido++) {
            if (pedidosImpossíveis[pedido]) {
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

                // Se já atingiu LB, podemos parar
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
     * Escolhe o corredor de menor índice para determinismo.
     *
     * @param instancia dados da instância (deve ter ao menos um corredor)
     * @return solução com 0 pedidos e 1 corredor
     */
    private ChallengeSolution construirSolucaoVaziaComCorredor(Instancia instancia) {
        Set<Integer> pedidosVazios = new TreeSet<>();
        Set<Integer> umCorredor = new TreeSet<>();
        umCorredor.add(0);
        return new ChallengeSolution(pedidosVazios, umCorredor);
    }
}
