package org.sbpo2025.challenge.core;

/**
 * Busca local com movimentos na vizinhança de pedidos (adicionar, remover e trocar),
 * mantendo a cobertura de corredores atualizada e avaliando movimentos de forma incremental.
 *
 * <p>Para manter alta performance e baixa pressão sobre o Garbage Collector, as
 * avaliações de movimentos não alocam vetores proporcionais a {@code nItens}; elas
 * reutilizam vetores auxiliares pré-alocados e revertem as alterações antes de retornar.
 */
public class BuscaLocal {

    /** Tipos de movimentos explorados na vizinhança de pedidos. */
    public enum TipoMovimento {
        ADICIONAR,
        REMOVER,
        TROCAR
    }

    /**
     * Resultado da avaliação incremental de um movimento sobre a solução.
     *
     * @param tipo              tipo do movimento avaliado
     * @param pedidoAdicionado  identificador do pedido a inserir (-1 se nenhum)
     * @param pedidoRemovido    identificador do pedido a retirar (-1 se nenhum)
     * @param deltaUnidades     variação no total de unidades da wave
     * @param deltaCorredores   variação no número de corredores visitados
     * @param novoObjetivo      objetivo resultante caso o movimento seja aplicado
     * @param viavel            se o movimento preserva todas as restrições (LB, UB e cobertura)
     */
    public record Movimento(
            TipoMovimento tipo,
            int pedidoAdicionado,
            int pedidoRemovido,
            int deltaUnidades,
            int deltaCorredores,
            double novoObjetivo,
            boolean viavel) {

        /** Cria um movimento inviável com objetivo inalterado. */
        public static Movimento inviavel(TipoMovimento tipo, int add, int rem, double objetivoAtual) {
            return new Movimento(tipo, add, rem, 0, 0, objetivoAtual, false);
        }
    }

    private final Instancia instancia;
    private final CoberturaDeCorredores cobertura;

    // Vetores reutilizáveis para avaliação incremental sem alocações no laço de busca
    private final int[] corredoresAdicionadosAuxiliar;
    private final int[] corredoresRemovidosAuxiliar;

    /**
     * Cria a busca local para uma instância com cobertura padrão.
     *
     * @param instancia dados esparsos da instância
     * @throws IllegalArgumentException se a instância for nula
     */
    public BuscaLocal(Instancia instancia) {
        this(instancia, new CoberturaDeCorredores());
    }

    /**
     * Cria a busca local para uma instância com estratégia de cobertura customizada.
     *
     * @param instancia dados esparsos da instância
     * @param cobertura estratégia de cobertura de corredores
     * @throws IllegalArgumentException se algum parâmetro for nulo
     */
    public BuscaLocal(Instancia instancia, CoberturaDeCorredores cobertura) {
        if (instancia == null) {
            throw new IllegalArgumentException("A instância não pode ser nula.");
        }
        if (cobertura == null) {
            throw new IllegalArgumentException("A cobertura não pode ser nula.");
        }
        this.instancia = instancia;
        this.cobertura = cobertura;
        this.corredoresAdicionadosAuxiliar = new int[instancia.numeroDeCorredores()];
        this.corredoresRemovidosAuxiliar = new int[instancia.numeroDeCorredores()];
    }

    /** Instância associada a esta busca local. */
    public Instancia instancia() {
        return instancia;
    }

    /** Estratégia de cobertura utilizada. */
    public CoberturaDeCorredores cobertura() {
        return cobertura;
    }

    /**
     * Aplica o movimento previamente avaliado sobre a solução.
     *
     * @param solucao   solução a ser modificada
     * @param movimento movimento avaliado
     * @return {@code true} se o movimento foi aplicado com sucesso; {@code false} se for inviável
     * @throws IllegalArgumentException se a solução ou o movimento forem nulos
     */
    public boolean aplicarMovimento(Solucao solucao, Movimento movimento) {
        if (solucao == null) {
            throw new IllegalArgumentException("A solução não pode ser nula.");
        }
        if (movimento == null) {
            throw new IllegalArgumentException("O movimento não pode ser nulo.");
        }
        if (!movimento.viavel()) {
            return false;
        }

        return switch (movimento.tipo()) {
            case ADICIONAR -> adicionarPedido(solucao, movimento.pedidoAdicionado());
            case REMOVER -> removerPedido(solucao, movimento.pedidoRemovido());
            case TROCAR -> trocarPedido(solucao, movimento.pedidoRemovido(), movimento.pedidoAdicionado());
        };
    }

