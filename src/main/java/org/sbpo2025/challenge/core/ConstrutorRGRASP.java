package org.sbpo2025.challenge.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Construção Aisle-Centric com GRASP reativo: avalia pedidos candidatos e
 * monta a lista restrita de candidatos (RCL).
 *
 * <p>A classe concentra a avaliação dos pedidos candidatos e a montagem da
 * RCL. A pontuação combina três medidas calculadas contra o estado atual da
 * solução:
 *
 * <ul>
 *   <li><b>ganho</b>: unidades do pedido que ainda cabem no limite superior;</li>
 *   <li><b>custo</b>: estimativa de quantos corredores novos o pedido exige;</li>
 *   <li><b>sinergia</b>: unidades do pedido já cobertas pela folga dos
 *       corredores visitados.</li>
 * </ul>
 *
 * <p>A estimativa de custo usa apenas a maior quantidade de cada item em um
 * único corredor, pré-calculada uma vez. Assim, a avaliação de cada pedido é
 * linear no número de itens do pedido e barata para o laço de construção.
 */
public class ConstrutorRGRASP {

    private static final int CUSTO_INVIAVEL = Integer.MAX_VALUE;

    private final Instancia instancia;
    private final int[] maiorQuantidadePorItem;
    private final CoberturaDeCorredores cobertura;
    private final SplittableRandom aleatorioPadrao;

    /**
     * Cria o construtor para uma instância com cobertura e semente padrão.
     *
     * @param instancia dados esparsos da instância
     * @throws IllegalArgumentException se a instância for nula
     */
    public ConstrutorRGRASP(Instancia instancia) {
        this(instancia, new CoberturaDeCorredores(), new SplittableRandom(42L));
    }

    /**
     * Cria o construtor para uma instância com cobertura customizada.
     *
     * @param instancia dados esparsos da instância
     * @param cobertura estratégia de cobertura de corredores
     * @throws IllegalArgumentException se algum parâmetro for nulo
     */
    public ConstrutorRGRASP(Instancia instancia, CoberturaDeCorredores cobertura) {
        this(instancia, cobertura, new SplittableRandom(42L));
    }

    /**
     * Cria o construtor para uma instância com cobertura e gerador aleatório customizados.
     *
     * @param instancia dados esparsos da instância
     * @param cobertura estratégia de cobertura de corredores
     * @param aleatorio gerador de números aleatórios
     * @throws IllegalArgumentException se algum parâmetro for nulo
     */
    public ConstrutorRGRASP(
            Instancia instancia,
            CoberturaDeCorredores cobertura,
            SplittableRandom aleatorio) {
        if (instancia == null) {
            throw new IllegalArgumentException("A instância não pode ser nula.");
        }
        if (cobertura == null) {
            throw new IllegalArgumentException("A cobertura não pode ser nula.");
        }
        if (aleatorio == null) {
            throw new IllegalArgumentException("O gerador aleatório não pode ser nulo.");
        }
        this.instancia = instancia;
        this.cobertura = cobertura;
        this.aleatorioPadrao = aleatorio;
        this.maiorQuantidadePorItem = calcularMaiorQuantidadePorItem(instancia);
    }

    /**
     * Constrói uma solução inicial viável com o gerador padrão.
     *
     * @return solução construída
     */
    public Solucao construir() {
        return construir(aleatorioPadrao);
    }

