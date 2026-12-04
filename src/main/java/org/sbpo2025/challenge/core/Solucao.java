package org.sbpo2025.challenge.core;

/**
 * Estado de uma solução: pedidos selecionados, corredores visitados, totais
 * por item, objetivo e viabilidade.
 *
 * <p>Os vetores de decisão e os acumuladores por item são mutáveis durante a
 * construção e a busca local. {@link #copiar()} produz uma cópia profunda, de
 * modo que a cópia e o original possam evoluir de forma independente.
 *
 * <p>A {@link Instancia} é imutável e pode ser compartilhada entre cópias.
 */
public final class Solucao {

    private final Instancia instancia;
    private final boolean[] pedidosSelecionados;
    private final boolean[] corredoresVisitados;
    private final int[] demandaPorItem;
    private final int[] ofertaPorItem;
    private int totalUnidades;
    private int quantidadeCorredores;
    /**
     * Soma, sobre todos os itens, de {@code max(0, demanda - oferta)}. Mantida
     * de forma incremental para que consultas de déficit e viabilidade sejam
     * O(1) mesmo em instâncias com dezenas de milhares de itens.
     */
    private int deficitTotal;

    /**
     * Cria uma solução vazia para a instância informada.
     *
     * @param instancia dados esparsos da instância
     * @throws IllegalArgumentException se a instância for nula
     */
    public Solucao(Instancia instancia) {
        if (instancia == null) {
            throw new IllegalArgumentException("A instância não pode ser nula.");
        }
        this.instancia = instancia;
        this.pedidosSelecionados = new boolean[instancia.numeroDePedidos()];
        this.corredoresVisitados = new boolean[instancia.numeroDeCorredores()];
        this.demandaPorItem = new int[instancia.nItens()];
        this.ofertaPorItem = new int[instancia.nItens()];
        this.totalUnidades = 0;
        this.quantidadeCorredores = 0;
        this.deficitTotal = 0;
    }

    private Solucao(
            Instancia instancia,
            boolean[] pedidosSelecionados,
            boolean[] corredoresVisitados,
            int[] demandaPorItem,
            int[] ofertaPorItem,
            int totalUnidades,
            int quantidadeCorredores,
            int deficitTotal) {
        this.instancia = instancia;
        this.pedidosSelecionados = pedidosSelecionados;
        this.corredoresVisitados = corredoresVisitados;
        this.demandaPorItem = demandaPorItem;
        this.ofertaPorItem = ofertaPorItem;
        this.totalUnidades = totalUnidades;
        this.quantidadeCorredores = quantidadeCorredores;
        this.deficitTotal = deficitTotal;
    }

    /**
     * Cria uma cópia independente desta solução.
     *
     * <p>Todos os vetores mutáveis são clonados; apenas a {@link Instancia},
     * que é imutável, é compartilhada.
     *
     * @return nova solução com o mesmo estado, sem compartilhar vetores
     */
    public Solucao copiar() {
        return new Solucao(
                instancia,
                pedidosSelecionados.clone(),
                corredoresVisitados.clone(),
                demandaPorItem.clone(),
                ofertaPorItem.clone(),
                totalUnidades,
                quantidadeCorredores,
                deficitTotal);
    }

    /** Instância associada a esta solução. */
    public Instancia instancia() {
        return instancia;
    }

    /** Indica se o pedido está na wave. */
    public boolean pedidoSelecionado(int pedido) {
        validarPedido(pedido);
        return pedidosSelecionados[pedido];
    }

    /** Indica se o corredor foi visitado. */
    public boolean corredorVisitado(int corredor) {
        validarCorredor(corredor);
        return corredoresVisitados[corredor];
    }

    /** Demanda acumulada do item pelos pedidos selecionados. */
    public int demandaPorItem(int item) {
        validarItem(item);
        return demandaPorItem[item];
    }

    /** Oferta acumulada do item pelos corredores visitados. */
    public int ofertaPorItem(int item) {
        validarItem(item);
        return ofertaPorItem[item];
    }

    /** Total de unidades dos pedidos selecionados. */
    public int totalUnidades() {
        return totalUnidades;
    }

    /** Número de corredores visitados. */
    public int quantidadeCorredores() {
        return quantidadeCorredores;
    }

    /** Número de pedidos selecionados. */
    public int quantidadePedidosSelecionados() {
        int quantidade = 0;
        for (boolean selecionado : pedidosSelecionados) {
            if (selecionado) {
                quantidade++;
            }
        }
        return quantidade;
    }

    /** Indica se nenhum pedido foi selecionado. */
    public boolean vazia() {
        return quantidadePedidosSelecionados() == 0;
    }

    /**
     * Calcula a produtividade da wave: total de unidades dividido pelo número
     * de corredores visitados.
     *
     * <p>Não reconstrói a solução; usa apenas os totais já mantidos. Retorna
     * {@code 0.0} quando nenhum corredor foi visitado, inclusive no estado
     * inicial vazio, evitando divisão por zero.
     *
     * @return objetivo da solução, ou {@code 0.0} sem corredores
     */
    public double objetivo() {
        if (quantidadeCorredores == 0) {
            return 0.0;
        }
        return (double) totalUnidades / quantidadeCorredores;
    }

    /**
     * Verifica se a solução é viável segundo o contrato do problema.
     *
     * <p>A solução é viável quando o total de unidades está entre {@code LB} e
     * {@code UB}, inclusive, e a demanda de cada item não supera a oferta
     * acumulada pelos corredores visitados.
     *
     * @return {@code true} se a solução atende a todos os limites
     */
    public boolean viavel() {
        if (totalUnidades < instancia.lb() || totalUnidades > instancia.ub()) {
            return false;
        }
        return deficitTotal == 0;
    }