    /**
     * Adiciona um pedido à wave se o total resultante não exceder o limite superior (UB).
     *
     * <p>A cobertura de corredores é acionada após a inserção para garantir que toda
     * a demanda seja atendida. Se não for possível cobrir o déficit ou se o UB for violado,
     * o pedido é revertido e a solução permanece inalterada.
     *
     * @param solucao solução a modificar
     * @param pedido  identificador do pedido
     * @return {@code true} se o pedido foi adicionado com sucesso
     */
    public boolean adicionarPedido(Solucao solucao, int pedido) {
        validarSolucao(solucao);
        if (solucao.pedidoSelecionado(pedido)) {
            return false;
        }

        int novoTotal = solucao.totalUnidades() + instancia.totalPorPedido(pedido);
        if (novoTotal > instancia.ub()) {
            return false;
        }

        solucao.adicionarPedido(pedido);
        boolean coberto = cobertura.completar(solucao);
        if (!coberto || solucao.totalUnidades() > instancia.ub()) {
            solucao.removerPedido(pedido);
            cobertura.removerRedundantes(solucao);
            return false;
        }

        cobertura.removerRedundantes(solucao);
        return true;
    }

    /**
     * Remove um pedido da wave se o total restante não ficar abaixo do limite inferior (LB).
     *
     * <p>Após a remoção, corredores que se tornaram redundantes são desmarcados.
     *
     * @param solucao solução a modificar
     * @param pedido  identificador do pedido
     * @return {@code true} se o pedido foi removido com sucesso
     */
    public boolean removerPedido(Solucao solucao, int pedido) {
        validarSolucao(solucao);
        if (!solucao.pedidoSelecionado(pedido)) {
            return false;
        }

        int novoTotal = solucao.totalUnidades() - instancia.totalPorPedido(pedido);
        if (novoTotal < instancia.lb()) {
            return false;
        }

        solucao.removerPedido(pedido);
        cobertura.removerRedundantes(solucao);
        return true;
    }

    /**
     * Troca um pedido selecionado por outro não selecionado, respeitando LB e UB.
     *
     * @param solucao     solução a modificar
     * @param pedidoSai   pedido atualmente na wave que sairá
     * @param pedidoEntra pedido fora da wave que entrará
     * @return {@code true} se a troca foi viável e aplicada
     */
    public boolean trocarPedido(Solucao solucao, int pedidoSai, int pedidoEntra) {
        validarSolucao(solucao);
        if (!solucao.pedidoSelecionado(pedidoSai) || solucao.pedidoSelecionado(pedidoEntra)) {
            return false;
        }

        int delta = instancia.totalPorPedido(pedidoEntra) - instancia.totalPorPedido(pedidoSai);
        int novoTotal = solucao.totalUnidades() + delta;
        if (novoTotal < instancia.lb() || novoTotal > instancia.ub()) {
            return false;
        }

        solucao.removerPedido(pedidoSai);
        solucao.adicionarPedido(pedidoEntra);

        boolean coberto = cobertura.completar(solucao);
        if (!coberto) {
            solucao.removerPedido(pedidoEntra);
            solucao.adicionarPedido(pedidoSai);
            cobertura.removerRedundantes(solucao);
            return false;
        }

        cobertura.removerRedundantes(solucao);
        return true;
    }