    /**
     * Constrói uma solução inicial viável priorizando corredores com estoque útil
     * e respeitando os limites inferior e superior de tamanho da wave.
     *
     * <p>A cada iteração, pedidos candidatos da RCL são adicionados e a cobertura
     * dinâmica de corredores é acionada. Tentativas inviáveis ou que estouram
     * o limite superior são descartadas. Ao final, corredores redundantes são eliminados.
     *
     * @param aleatorio gerador determinístico de números aleatórios
     * @return solução viável respeitando LB e UB quando a instância permitir
     * @throws IllegalArgumentException se o gerador for nulo
     */
    public Solucao construir(SplittableRandom aleatorio) {
        if (aleatorio == null) {
            throw new IllegalArgumentException("O gerador aleatório não pode ser nulo.");
        }

        Solucao solucao = new Solucao(instancia);
        boolean[] pedidosComFalha = new boolean[instancia.numeroDePedidos()];

        // Fase 1: garantir o fechamento de LB (e evitar solução vazia se LB == 0)
        while (solucao.totalUnidades() < instancia.lb() || solucao.vazia()) {
            List<Integer> rcl = montarListaRestrita(solucao, pedidosComFalha);
            if (rcl.isEmpty()) {
                break;
            }

            int posicao = aleatorio.nextInt(rcl.size());
            int pedido = rcl.get(posicao);

            Solucao tentativa = solucao.copiar();
            tentativa.adicionarPedido(pedido);

            if (cobertura.completar(tentativa) && tentativa.totalUnidades() <= instancia.ub()) {
                solucao = tentativa;
            } else {
                pedidosComFalha[pedido] = true;
            }
        }

        // Fase 2: continuar agregando pedidos enquanto melhorar o objetivo sem estourar UB
        while (solucao.totalUnidades() < instancia.ub()) {
            List<Integer> rcl = montarListaRestrita(solucao, pedidosComFalha);
            if (rcl.isEmpty()) {
                break;
            }

            int posicao = aleatorio.nextInt(rcl.size());
            int pedido = rcl.get(posicao);

            Solucao tentativa = solucao.copiar();
            tentativa.adicionarPedido(pedido);

            if (cobertura.completar(tentativa) && tentativa.totalUnidades() <= instancia.ub()) {
                cobertura.removerRedundantes(tentativa);
                if (tentativa.objetivo() >= solucao.objetivo()) {
                    solucao = tentativa;
                } else {
                    pedidosComFalha[pedido] = true;
                }
            } else {
                pedidosComFalha[pedido] = true;
            }
        }

        // Se total ainda for menor que LB, aciona tentativa de reparo para fechar LB
        if (solucao.totalUnidades() < instancia.lb()) {
            solucao = repararParaAtingirLB(solucao, pedidosComFalha);
        }

        // Se por qualquer eventualidade total > UB, remove pedidos excedentes
        if (solucao.totalUnidades() > instancia.ub()) {
            podarParaRespeitarUB(solucao);
        }

        // Limpeza final de corredores que se tornaram redundantes
        cobertura.removerRedundantes(solucao);

        return solucao;
    }

    private Solucao repararParaAtingirLB(Solucao solucao, boolean[] pedidosComFalha) {
        int espacoRestante = instancia.ub() - solucao.totalUnidades();
        for (int pedido = 0; pedido < instancia.numeroDePedidos(); pedido++) {
            if (solucao.pedidoSelecionado(pedido) || pedidosComFalha[pedido]) {
                continue;
            }
            int totalDoPedido = instancia.totalPorPedido(pedido);
            if (totalDoPedido <= 0 || totalDoPedido > espacoRestante) {
                continue;
            }

            Solucao tentativa = solucao.copiar();
            tentativa.adicionarPedido(pedido);
            if (cobertura.completar(tentativa) && tentativa.totalUnidades() <= instancia.ub()) {
                solucao = tentativa;
                espacoRestante = instancia.ub() - solucao.totalUnidades();
                if (solucao.totalUnidades() >= instancia.lb()) {
                    break;
                }
            } else {
                pedidosComFalha[pedido] = true;
            }
        }
        return solucao;
    }

    private void podarParaRespeitarUB(Solucao solucao) {
        for (int pedido = 0; pedido < instancia.numeroDePedidos(); pedido++) {
            if (solucao.totalUnidades() <= instancia.ub()) {
                break;
            }
            if (solucao.pedidoSelecionado(pedido)) {
                solucao.removerPedido(pedido);
            }
        }
    }

    /**
     * Monta a lista restrita de candidatos com os melhores pedidos que ainda
     * cabem no limite superior da wave.
     *
     * <p>Pedidos já selecionados e pedidos cujo total de unidades ultrapassa o
     * espaço restante são descartados. A lista contém
     * {@link Parametros#TAMANHO_RCL} dos candidatos, com pelo menos um pedido
     * quando existe candidato. Empates são resolvidos pelo menor índice de
     * pedido.
     *
     * @param solucao solução em construção
     * @return índices dos pedidos na RCL, do melhor para o pior
     * @throws IllegalArgumentException se a solução for nula ou pertencer a
     *                                  outra instância
     */
    public List<Integer> montarListaRestrita(Solucao solucao) {
        return montarListaRestrita(solucao, null);
    }

