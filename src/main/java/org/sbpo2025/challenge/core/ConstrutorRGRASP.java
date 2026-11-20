package org.sbpo2025.challenge.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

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

    /**
     * Cria o construtor para uma instância.
     *
     * @param instancia dados esparsos da instância
     * @throws IllegalArgumentException se a instância for nula
     */
    public ConstrutorRGRASP(Instancia instancia) {
        if (instancia == null) {
            throw new IllegalArgumentException("A instância não pode ser nula.");
        }
        this.instancia = instancia;
        this.maiorQuantidadePorItem = calcularMaiorQuantidadePorItem(instancia);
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
