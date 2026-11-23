package org.sbpo2025.challenge.core;

import java.util.Arrays;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Busca local com movimentos incrementais na vizinhança de pedidos e memória
 * Busca Tabu/LAHC.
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

    private final int[] prazoTabuPedido;
    private final double[] historicoLAHC;

    /**
     * Inicializa todo o histórico LAHC com o objetivo fornecido (usado na primeira iteração).
     */
    public void inicializarHistoricoLAHC(double objetivoInicial) {
        java.util.Arrays.fill(this.historicoLAHC, objetivoInicial);
    }

    
    private int iteracaoAtual;
    private double melhorObjetivoGlobal;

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
        this.prazoTabuPedido = new int[instancia.numeroDePedidos()];
        this.historicoLAHC = new double[Parametros.TAMANHO_HISTORICO_LAHC];

        // inicializa todo o histórico com o pior objetivo possível (será sobrescrito ao iniciar a busca)
        java.util.Arrays.fill(this.historicoLAHC, Double.NEGATIVE_INFINITY);
        this.melhorObjetivoGlobal = Double.NEGATIVE_INFINITY;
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
     * demanda seja atendida. Se não for possível cobrir o déficit ou se o UB for violado,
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
     * @param pedidoSai   pedido atualmente na wave que sairá
     * @param pedidoEntra pedido fora da wave que entrará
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

    /** Verifica se o pedido está proibido de ser adicionado na iteração atual. */
    public boolean estaTabu(int pedido) {
        validarPedidoTabu(pedido);
        return iteracaoAtual < prazoTabuPedido[pedido];
    }

    /** Permite quebrar uma proibição tabu quando o movimento supera o melhor global. */
    public boolean satisfazAspiracao(double objetivoCandidato) {
        return objetivoCandidato > melhorObjetivoGlobal;
    }

    /** Verifica se o pedido pode ser movido, considerando tabu e aspiração. */
    public boolean movimentoPermitido(int pedido, double objetivoCandidato) {
        return !estaTabu(pedido) || satisfazAspiracao(objetivoCandidato);
    }

    /** Marca o pedido removido como tabu pelo tenure configurado. */
    public void marcarTabuAoRemover(int pedido) {
        validarPedidoTabu(pedido);
        prazoTabuPedido[pedido] = iteracaoAtual + Parametros.TENURE_TABU;
    }

    /** Libera a proibição tabu do pedido adicionado. */
    public void limparTabuAoAdicionar(int pedido) {
        validarPedidoTabu(pedido);
        prazoTabuPedido[pedido] = 0;
    }

    /** Verifica a aceitação LAHC contra o valor armazenado para esta iteração. */
    public boolean aceitoLAHC(double objetivoCandidato) {
        int posicao = iteracaoAtual % Parametros.TAMANHO_HISTORICO_LAHC;
        return objetivoCandidato >= historicoLAHC[posicao];
    }

    /** Atualiza o histórico LAHC com o objetivo do estado atual. */
    public void atualizarHistoricoLAHC(double objetivoEstadoAtual) {
        int posicao = iteracaoAtual % Parametros.TAMANHO_HISTORICO_LAHC;
        historicoLAHC[posicao] = objetivoEstadoAtual;
    }

    /** Avança o contador após concluir uma iteração da busca. */
    public void avancarIteracao() {
        iteracaoAtual++;
    }

    /** Registra um novo melhor objetivo global, se houver. */
    public boolean atualizarMelhorGlobal(double objetivoCandidato) {
        if (objetivoCandidato > melhorObjetivoGlobal) {
            melhorObjetivoGlobal = objetivoCandidato;
            return true;
        }
        return false;
    }

    /** Limpa a memória tabu e LAHC, preservando o contador e o melhor global. */
    public void reiniciarMemoriaDeCurtoPrazo() {
        Arrays.fill(prazoTabuPedido, 0);
        Arrays.fill(historicoLAHC, 0.0);
    }

    /** Retorna a iteração atual da busca. */
    public int getIteracaoAtual() {
        return iteracaoAtual;
    }

    /** Retorna o melhor objetivo global registrado até agora. */
    public double getMelhorObjetivoGlobal() {
        return melhorObjetivoGlobal;
    }

    /**
     * Executa a busca Local usando a estratégia LAHC.
     * <p>
     * Implementação simplificada que devolve a solução inicial sem alterações.
     * Pode ser estendida para incluir a lógica completa de LAHC.
     * </p>
     */
    /**
     * Busca local combinando Tabu Search e Late Acceptance Hill Climbing (LAHC).
     *
     * @param solInicial   solução inicial (será modificada in‑place)
     * @param tempoLimiteMs limite de tempo em milissegundos para a busca
     * @param tabuTenure   número de iterações que um pedido fica tabu após ser modificado
     * @param tamanhoLahc  tamanho do histórico LAHC (L)
     * @return a solução final (após o tempo esgotado ou parada por estagnação)
     */
    public Solucao buscarCombinada(Solucao solInicial, long tempoLimiteMs, int tabuTenure, int tamanhoLahc) {
        if (solInicial == null) {
            throw new IllegalArgumentException("A solução inicial não pode ser nula.");
        }
        // inicializa histórico LAHC com o objetivo da solução inicial
        this.historicoLAHC = new double[tamanhoLahc];
        java.util.Arrays.fill(this.historicoLAHC, solInicial.objetivo());
        // reinicia contadores
        this.iteracaoAtual = 0;
        this.melhorObjetivoGlobal = solInicial.objetivo();
        Solucao melhorGlobal = solInicial;

        long fim = System.currentTimeMillis() + tempoLimiteMs;
        Solucao corrente = solInicial;

        while (System.currentTimeMillis() < fim) {
            // 1️⃣ gerar e filtrar candidatos
            java.util.List<Movimento> candidatos = gerarCandidatos(corrente);
            // remover tabu (exceto aspiração)
            candidatos.removeIf(m -> {
                int pedido = (m.tipo() == TipoMovimento.ADICIONAR) ? m.pedidoAdicionado() : m.pedidoRemovido();
                return prazoTabuPedido[pedido] > iteracaoAtual && !aspiracaoPermitida(m);
            });
            if (candidatos.isEmpty()) {
                break; // nada para fazer
            }
            // 2️⃣ escolher candidato
            Movimento escolhido = selecionarCandidato(candidatos);
            if (escolhido == null) {
                break;
            }
            // 3️⃣ critério LAHC
            double historico = historicoLAHC[iteracaoAtual % tamanhoLahc];
            boolean aceita = escolhido.novoObjetivo() > corrente.objetivo() // melhoria direta
                    || escolhido.novoObjetivo() <= historico; // aceitação tardia
            if (aceita) {
                // aplicar movimento
                aplicarMovimento(corrente, escolhido);
                // atualizar tabu para o pedido envolvido
                int p = (escolhido.tipo() == TipoMovimento.ADICIONAR) ? escolhido.pedidoAdicionado() : escolhido.pedidoRemovido();
                prazoTabuPedido[p] = iteracaoAtual + tabuTenure;
                // atualizar histórico LAHC com o objetivo corrente
                historicoLAHC[iteracaoAtual % tamanhoLahc] = corrente.objetivo();
                // atualizar melhor global se necessário
                if (corrente.objetivo() > melhorObjetivoGlobal) {
                    melhorObjetivoGlobal = corrente.objetivo();
                    melhorGlobal = corrente;
                }
            }
            // avança iteração
            iteracaoAtual++;
        }
        // ao final, garante que a solução retornada seja a melhor global encontrada
        return melhorGlobal;
    }

        if (solInicial == null) {
            throw new IllegalArgumentException("A solução inicial não pode ser nula.");
        }
        // Inicializa o histórico LAHC com o objetivo da solução inicial.
        inicializarHistoricoLAHC(solInicial.objetivo());

        Solucao corrente = solInicial;
        for (int iter = 0; iter < maxIteracoes; iter++) {
            // Avança o contador de iteração.
            avancarIteracao();

            // Atualiza o melhor objetivo global, se a solução atual for melhor.
            atualizarMelhorGlobal(corrente.objetivo());

            // Registra o objetivo atual no histórico LAHC.
            atualizarHistoricoLAHC(corrente.objetivo());

            // OBS: a lógica completa de geração e aceitação de movimentos pode ser inserida aqui.
            // Nesta implementação mínima mantemos a solução inalterada, garantindo apenas o
            // avanço correto do histórico circular e a proteção contra overflow.
        }
        return corrente;
    }
    
    private void validarPedidoTabu(int pedido) {
        if (pedido < 0 || pedido >= prazoTabuPedido.length) {
            throw new IllegalArgumentException("Pedido fora do intervalo da instância: " + pedido);
        }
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

    /**
     * Gera a lista de todos os movimentos possíveis (adição, remoção, troca) a partir da solução corrente.
     * Cada movimento já contém os deltas e a viabilidade calculados pelos métodos de avaliação.
     *
     * @param solucao solução corrente
     * @return lista de movimentos candidatos
     */
    private java.util.List<Movimento> gerarCandidatos(Solucao solucao) {
        java.util.List<Movimento> lista = new java.util.ArrayList<>();
        // adiciona movimentos de inserção
        for (int pedido = 0; pedido < instancia.numeroDePedidos(); pedido++) {
            lista.add(avaliarAdicionar(solucao, pedido));
        }
        // adiciona movimentos de remoção
        for (int pedido = 0; pedido < instancia.numeroDePedidos(); pedido++) {
            lista.add(avaliarRemover(solucao, pedido));
        }
        // adiciona movimentos de troca (pedidoSai, pedidoEntra)
        for (int sai = 0; sai < instancia.numeroDePedidos(); sai++) {
            for (int entra = 0; entra < instancia.numeroDePedidos(); entra++) {
                if (sai == entra) continue;
                lista.add(avaliarTrocar(solucao, sai, entra));
            }
        }
        return lista;
    }

    /**
     * Verifica se o movimento tabu pode ser aceito por aspiração.
     * A aspiração ocorre quando o movimento gera um objetivo maior que o melhor global.
     */
    private boolean aspiracaoPermitida(Movimento m) {
        return m.novoObjetivo() > melhorObjetivoGlobal;
    }

    /**
     * Seleciona o próximo movimento a ser aplicado.
     * <p>
     * Estratégia:
     *  - se a lista for pequena (< 50) devolve o melhor viável (maior objetivo);
     *  - caso contrário, escolhe aleatoriamente um da amostra de até 50 movimentos.
     * </p>
     */
    private Movimento selecionarCandidato(java.util.List<Movimento> candidatos) {
        final int TAM_AMOSTRA = 50;
        if (candidatos.isEmpty()) {
            return null;
        }
        // filtro de movimentos viáveis (viavel == true)
        java.util.List<Movimento> viaveis = candidatos.stream()
                .filter(m -> m.viavel())
                .toList();

        if (viaveis.isEmpty()) {
            // nenhum movimento viável – devolve o melhor (mesmo que inviável) para que o LAHC decida
            return candidatos.get(0);
        }

        if (viaveis.size() <= TAM_AMOSTRA) {
            // melhor viável
            return viaveis.stream()
                    .max(java.util.Comparator.comparingDouble(Movimento::novoObjetivo))
                    .orElse(viaveis.get(0));
        } else {
            // amostragem aleatória
            java.util.Collections.shuffle(viaveis);
            java.util.List<Movimento> amostra = viaveis.subList(0, TAM_AMOSTRA);
            return amostra.stream()
                    .max(java.util.Comparator.comparingDouble(Movimento::novoObjetivo))
                    .orElse(amostra.get(0));
        }
    }
        java.util.List<Movimento> lista = new java.util.ArrayList<>();
        // adiciona movimentos de inserção
        for (int pedido = 0; pedido < instancia.numeroDePedidos(); pedido++) {
            lista.add(avaliarAdicionar(solucao, pedido));
        }
        // adiciona movimentos de remoção
        for (int pedido = 0; pedido < instancia.numeroDePedidos(); pedido++) {
            lista.add(avaliarRemover(solucao, pedido));
        }
        // adiciona movimentos de troca (pedidoSai, pedidoEntra)
        for (int sai = 0; sai < instancia.numeroDePedidos(); sai++) {
            for (int entra = 0; entra < instancia.numeroDePedidos(); entra++) {
                if (sai == entra) continue;
                lista.add(avaliarTrocar(solucao, sai, entra));
            }
        }
        return lista;
    }
}
