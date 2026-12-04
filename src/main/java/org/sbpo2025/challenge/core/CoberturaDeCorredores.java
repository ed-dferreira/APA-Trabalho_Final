package org.sbpo2025.challenge.core;

/**
 * Seleção dinâmica de corredores: cobre o déficit de itens da solução e
 * remove corredores que se tornaram redundantes.
 *
 * <p>O estoque útil de um corredor é medido contra o déficit atual da wave,
 * não contra o estoque total do armazém. A classe não mantém estado próprio:
 * toda consulta parte da {@link Instancia} associada à {@link Solucao}.
 */
public class CoberturaDeCorredores {

    /**
     * Quando verdadeiro, a seleção de corredores soma ao ganho imediato de
     * déficit o potencial residual do corredor (demanda ainda não atendida).
     * Usado em instâncias grandes, onde escolher corredores com boa cobertura
     * futura evita abrir dezenas de corredores redundantes.
     */
    private final boolean usarPotencial;

    /** Cobertura padrão, guiada apenas pelo déficit imediato. */
    public CoberturaDeCorredores() {
        this(false);
    }

    /**
     * @param usarPotencial se {@code true}, considera também o potencial
     *                      residual de cada corredor na escolha
     */
    public CoberturaDeCorredores(boolean usarPotencial) {
        this.usarPotencial = usarPotencial;
    }

    /**
     * Adiciona corredores até que a oferta cubra a demanda de todos os itens
     * da solução.
     *
     * <p>A cada passo, entre os corredores ainda não visitados, escolhe o de
     * maior pontuação Aisle-Centric para o déficit atual. Empates são
     * resolvidos pelo menor índice de corredor. Corredores com pontuação zero
     * nunca são adicionados. A busca de candidatos usa o índice de corredores
     * por item, em vez de varrer todos os corredores do armazém.
     *
     * <p>Se nenhum corredor não visitado puder reduzir o déficit, nenhum
     * corredor restante pode cobrir a demanda de todos os itens. Nesse caso, o
     * método retorna {@code false}; os corredores já adicionados permanecem na
     * solução, que continua consistente.
     *
     * @param solucao solução cuja demanda será coberta
     * @return {@code true} se a demanda não excede a oferta em nenhum item;
     *         {@code false} se o déficit não puder ser coberto
     * @throws IllegalArgumentException se a solução for nula
     */
    public boolean completar(Solucao solucao) {
        if (solucao == null) {
            throw new IllegalArgumentException("A solução não pode ser nula.");
        }

        while (solucao.temDeficit()) {
            int corredor = selecionarMelhorCorredor(solucao);
            if (corredor < 0) {
                return false;
            }
            solucao.adicionarCorredor(corredor);
        }
        return true;
    }

    /**
     * Remove corredores visitados que se tornaram desnecessários para cobrir a
     * demanda atual da solução.
     *
     * <p>Os corredores são testados em ordem crescente de índice. Para cada
     * um, a oferta é subtraída; se a demanda continuar coberta, o corredor
     * permanece removido. Caso contrário, a oferta é restaurada e o corredor
     * continua na solução. O processo se repete até que uma passagem completa
     * não remova nenhum corredor.
     *
     * <p>O total de unidades da wave não muda, e o número de corredores nunca
     * aumenta. Por isso, quando a solução era viável, a remoção preserva a
     * viabilidade e não piora o objetivo.
     *
     * @param solucao solução cujos corredores redundantes serão removidos
     * @throws IllegalArgumentException se a solução for nula
     */
    public void removerRedundantes(Solucao solucao) {
        if (solucao == null) {
            throw new IllegalArgumentException("A solução não pode ser nula.");
        }

        boolean removeuCorredor;
        do {
            removeuCorredor = false;
            int numeroDeCorredores = solucao.instancia().numeroDeCorredores();
            for (int corredor = 0; corredor < numeroDeCorredores; corredor++) {
                if (!solucao.corredorVisitado(corredor)) {
                    continue;
                }

                solucao.removerCorredor(corredor);
                if (remocaoQuebraCobertura(solucao, corredor)) {
                    solucao.adicionarCorredor(corredor);
                } else {
                    removeuCorredor = true;
                }
            }
        } while (removeuCorredor);
    }