    /**
     * Monta a lista restrita de candidatos desconsiderando pedidos marcados como excluídos.
     *
     * @param solucao          solução em construção
     * @param pedidosExcluidos vetor indicando pedidos a ignorar, ou {@code null}
     * @return índices dos pedidos na RCL
     */
    public List<Integer> montarListaRestrita(Solucao solucao, boolean[] pedidosExcluidos) {
        validarSolucao(solucao);

        int espacoRestante = instancia.ub() - solucao.totalUnidades();
        if (espacoRestante <= 0) {
            return List.of();
        }

        List<Candidato> candidatos = new ArrayList<>();
        for (int pedido = 0; pedido < instancia.numeroDePedidos(); pedido++) {
            if (solucao.pedidoSelecionado(pedido)) {
                continue;
            }
            if (pedidosExcluidos != null && pedido < pedidosExcluidos.length && pedidosExcluidos[pedido]) {
                continue;
            }

            int totalDoPedido = instancia.totalPorPedido(pedido);
            if (totalDoPedido <= 0 || totalDoPedido > espacoRestante) {
                continue;
            }

            candidatos.add(avaliarPedido(pedido, solucao, espacoRestante));
        }

        if (candidatos.isEmpty()) {
            return List.of();
        }

        candidatos.sort(Comparator
                .comparingDouble(Candidato::pontuacao).reversed()
                .thenComparingInt(Candidato::pedido));

        int tamanhoRcl = (int) Math.ceil(candidatos.size() * Parametros.TAMANHO_RCL);
        tamanhoRcl = Math.max(1, Math.min(tamanhoRcl, candidatos.size()));

        List<Integer> listaRestrita = new ArrayList<>(tamanhoRcl);
        for (int posicao = 0; posicao < tamanhoRcl; posicao++) {
            listaRestrita.add(candidatos.get(posicao).pedido());
        }
        return listaRestrita;
    }

    /**
     * Calcula a pontuação de um pedido para o estado atual da solução.
     *
     * <p>Pedidos já selecionados ou que não cabem no espaço restante recebem
     * pontuação zero e não entram na RCL. A pontuação é
     * {@code ganho / (1 + custo) + sinergia}.
     *
     * @param pedido  identificador do pedido
     * @param solucao solução em construção
     * @return pontuação do pedido
     * @throws IllegalArgumentException se a solução for nula, pertencer a
     *                                  outra instância ou o pedido for inválido
     */
    public double pontuarPedido(int pedido, Solucao solucao) {
        validarSolucao(solucao);

        int espacoRestante = instancia.ub() - solucao.totalUnidades();
        int totalDoPedido = instancia.totalPorPedido(pedido);
        if (solucao.pedidoSelecionado(pedido)
                || totalDoPedido <= 0
                || totalDoPedido > espacoRestante) {
            return 0.0;
        }
        return avaliarPedido(pedido, solucao, espacoRestante).pontuacao();
    }

    private Candidato avaliarPedido(int pedido, Solucao solucao, int espacoRestante) {
        int ganho = Math.min(instancia.totalPorPedido(pedido), espacoRestante);
        int sinergia = 0;
        int custo = 0;
        boolean custoInviavel = false;

        int quantidadeDeItens = instancia.quantidadeDeItensDoPedido(pedido);
        for (int posicao = 0; posicao < quantidadeDeItens; posicao++) {
            int item = instancia.itemDoPedido(pedido, posicao);
            int quantidade = instancia.quantidadeDoItemDoPedido(pedido, posicao);

            int folga = Math.max(0, solucao.ofertaPorItem(item) - solucao.demandaPorItem(item));
            int coberto = Math.min(quantidade, folga);
            sinergia += coberto;

            int deficit = quantidade - coberto;
            if (deficit == 0) {
                continue;
            }

            int maiorQuantidade = maiorQuantidadePorItem[item];
            if (maiorQuantidade == 0) {
                custoInviavel = true;
            } else {
                custo += (deficit + maiorQuantidade - 1) / maiorQuantidade;
            }
        }

        if (custoInviavel) {
            custo = CUSTO_INVIAVEL;
        }
        double pontuacao = (double) ganho / (1.0 + custo) + sinergia;
        return new Candidato(pedido, pontuacao);
    }

    private void validarSolucao(Solucao solucao) {
        if (solucao == null) {
            throw new IllegalArgumentException("A solução não pode ser nula.");
        }
        if (solucao.instancia() != instancia) {
            throw new IllegalArgumentException("A solução não pertence à instância deste construtor.");
        }
    }

    private static int[] calcularMaiorQuantidadePorItem(Instancia instancia) {
        int[] maiores = new int[instancia.nItens()];
        for (int corredor = 0; corredor < instancia.numeroDeCorredores(); corredor++) {
            for (int posicao = 0; posicao < instancia.quantidadeDeItensDoCorredor(corredor); posicao++) {
                int item = instancia.itemDoCorredor(corredor, posicao);
                int quantidade = instancia.quantidadeDoItemDoCorredor(corredor, posicao);
                if (quantidade > maiores[item]) {
                    maiores[item] = quantidade;
                }
            }
        }
        return maiores;
    }

    /** Pedido candidato com a pontuação já calculada. */
    private record Candidato(int pedido, double pontuacao) {
    }
}