    /**
     * Soma atual dos déficits de todos os itens ({@code max(0, demanda - oferta)}).
     *
     * @return total de unidades demandadas sem oferta correspondente
     */
    public int deficitTotal() {
        return deficitTotal;
    }

    /** Indica se algum item está com demanda maior que a oferta acumulada. */
    public boolean temDeficit() {
        return deficitTotal > 0;
    }

    /**
     * Atualiza demanda e oferta de um item e recompõe o déficit total.
     */
    private void atualizarItem(int item, int deltaDemanda, int deltaOferta) {
        int antes = Math.max(0, demandaPorItem[item] - ofertaPorItem[item]);
        demandaPorItem[item] += deltaDemanda;
        ofertaPorItem[item] += deltaOferta;
        int depois = Math.max(0, demandaPorItem[item] - ofertaPorItem[item]);
        deficitTotal += depois - antes;
    }

    /**
     * Adiciona um pedido à wave e acumula sua demanda por item.
     *
     * <p>A cobertura de corredores não é alterada aqui; ela é responsabilidade
     * de {@link CoberturaDeCorredores}.
     *
     * @param pedido identificador do pedido
     */
    public void adicionarPedido(int pedido) {
        validarPedido(pedido);
        if (pedidosSelecionados[pedido]) {
            throw new IllegalStateException("O pedido " + pedido + " já está selecionado.");
        }

        pedidosSelecionados[pedido] = true;
        int quantidadeDeItens = instancia.quantidadeDeItensDoPedido(pedido);
        for (int posicao = 0; posicao < quantidadeDeItens; posicao++) {
            int item = instancia.itemDoPedido(pedido, posicao);
            int quantidade = instancia.quantidadeDoItemDoPedido(pedido, posicao);
            atualizarItem(item, quantidade, 0);
            totalUnidades += quantidade;
        }
    }

    /**
     * Remove um pedido da wave e desconta sua demanda por item.
     *
     * <p>A remoção só é aplicada depois de validar todos os itens do pedido.
     * Assim, se o estado estiver inconsistente, nenhum item fica negativo e a
     * solução não fica parcialmente alterada.
     *
     * @param pedido identificador do pedido
     * @throws IllegalStateException se o pedido não estiver selecionado ou se a
     *                               remoção deixaria algum item negativo
     */
    public void removerPedido(int pedido) {
        validarPedido(pedido);
        if (!pedidosSelecionados[pedido]) {
            throw new IllegalStateException("O pedido " + pedido + " não está selecionado.");
        }

        int quantidadeDeItens = instancia.quantidadeDeItensDoPedido(pedido);
        for (int posicao = 0; posicao < quantidadeDeItens; posicao++) {
            int item = instancia.itemDoPedido(pedido, posicao);
            int quantidade = instancia.quantidadeDoItemDoPedido(pedido, posicao);
            if (demandaPorItem[item] < quantidade) {
                throw new IllegalStateException(
                        "Remover o pedido " + pedido + " deixaria o item " + item + " negativo.");
            }
        }

        pedidosSelecionados[pedido] = false;
        for (int posicao = 0; posicao < quantidadeDeItens; posicao++) {
            int item = instancia.itemDoPedido(pedido, posicao);
            int quantidade = instancia.quantidadeDoItemDoPedido(pedido, posicao);
            atualizarItem(item, -quantidade, 0);
            totalUnidades -= quantidade;
        }
    }

    /**
     * Marca um corredor como visitado e acumula sua oferta por item.
     *
     * @param corredor identificador do corredor
     */
    public void adicionarCorredor(int corredor) {
        validarCorredor(corredor);
        if (corredoresVisitados[corredor]) {
            throw new IllegalStateException("O corredor " + corredor + " já está visitado.");
        }

        corredoresVisitados[corredor] = true;
        quantidadeCorredores++;
        int quantidadeDeItens = instancia.quantidadeDeItensDoCorredor(corredor);
        for (int posicao = 0; posicao < quantidadeDeItens; posicao++) {
            int item = instancia.itemDoCorredor(corredor, posicao);
            int quantidade = instancia.quantidadeDoItemDoCorredor(corredor, posicao);
            atualizarItem(item, 0, quantidade);
        }
    }

    /**
     * Desmarca um corredor visitado e desconta sua oferta por item.
     *
     * @param corredor identificador do corredor
     */
    public void removerCorredor(int corredor) {
        validarCorredor(corredor);
        if (!corredoresVisitados[corredor]) {
            throw new IllegalStateException("O corredor " + corredor + " não está visitado.");
        }

        corredoresVisitados[corredor] = false;
        quantidadeCorredores--;
        int quantidadeDeItens = instancia.quantidadeDeItensDoCorredor(corredor);
        for (int posicao = 0; posicao < quantidadeDeItens; posicao++) {
            int item = instancia.itemDoCorredor(corredor, posicao);
            int quantidade = instancia.quantidadeDoItemDoCorredor(corredor, posicao);
            atualizarItem(item, 0, -quantidade);
        }
    }

    private void validarPedido(int pedido) {
        if (pedido < 0 || pedido >= instancia.numeroDePedidos()) {
            throw new IllegalArgumentException("Pedido inválido: " + pedido + ".");
        }
    }

    private void validarCorredor(int corredor) {
        if (corredor < 0 || corredor >= instancia.numeroDeCorredores()) {
            throw new IllegalArgumentException("Corredor inválido: " + corredor + ".");
        }
    }

    private void validarItem(int item) {
        if (item < 0 || item >= instancia.nItens()) {
            throw new IllegalArgumentException("Item inválido: " + item + ".");
        }
    }
}