    /**
     * Verifica se a remoção de um corredor deixou algum de seus itens sem
     * cobertura. Itens fora do corredor não têm a oferta alterada.
     */
    private boolean remocaoQuebraCobertura(Solucao solucao, int corredor) {
        Instancia instancia = solucao.instancia();
        int quantidadeDeItens = instancia.quantidadeDeItensDoCorredor(corredor);
        for (int posicao = 0; posicao < quantidadeDeItens; posicao++) {
            int item = instancia.itemDoCorredor(corredor, posicao);
            if (solucao.demandaPorItem(item) > solucao.ofertaPorItem(item)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Procura o corredor não visitado de maior pontuação para o déficit atual.
     *
     * @return índice do melhor corredor, ou {@code -1} se nenhum corredor
     *         puder reduzir o déficit
     */
    private int selecionarMelhorCorredor(Solucao solucao) {
        Instancia instancia = solucao.instancia();
        int numeroDeCorredores = instancia.numeroDeCorredores();
        int[] ganhos = new int[numeroDeCorredores];
        boolean[] candidatoAvaliado = new boolean[numeroDeCorredores];
        int[] candidatos = new int[numeroDeCorredores];
        int quantidadeDeCandidatos = 0;

        for (int item = 0; item < instancia.nItens(); item++) {
            if (solucao.demandaPorItem(item) <= solucao.ofertaPorItem(item)) {
                continue;
            }
            int quantidadeDeCorredores = instancia.quantidadeDeCorredoresComItem(item);
            for (int posicao = 0; posicao < quantidadeDeCorredores; posicao++) {
                int corredor = instancia.corredorComItem(item, posicao);
                if (solucao.corredorVisitado(corredor) || candidatoAvaliado[corredor]) {
                    continue;
                }
                candidatoAvaliado[corredor] = true;
                ganhos[corredor] = pontuarCorredor(corredor, solucao);
                candidatos[quantidadeDeCandidatos++] = corredor;
            }
        }

        int melhorCorredor = -1;
        long melhorPontuacao = 0;
        for (int posicao = 0; posicao < quantidadeDeCandidatos; posicao++) {
            int corredor = candidatos[posicao];
            long pontuacao = ganhos[corredor];
            if (usarPotencial) {
                pontuacao += (long) (Parametros.PESO_POTENCIAL_CORREDOR
                        * potencialResidual(corredor, solucao));
            }
            if (pontuacao <= 0) {
                continue;
            }
            if (pontuacao > melhorPontuacao
                    || (pontuacao == melhorPontuacao && corredor < melhorCorredor)) {
                melhorCorredor = corredor;
                melhorPontuacao = pontuacao;
            }
        }
        return melhorCorredor;
    }

    /**
     * Potencial residual de um corredor: para cada item, o menor valor entre a
     * quantidade disponível no corredor e a demanda ainda não selecionada.
     * Serve para preferir corredores que cobrem muitos pedidos futuros.
     */
    private long potencialResidual(int corredor, Solucao solucao) {
        Instancia instancia = solucao.instancia();
        long potencial = 0;
        int quantidadeDeItens = instancia.quantidadeDeItensDoCorredor(corredor);
        for (int posicao = 0; posicao < quantidadeDeItens; posicao++) {
            int item = instancia.itemDoCorredor(corredor, posicao);
            long pendente = instancia.demandaTotalPorItem(item) - solucao.demandaPorItem(item);
            if (pendente <= 0) {
                continue;
            }
            int quantidadeNoCorredor = instancia.quantidadeDoItemDoCorredor(corredor, posicao);
            potencial += Math.min(quantidadeNoCorredor, pendente);
        }
        return potencial;
    }

    /**
     * Calcula o estoque útil de um corredor para o déficit atual da solução.
     *
     * <p>Para cada item do corredor que ainda tem déficit, soma
     * {@code min(quantidade no corredor, déficit do item)}. Itens já cobertos
     * pela oferta atual são ignorados. A solução não é alterada.
     *
     * <p>A pontuação mede apenas o valor. Empates entre corredores devem ser
     * resolvidos de forma determinística pelo menor índice de corredor em quem
     * faz a seleção.
     *
     * @param corredor identificador do corredor
     * @param solucao  solução com a demanda e a oferta atuais
     * @return soma das quantidades úteis do corredor para o déficit atual
     * @throws IllegalArgumentException se a solução for nula ou o corredor for
     *                                  inválido
     */
    public int pontuarCorredor(int corredor, Solucao solucao) {
        if (solucao == null) {
            throw new IllegalArgumentException("A solução não pode ser nula.");
        }

        Instancia instancia = solucao.instancia();
        int pontuacao = 0;
        int quantidadeDeItens = instancia.quantidadeDeItensDoCorredor(corredor);
        for (int posicao = 0; posicao < quantidadeDeItens; posicao++) {
            int item = instancia.itemDoCorredor(corredor, posicao);
            int deficit = solucao.demandaPorItem(item) - solucao.ofertaPorItem(item);
            if (deficit <= 0) {
                continue;
            }

            int quantidadeNoCorredor = instancia.quantidadeDoItemDoCorredor(corredor, posicao);
            pontuacao += Math.min(quantidadeNoCorredor, deficit);
        }
        return pontuacao;
    }

    /**
     * Tenta podar corredores visitados cuja remoção, acompanhada da eliminação dos
     * pedidos que dependem exclusivamente deles, aumenta estritamente a produtividade
     * (objetivo) mantendo a solução viável (respeitando LB e sem déficit de itens).
     *
     * @param solucao solução a ser otimizada
     * @return true se pelo menos um corredor foi podado com melhora do objetivo
     */
    public boolean podarCorredoresIneficientes(Solucao solucao) {
        if (solucao == null || !solucao.viavel() || solucao.quantidadeCorredores() <= 1) {
            return false;
        }

        Instancia instancia = solucao.instancia();
        boolean melhorouGlobal = false;
        boolean melhorouIteracao;

        do {
            melhorouIteracao = false;
            double objetivoAtual = solucao.objetivo();
            int nCorredores = instancia.numeroDeCorredores();

            for (int c = 0; c < nCorredores; c++) {
                if (!solucao.corredorVisitado(c)) {
                    continue;
                }

                Solucao tentativa = solucao.copiar();
                tentativa.removerCorredor(c);

                int qtdItensC = instancia.quantidadeDeItensDoCorredor(c);
                boolean erro = false;

                while (true) {
                    int itemComDeficit = -1;
                    for (int pos = 0; pos < qtdItensC; pos++) {
                        int item = instancia.itemDoCorredor(c, pos);
                        if (tentativa.demandaPorItem(item) > tentativa.ofertaPorItem(item)) {
                            itemComDeficit = item;
                            break;
                        }
                    }
                    if (itemComDeficit == -1) {
                        break;
                    }

                    int melhorPedidoRemover = -1;
                    int menorPeso = Integer.MAX_VALUE;
                    for (int p = 0; p < instancia.numeroDePedidos(); p++) {
                        if (tentativa.pedidoSelecionado(p) && quantidadeDoItemNoPedido(instancia, p, itemComDeficit) > 0) {
                            int peso = instancia.totalPorPedido(p);
                            if (peso < menorPeso) {
                                menorPeso = peso;
                                melhorPedidoRemover = p;
                            }
                        }
                    }

                    if (melhorPedidoRemover < 0) {
                        erro = true;
                        break;
                    }

                    tentativa.removerPedido(melhorPedidoRemover);
                    if (tentativa.totalUnidades() < instancia.lb()) {
                        erro = true;
                        break;
                    }
                }

                if (!erro && tentativa.viavel() && tentativa.objetivo() > objetivoAtual) {
                    for (int p = 0; p < instancia.numeroDePedidos(); p++) {
                        if (solucao.pedidoSelecionado(p) && !tentativa.pedidoSelecionado(p)) {
                            solucao.removerPedido(p);
                        }
                    }
                    solucao.removerCorredor(c);
                    removerRedundantes(solucao);

                    melhorouIteracao = true;
                    melhorouGlobal = true;
                    break;
                }
            }
        } while (melhorouIteracao);

        return melhorouGlobal;
    }

    private int quantidadeDoItemNoPedido(Instancia instancia, int pedido, int item) {
        int qtdItens = instancia.quantidadeDeItensDoPedido(pedido);
        for (int pos = 0; pos < qtdItens; pos++) {
            if (instancia.itemDoPedido(pedido, pos) == item) {
                return instancia.quantidadeDoItemDoPedido(pedido, pos);
            }
        }
        return 0;
    }
}