    /**
     * Avalia incrementalmente o impacto de adicionar um pedido, sem alterar o estado permanente.
     *
     * @param solucao solução atual
     * @param pedido  pedido candidato
     * @return movimento com os deltas e viabilidade calculados
     */
    public Movimento avaliarAdicionar(Solucao solucao, int pedido) {
        validarSolucao(solucao);
        if (solucao.pedidoSelecionado(pedido)) {
            return Movimento.inviavel(TipoMovimento.ADICIONAR, pedido, -1, solucao.objetivo());
        }

        int deltaUnidades = instancia.totalPorPedido(pedido);
        int novoTotal = solucao.totalUnidades() + deltaUnidades;
        if (novoTotal > instancia.ub()) {
            return Movimento.inviavel(TipoMovimento.ADICIONAR, pedido, -1, solucao.objetivo());
        }

        // Fast-path: se a oferta atual já cobre os itens do pedido, nenhum corredor novo é necessário
        boolean precisaDeCorredores = false;
        int quantidadeDeItens = instancia.quantidadeDeItensDoPedido(pedido);
        for (int p = 0; p < quantidadeDeItens; p++) {
            int item = instancia.itemDoPedido(pedido, p);
            int qtd = instancia.quantidadeDoItemDoPedido(pedido, p);
            if (solucao.demandaPorItem(item) + qtd > solucao.ofertaPorItem(item)) {
                precisaDeCorredores = true;
                break;
            }
        }

        if (!precisaDeCorredores) {
            int corredores = solucao.quantidadeCorredores();
            double novoObj = corredores == 0 ? 0.0 : (double) novoTotal / corredores;
            boolean viavel = novoTotal >= instancia.lb();
            return new Movimento(TipoMovimento.ADICIONAR, pedido, -1, deltaUnidades, 0, novoObj, viavel);
        }

        // Simulação temporária sem alocar novos vetores
        int corredoresAntes = solucao.quantidadeCorredores();
        solucao.adicionarPedido(pedido);

        int qtdAdicionados = 0;
        boolean viavel = true;
        while (existeDeficitLocal(solucao)) {
            int c = selecionarMelhorCorredorLocal(solucao);
            if (c < 0) {
                viavel = false;
                break;
            }
            solucao.adicionarCorredor(c);
            corredoresAdicionadosAuxiliar[qtdAdicionados++] = c;
        }

        double novoObj = 0.0;
        int deltaCorredores = 0;
        if (viavel && novoTotal >= instancia.lb() && novoTotal <= instancia.ub()) {
            deltaCorredores = solucao.quantidadeCorredores() - corredoresAntes;
            novoObj = solucao.objetivo();
        } else {
            viavel = false;
        }

        // Restauração exata do estado anterior
        for (int i = 0; i < qtdAdicionados; i++) {
            solucao.removerCorredor(corredoresAdicionadosAuxiliar[i]);
        }
        solucao.removerPedido(pedido);

        return new Movimento(TipoMovimento.ADICIONAR, pedido, -1, deltaUnidades, deltaCorredores, novoObj, viavel);
    }

    /**
     * Avalia incrementalmente o impacto de remover um pedido da solução.
     *
     * @param solucao solução atual
     * @param pedido  pedido a ser retirado
     * @return movimento avaliado
     */
    public Movimento avaliarRemover(Solucao solucao, int pedido) {
        validarSolucao(solucao);
        if (!solucao.pedidoSelecionado(pedido)) {
            return Movimento.inviavel(TipoMovimento.REMOVER, -1, pedido, solucao.objetivo());
        }

        int deltaUnidades = -instancia.totalPorPedido(pedido);
        int novoTotal = solucao.totalUnidades() + deltaUnidades;
        if (novoTotal < instancia.lb()) {
            return Movimento.inviavel(TipoMovimento.REMOVER, -1, pedido, solucao.objetivo());
        }

        int corredoresAntes = solucao.quantidadeCorredores();
        solucao.removerPedido(pedido);

        // Identifica temporariamente corredores que se tornam redundantes
        int qtdRemovidos = 0;
        boolean removeu;
        do {
            removeu = false;
            int totalCorredores = instancia.numeroDeCorredores();
            for (int c = 0; c < totalCorredores; c++) {
                if (!solucao.corredorVisitado(c)) {
                    continue;
                }
                solucao.removerCorredor(c);
                if (remocaoQuebraCoberturaLocal(solucao, c)) {
                    solucao.adicionarCorredor(c);
                } else {
                    corredoresRemovidosAuxiliar[qtdRemovidos++] = c;
                    removeu = true;
                }
            }
        } while (removeu);

        double novoObj = solucao.objetivo();
        boolean viavel = solucao.viavel();
        int deltaCorredores = solucao.quantidadeCorredores() - corredoresAntes;

        // Reverte as alterações para manter o estado original
        for (int i = qtdRemovidos - 1; i >= 0; i--) {
            solucao.adicionarCorredor(corredoresRemovidosAuxiliar[i]);
        }
        solucao.adicionarPedido(pedido);

        return new Movimento(TipoMovimento.REMOVER, -1, pedido, deltaUnidades, deltaCorredores, novoObj, viavel);
    }

    /**
     * Avalia incrementalmente o impacto de trocar um pedido da wave por outro de fora.
     *
     * @param solucao     solução atual
     * @param pedidoSai   pedido a ser retirado
     * @param pedidoEntra pedido a ser inserido
     * @return movimento avaliado
     */
    public Movimento avaliarTrocar(Solucao solucao, int pedidoSai, int pedidoEntra) {
        validarSolucao(solucao);
        if (!solucao.pedidoSelecionado(pedidoSai) || solucao.pedidoSelecionado(pedidoEntra)) {
            return Movimento.inviavel(TipoMovimento.TROCAR, pedidoEntra, pedidoSai, solucao.objetivo());
        }

        int deltaUnidades = instancia.totalPorPedido(pedidoEntra) - instancia.totalPorPedido(pedidoSai);
        int novoTotal = solucao.totalUnidades() + deltaUnidades;
        if (novoTotal < instancia.lb() || novoTotal > instancia.ub()) {
            return Movimento.inviavel(TipoMovimento.TROCAR, pedidoEntra, pedidoSai, solucao.objetivo());
        }

        int corredoresAntes = solucao.quantidadeCorredores();
        solucao.removerPedido(pedidoSai);
        solucao.adicionarPedido(pedidoEntra);

        int qtdAdicionados = 0;
        boolean viavel = true;
        while (existeDeficitLocal(solucao)) {
            int c = selecionarMelhorCorredorLocal(solucao);
            if (c < 0) {
                viavel = false;
                break;
            }
            solucao.adicionarCorredor(c);
            corredoresAdicionadosAuxiliar[qtdAdicionados++] = c;
        }

        int qtdRemovidos = 0;
        if (viavel) {
            boolean removeu;
            do {
                removeu = false;
                int totalCorredores = instancia.numeroDeCorredores();
                for (int c = 0; c < totalCorredores; c++) {
                    if (!solucao.corredorVisitado(c)) {
                        continue;
                    }
                    solucao.removerCorredor(c);
                    if (remocaoQuebraCoberturaLocal(solucao, c)) {
                        solucao.adicionarCorredor(c);
                    } else {
                        corredoresRemovidosAuxiliar[qtdRemovidos++] = c;
                        removeu = true;
                    }
                }
            } while (removeu);
        }

        double novoObj = viavel ? solucao.objetivo() : 0.0;
        int deltaCorredores = viavel ? (solucao.quantidadeCorredores() - corredoresAntes) : 0;
        boolean finalViavel = viavel && solucao.viavel();

        // Restauração estrita na ordem inversa
        for (int i = qtdRemovidos - 1; i >= 0; i--) {
            solucao.adicionarCorredor(corredoresRemovidosAuxiliar[i]);
        }
        for (int i = 0; i < qtdAdicionados; i++) {
            solucao.removerCorredor(corredoresAdicionadosAuxiliar[i]);
        }
        solucao.removerPedido(pedidoEntra);
        solucao.adicionarPedido(pedidoSai);

        return new Movimento(
                TipoMovimento.TROCAR, pedidoEntra, pedidoSai, deltaUnidades, deltaCorredores, novoObj, finalViavel);
    }

    private boolean existeDeficitLocal(Solucao solucao) {
        for (int item = 0; item < instancia.nItens(); item++) {
            if (solucao.demandaPorItem(item) > solucao.ofertaPorItem(item)) {
                return true;
            }
        }
        return false;
    }

    private int selecionarMelhorCorredorLocal(Solucao solucao) {
        int melhor = -1;
        int melhorPontuacao = 0;
        for (int item = 0; item < instancia.nItens(); item++) {
            if (solucao.demandaPorItem(item) <= solucao.ofertaPorItem(item)) {
                continue;
            }
            int qtdCorredores = instancia.quantidadeDeCorredoresComItem(item);
            for (int pos = 0; pos < qtdCorredores; pos++) {
                int c = instancia.corredorComItem(item, pos);
                if (solucao.corredorVisitado(c)) {
                    continue;
                }
                int pts = cobertura.pontuarCorredor(c, solucao);
                if (pts > melhorPontuacao || (pts == melhorPontuacao && pts > 0 && (melhor < 0 || c < melhor))) {
                    melhor = c;
                    melhorPontuacao = pts;
                }
            }
        }
        return melhor;
    }

    private boolean remocaoQuebraCoberturaLocal(Solucao solucao, int corredor) {
        int qtdItens = instancia.quantidadeDeItensDoCorredor(corredor);
        for (int p = 0; p < qtdItens; p++) {
            int item = instancia.itemDoCorredor(corredor, p);
            if (solucao.demandaPorItem(item) > solucao.ofertaPorItem(item)) {
                return true;
            }
        }
        return false;
    }

    private void validarSolucao(Solucao solucao) {
        if (solucao == null) {
            throw new IllegalArgumentException("A solução não pode ser nula.");
        }
        if (solucao.instancia() != instancia) {
            throw new IllegalArgumentException("A solução não pertence à mesma instância da busca local.");
        }
    }
}
