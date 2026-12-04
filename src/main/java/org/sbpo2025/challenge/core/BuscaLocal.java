package org.sbpo2025.challenge.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Busca local combinando Tabu Search e Late Acceptance Hill Climbing (LAHC).
 */
public class BuscaLocal {

    /** Tipos de movimentos explorados na vizinhança de pedidos. */
    public enum TipoMovimento {
        ADICIONAR, REMOVER, TROCAR
    }

    /** Resultado da avaliação incremental de um movimento sobre a solução. */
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

    private final int[] corredoresAdicionadosAuxiliar;
    private final int[] corredoresRemovidosAuxiliar;
    private final int[] prazoTabuPedido;
    private final int[] frequenciaSelecaoPedido;
    private final double[] historicoLAHC;
    private final Random random;

    private int iteracaoAtual;
    private int iteracoesSemMelhora;
    private double melhorObjetivoGlobal;

    /** Cria a busca local com cobertura padrão. */
    public BuscaLocal(Instancia instancia) {
        this(instancia, new CoberturaDeCorredores());
    }

    /** Cria a busca local com estratégia de cobertura customizada. */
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
        this.corredoresRemovidosAuxiliar   = new int[instancia.numeroDeCorredores()];
        this.prazoTabuPedido = new int[instancia.numeroDePedidos()];
        this.frequenciaSelecaoPedido = new int[instancia.numeroDePedidos()];
        this.historicoLAHC   = new double[Parametros.TAMANHO_HISTORICO_LAHC];
        this.random          = new Random(42);
        Arrays.fill(this.historicoLAHC, Double.NEGATIVE_INFINITY);
        this.melhorObjetivoGlobal = Double.NEGATIVE_INFINITY;
        this.iteracaoAtual        = 0;
        this.iteracoesSemMelhora  = 0;
    }

    public Instancia instancia() { return instancia; }
    public CoberturaDeCorredores cobertura() { return cobertura; }
    public int getIteracaoAtual() { return iteracaoAtual; }
    public double getMelhorObjetivoGlobal() { return melhorObjetivoGlobal; }
    public int getIteracoesSemMelhora() { return iteracoesSemMelhora; }

    /** Aplica o movimento previamente avaliado sobre a solução. */
    public boolean aplicarMovimento(Solucao solucao, Movimento movimento) {
        if (solucao == null)   throw new IllegalArgumentException("A solução não pode ser nula.");
        if (movimento == null) throw new IllegalArgumentException("O movimento não pode ser nulo.");
        if (!movimento.viavel()) return false;
        boolean aplicado = switch (movimento.tipo()) {
            case ADICIONAR -> adicionarPedido(solucao, movimento.pedidoAdicionado());
            case REMOVER   -> removerPedido(solucao, movimento.pedidoRemovido());
            case TROCAR    -> trocarPedido(solucao, movimento.pedidoRemovido(), movimento.pedidoAdicionado());
        };
        if (aplicado && movimento.pedidoAdicionado() >= 0) {
            frequenciaSelecaoPedido[movimento.pedidoAdicionado()]++;
        }
        return aplicado;
    }

    /** Adiciona um pedido à solução, respeitando UB e cobertura. */
    public boolean adicionarPedido(Solucao solucao, int pedido) {
        validarSolucao(solucao);
        if (solucao.pedidoSelecionado(pedido)) return false;
        int novoTotal = solucao.totalUnidades() + instancia.totalPorPedido(pedido);
        if (novoTotal > instancia.ub()) return false;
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

    /** Remove um pedido da solução, respeitando LB. */
    public boolean removerPedido(Solucao solucao, int pedido) {
        validarSolucao(solucao);
        if (!solucao.pedidoSelecionado(pedido)) return false;
        int novoTotal = solucao.totalUnidades() - instancia.totalPorPedido(pedido);
        if (novoTotal < instancia.lb()) return false;
        solucao.removerPedido(pedido);
        cobertura.removerRedundantes(solucao);
        return true;
    }

    /** Troca um pedido dentro da solução por outro externo. */
    public boolean trocarPedido(Solucao solucao, int pedidoSai, int pedidoEntra) {
        validarSolucao(solucao);
        if (!solucao.pedidoSelecionado(pedidoSai) || solucao.pedidoSelecionado(pedidoEntra)) return false;
        int delta    = instancia.totalPorPedido(pedidoEntra) - instancia.totalPorPedido(pedidoSai);
        int novoTotal = solucao.totalUnidades() + delta;
        if (novoTotal < instancia.lb() || novoTotal > instancia.ub()) return false;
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

    /** Avalia (sem alterar a solução) o impacto de adicionar um pedido. */
    public Movimento avaliarAdicionar(Solucao solucao, int pedido) {
        validarSolucao(solucao);
        if (solucao.pedidoSelecionado(pedido)) {
            return Movimento.inviavel(TipoMovimento.ADICIONAR, pedido, -1, solucao.objetivo());
        }
        int deltaUnidades = instancia.totalPorPedido(pedido);
        int novoTotal     = solucao.totalUnidades() + deltaUnidades;
        if (novoTotal > instancia.ub()) {
            return Movimento.inviavel(TipoMovimento.ADICIONAR, pedido, -1, solucao.objetivo());
        }
        // Estima delta de corredores: se o pedido exige itens sem cobertura atual,
        // ao menos 1 novo corredor será necessário.
        int deltaCorredores = estimarDeltaCorredores(solucao, pedido);
        int corredoresEstimados = Math.max(1, solucao.quantidadeCorredores() + deltaCorredores);
        double novoObj = (double) novoTotal / corredoresEstimados;
        boolean viavel = novoTotal >= instancia.lb();
        return new Movimento(TipoMovimento.ADICIONAR, pedido, -1, deltaUnidades, deltaCorredores, novoObj, viavel);
    }

    /** Avalia (sem alterar a solução) o impacto de remover um pedido. */
    public Movimento avaliarRemover(Solucao solucao, int pedido) {
        validarSolucao(solucao);
        if (!solucao.pedidoSelecionado(pedido)) {
            return Movimento.inviavel(TipoMovimento.REMOVER, -1, pedido, solucao.objetivo());
        }
        int deltaUnidades = -instancia.totalPorPedido(pedido);
        int novoTotal     = solucao.totalUnidades() + deltaUnidades;
        if (novoTotal < instancia.lb()) {
            return Movimento.inviavel(TipoMovimento.REMOVER, -1, pedido, solucao.objetivo());
        }
        // Estima se a remoção do pedido torna algum corredor visitado redundante
        int corredoresLiberados = estimarCorredoresRemovidos(solucao, pedido);
        int novosCorredores = Math.max(1, solucao.quantidadeCorredores() - corredoresLiberados);
        double novoObj = (double) novoTotal / novosCorredores;
        return new Movimento(TipoMovimento.REMOVER, -1, pedido, deltaUnidades, -corredoresLiberados, novoObj, true);
    }

    /** Avalia (sem alterar a solução) o impacto de trocar dois pedidos. */
    public Movimento avaliarTrocar(Solucao solucao, int pedidoSai, int pedidoEntra) {
        validarSolucao(solucao);
        if (!solucao.pedidoSelecionado(pedidoSai) || solucao.pedidoSelecionado(pedidoEntra)) {
            return Movimento.inviavel(TipoMovimento.TROCAR, pedidoEntra, pedidoSai, solucao.objetivo());
        }
        int deltaUnidades = instancia.totalPorPedido(pedidoEntra) - instancia.totalPorPedido(pedidoSai);
        int novoTotal     = solucao.totalUnidades() + deltaUnidades;
        if (novoTotal < instancia.lb() || novoTotal > instancia.ub()) {
            return Movimento.inviavel(TipoMovimento.TROCAR, pedidoEntra, pedidoSai, solucao.objetivo());
        }
        // Estima saldo de corredores: corredores necessários pelo entrante menos corredores liberados pelo sainte
        int deltaCorredoresEntra = estimarDeltaCorredores(solucao, pedidoEntra);
        int corredoresLiberadosSai = estimarCorredoresRemovidos(solucao, pedidoSai);
        int deltaCorredores = Math.max(-solucao.quantidadeCorredores() + 1, deltaCorredoresEntra - corredoresLiberadosSai);
        int corredoresEstimados = Math.max(1, solucao.quantidadeCorredores() + deltaCorredores);
        double novoObj = (double) novoTotal / corredoresEstimados;
        return new Movimento(TipoMovimento.TROCAR, pedidoEntra, pedidoSai, deltaUnidades, deltaCorredores, novoObj, true);
    }

    /**
     * Estima quantos corredores visitados se tornariam redundantes se o pedido informado
     * fosse removido da solução.
     */
    public int estimarCorredoresRemovidos(Solucao solucao, int pedido) {
        int quantidadeDeItens = instancia.quantidadeDeItensDoPedido(pedido);
        int numCandidatos = 0;

        for (int pos = 0; pos < quantidadeDeItens; pos++) {
            int item = instancia.itemDoPedido(pedido, pos);
            int qtdCorredoresComItem = instancia.quantidadeDeCorredoresComItem(item);
            for (int k = 0; k < qtdCorredoresComItem; k++) {
                int corredor = instancia.corredorComItem(item, k);
                if (solucao.corredorVisitado(corredor)) {
                    boolean jaAdicionado = false;
                    for (int m = 0; m < numCandidatos; m++) {
                        if (corredoresRemovidosAuxiliar[m] == corredor) {
                            jaAdicionado = true;
                            break;
                        }
                    }
                    if (!jaAdicionado) {
                        corredoresRemovidosAuxiliar[numCandidatos++] = corredor;
                    }
                }
            }
        }

        int corredoresLiberados = 0;
        for (int cIdx = 0; cIdx < numCandidatos; cIdx++) {
            int corredor = corredoresRemovidosAuxiliar[cIdx];
            if (podeRemoverCorredorComPedidoRemovido(solucao, corredor, pedido)) {
                corredoresLiberados++;
            }
        }
        return corredoresLiberados;
    }

    private boolean podeRemoverCorredorComPedidoRemovido(Solucao solucao, int corredor, int pedidoRemovido) {
        int qtdItensCorredor = instancia.quantidadeDeItensDoCorredor(corredor);
        for (int pos = 0; pos < qtdItensCorredor; pos++) {
            int item = instancia.itemDoCorredor(corredor, pos);
            int ofertaAposRemoverCorredor = solucao.ofertaPorItem(item) - instancia.quantidadeDoItemDoCorredor(corredor, pos);
            int demandaAposRemoverPedido = solucao.demandaPorItem(item) - quantidadeDoItemNoPedido(pedidoRemovido, item);

            if (ofertaAposRemoverCorredor < demandaAposRemoverPedido) {
                return false;
            }
        }
        return true;
    }

    private int quantidadeDoItemNoPedido(int pedido, int item) {
        int qtdItens = instancia.quantidadeDeItensDoPedido(pedido);
        for (int pos = 0; pos < qtdItens; pos++) {
            if (instancia.itemDoPedido(pedido, pos) == item) {
                return instancia.quantidadeDoItemDoPedido(pedido, pos);
            }
        }
        return 0;
    }

    /**
     * Tenta adicionar pedidos cujo estoque já esteja completamente suprido
     * pelos corredores atualmente visitados, sem abrir nenhum corredor adicional.
     */
    public boolean saturarCorredoresAbertos(Solucao solucao) {
        validarSolucao(solucao);
        int espacoRestante = instancia.ub() - solucao.totalUnidades();
        if (espacoRestante <= 0) {
            return false;
        }

        boolean adicionouAlgum = false;
        int nPedidos = instancia.numeroDePedidos();
        for (int p = 0; p < nPedidos && solucao.totalUnidades() < instancia.ub(); p++) {
            if (solucao.pedidoSelecionado(p)) {
                continue;
            }
            int totalPedido = instancia.totalPorPedido(p);
            if (totalPedido > (instancia.ub() - solucao.totalUnidades())) {
                continue;
            }
            if (estimarDeltaCorredores(solucao, p) == 0) {
                if (adicionarPedido(solucao, p)) {
                    adicionouAlgum = true;
                }
            }
        }
        if (adicionouAlgum) {
            cobertura.removerRedundantes(solucao);
        }
        return adicionouAlgum;
    }

    /**
     * Estima quantos corredores adicionais serão necessários para cobrir
     * os itens de um pedido que ainda não têm oferta suficiente na solução atual.
     *
     * <p>A estimativa é conservadora: retorna 1 se qualquer item do pedido
     * apresentar déficit de cobertura, e 0 caso todos os itens já estejam cobertos.
     * Isso evita a subestimação sistemática do denominador no cálculo do objetivo.
     *
     * @param solucao solução atual
     * @param pedido  pedido a avaliar
     * @return 0 se todos os itens já estão cobertos, 1 caso contrário
     */
    private int estimarDeltaCorredores(Solucao solucao, int pedido) {
        int quantidadeDeItens = instancia.quantidadeDeItensDoPedido(pedido);
        for (int pos = 0; pos < quantidadeDeItens; pos++) {
            int item     = instancia.itemDoPedido(pedido, pos);
            int demanda  = instancia.quantidadeDoItemDoPedido(pedido, pos);
            int folga    = Math.max(0, solucao.ofertaPorItem(item) - solucao.demandaPorItem(item));
            if (demanda > folga) {
                return 1; // ao menos 1 corredor novo será necessário
            }
        }
        return 0; // todos os itens já cobertos pela folga atual
    }

    // -------------------------------------------------------------------------
    // Memória tabu e LAHC
    // -------------------------------------------------------------------------

    public boolean estaTabu(int pedido) {
        validarPedidoTabu(pedido);
        return iteracaoAtual < prazoTabuPedido[pedido];
    }

    public boolean aspiracaoPermitida(Movimento m) {
        return m.novoObjetivo() > melhorObjetivoGlobal;
    }

    public boolean satisfazAspiracao(double objetivo) {
        return objetivo > melhorObjetivoGlobal;
    }

    public boolean movimentoPermitido(int pedido, double objetivo) {
        return !estaTabu(pedido) || satisfazAspiracao(objetivo);
    }

    public void marcarTabuAoRemover(int pedido) {
        validarPedidoTabu(pedido);
        prazoTabuPedido[pedido] = iteracaoAtual + Parametros.TENURE_TABU;
    }

    public void limparTabuAoAdicionar(int pedido) {
        validarPedidoTabu(pedido);
        prazoTabuPedido[pedido] = 0;
    }

    public boolean aceitoLAHC(double objetivo) {
        int pos = iteracaoAtual % Parametros.TAMANHO_HISTORICO_LAHC;
        return objetivo >= historicoLAHC[pos];
    }

    public void atualizarHistoricoLAHC(double objetivo) {
        int pos = iteracaoAtual % Parametros.TAMANHO_HISTORICO_LAHC;
        historicoLAHC[pos] = objetivo;
    }

    public void inicializarHistoricoLAHC(double objetivoInicial) {
        Arrays.fill(this.historicoLAHC, objetivoInicial);
    }

    public void avancarIteracao() {
        iteracaoAtual++;
    }

    public boolean atualizarMelhorGlobal(double objetivo) {
        if (objetivo > melhorObjetivoGlobal) {
            melhorObjetivoGlobal = objetivo;
            iteracoesSemMelhora  = 0;
            return true;
        }
        return false;
    }

    public void reiniciarMemoriaDeCurtoPrazo() {
        Arrays.fill(prazoTabuPedido, 0);
        Arrays.fill(historicoLAHC, 0.0);
    }

    /**
     * Ponto de entrada compatível com o teste JUnit existente.
     * Delega para buscarCombinada com parâmetros padrão.
     */
    public Solucao executarLAHC(Solucao solInicial, long tempoLimiteMs) {
        return buscarCombinada(solInicial, tempoLimiteMs,
                Parametros.TENURE_TABU, Parametros.TAMANHO_HISTORICO_LAHC);
    }

    /**
     * Busca local combinada Tabu + LAHC.
     *
     * @param solInicial    solução inicial
     * @param tempoLimiteMs limite de tempo em milissegundos
     * @param tabuTenure    iterações que um pedido fica tabu
     * @param tamanhoLahc   tamanho do histórico LAHC (ignorado; usa o já alocado)
     * @return melhor solução encontrada
     */
    public Solucao buscarCombinada(Solucao solInicial, long tempoLimiteMs,
                                   int tabuTenure, int tamanhoLahc) {
        if (solInicial == null) {
            throw new IllegalArgumentException("Solução inicial nula.");
        }
        Solucao corrente     = solInicial;
        cobertura.podarCorredoresIneficientes(corrente);
        saturarCorredoresAbertos(corrente);
        cobertura.podarCorredoresIneficientes(corrente);
        Solucao melhorGlobal = corrente.copiar();
        this.iteracaoAtual        = 0;
        this.iteracoesSemMelhora  = 0;
        this.melhorObjetivoGlobal = corrente.objetivo();
        Arrays.fill(this.historicoLAHC, corrente.objetivo());

        long fim = System.currentTimeMillis() + tempoLimiteMs;
        while (System.currentTimeMillis() < fim) {
            // 1. Gera candidatos e filtra os tabu (exceto aspiração)
            List<Movimento> candidatos = gerarCandidatos(corrente);
            candidatos.removeIf(m -> {
                boolean tabu = switch (m.tipo()) {
                    case ADICIONAR -> estaTabu(m.pedidoAdicionado());
                    case REMOVER   -> estaTabu(m.pedidoRemovido());
                    case TROCAR    -> estaTabu(m.pedidoAdicionado()) || estaTabu(m.pedidoRemovido());
                };
                return tabu && !aspiracaoPermitida(m);
            });
            if (candidatos.isEmpty()) break;

            // 2. Escolhe o melhor candidato viável
            Movimento escolhido = selecionarCandidato(candidatos);
            if (escolhido == null) break;

            // 3. Critério de aceitação LAHC
            double historico = historicoLAHC[iteracaoAtual % historicoLAHC.length];
            boolean aceita   = escolhido.novoObjetivo() > corrente.objetivo()
                            || escolhido.novoObjetivo() >= historico;

            if (aceita) {
                boolean aplicado = aplicarMovimento(corrente, escolhido);
                if (aplicado) {
                    saturarCorredoresAbertos(corrente);
                    // Atualiza memória tabu
                    switch (escolhido.tipo()) {
                        case ADICIONAR -> prazoTabuPedido[escolhido.pedidoAdicionado()] = iteracaoAtual + tabuTenure;
                        case REMOVER   -> prazoTabuPedido[escolhido.pedidoRemovido()]   = iteracaoAtual + tabuTenure;
                        case TROCAR    -> {
                            prazoTabuPedido[escolhido.pedidoAdicionado()] = iteracaoAtual + tabuTenure;
                            prazoTabuPedido[escolhido.pedidoRemovido()]   = iteracaoAtual + tabuTenure;
                        }
                    }
                }
            }

            // 4. Atualiza histórico LAHC com o estado atual
            historicoLAHC[iteracaoAtual % historicoLAHC.length] = corrente.objetivo();

            // 5. Atualiza melhor global (e zera contador se houver melhora)
            if (corrente.objetivo() > melhorObjetivoGlobal) {
                melhorObjetivoGlobal = corrente.objetivo();
                melhorGlobal         = corrente.copiar();
                iteracoesSemMelhora  = 0;
            } else {
                iteracoesSemMelhora++;
            }

            // 6. Perturbação por estagnação
            if (iteracoesSemMelhora >= Parametros.ITERACOES_SEM_MELHORA) {
                perturbar(corrente, melhorGlobal);
                iteracoesSemMelhora = 0;
                reiniciarMemoriaDeCurtoPrazo();
                Arrays.fill(historicoLAHC, corrente.objetivo());
            }

            // 7. Log periódico (controlado pela flag Parametros.LOG_METRICAS)
            if (Parametros.LOG_METRICAS && iteracaoAtual % Parametros.INTERVALO_LOG_METRICAS == 0) {
                System.err.println("[BuscaLocal] it=" + iteracaoAtual
                        + " obj=" + corrente.objetivo()
                        + " melhor=" + melhorObjetivoGlobal
                        + " semMelhora=" + iteracoesSemMelhora);
            }
            iteracaoAtual++;
        }
        cobertura.podarCorredoresIneficientes(melhorGlobal);
        saturarCorredoresAbertos(melhorGlobal);
        cobertura.podarCorredoresIneficientes(melhorGlobal);
        return melhorGlobal;
    }

    /**
     * Perturba a solução corrente para escapar de estagnação.
     *
     * <p>Estratégia: reinicia a partir da melhor solução global e aplica uma
     * perturbação — remove aleatoriamente pedidos selecionados e tenta adicionar
     * pedidos de fora em ordem aleatória, respeitando LB/UB e cobertura.
     * Caso a perturbação gere uma solução inviável, restaura o melhor global.
     *
     * @param corrente     solução a ser perturbada (modificada in-place)
     * @param melhorGlobal melhor solução global encontrada até agora (preservada)
     */
    public void perturbar(Solucao corrente, Solucao melhorGlobal) {
        validarSolucao(corrente);
        validarSolucao(melhorGlobal);

        // Clona estado do melhorGlobal para restaurar em caso de inviabilidade
        Solucao backup = melhorGlobal.copiar();

        // Repõe a solução corrente com uma cópia independente de melhorGlobal.
        // É necessário sincronizar pedidos E corredores para manter consistência
        // dos vetores de oferta acumulada antes de chamar completar().
        int n = instancia.numeroDePedidos();
        for (int p = 0; p < n; p++) {
            boolean emCorrente = corrente.pedidoSelecionado(p);
            boolean emMelhor   = backup.pedidoSelecionado(p);
            if (emCorrente && !emMelhor) {
                corrente.removerPedido(p);
            } else if (!emCorrente && emMelhor) {
                corrente.adicionarPedido(p);
            }
        }
        // Sincroniza corredores: remove os que não estão no backup e adiciona os que estão
        int nCorredores = instancia.numeroDeCorredores();
        for (int c = 0; c < nCorredores; c++) {
            boolean emCorrente = corrente.corredorVisitado(c);
            boolean emBackup   = backup.corredorVisitado(c);
            if (emCorrente && !emBackup) {
                corrente.removerCorredor(c);
            } else if (!emCorrente && emBackup) {
                corrente.adicionarCorredor(c);
            }
        }
        cobertura.completar(corrente);
        cobertura.removerRedundantes(corrente);

        // Estratégia A (50% das vezes): Fechamento forçado do corredor menos produtivo
        if (corrente.quantidadeCorredores() > 1 && random.nextBoolean()) {
            int piorCorredor = identificarCorredorMenosProdutivo(corrente);
            if (piorCorredor >= 0) {
                removerPedidosDependentesDoCorredor(corrente, piorCorredor);
                if (corrente.corredorVisitado(piorCorredor)) {
                    corrente.removerCorredor(piorCorredor);
                }
                cobertura.completar(corrente);
                cobertura.removerRedundantes(corrente);
                saturarCorredoresAbertos(corrente);
            }
        }

        // Estratégia B: Se ainda não atingiu viabilidade ou na outra metade das vezes, perturbação por amostragem
        if (!corrente.viavel() || random.nextBoolean()) {
            // Coleta pedidos selecionados e não-selecionados
            List<Integer> selecionados    = new ArrayList<>();
            List<Integer> naoSelecionados = new ArrayList<>();
            for (int p = 0; p < n; p++) {
                if (corrente.pedidoSelecionado(p)) selecionados.add(p);
                else                                naoSelecionados.add(p);
            }

            // Remove pedidos selecionados (respeitando LB)
            Collections.shuffle(selecionados, random);
            int qtdRemover = Math.max(1, selecionados.size() / 5);
            int removidos = 0;
            for (int p : selecionados) {
                if (removidos >= qtdRemover) break;
                if (removerPedido(corrente, p)) {
                    removidos++;
                }
            }

            // Tenta adicionar pedidos externos em ordem aleatória
            Collections.shuffle(naoSelecionados, random);
            for (int p : naoSelecionados) {
                adicionarPedido(corrente, p);
            }

            // Garante cobertura mínima após perturbação
            cobertura.completar(corrente);
            cobertura.removerRedundantes(corrente);
            saturarCorredoresAbertos(corrente);
        }

        // Se por alguma razão a solução resultante não for viável, restaura o backup viável
        if (!corrente.viavel()) {
            for (int p = 0; p < n; p++) {
                boolean emCorrente = corrente.pedidoSelecionado(p);
                boolean emBackup   = backup.pedidoSelecionado(p);
                if (emCorrente && !emBackup) {
                    corrente.removerPedido(p);
                } else if (!emCorrente && emBackup) {
                    corrente.adicionarPedido(p);
                }
            }
            cobertura.completar(corrente);
            cobertura.removerRedundantes(corrente);
        }
    }

    private List<Movimento> gerarCandidatos(Solucao solucao) {
        List<Movimento> lista = new ArrayList<>();
        int n = instancia.numeroDePedidos();

        // Separa pedidos selecionados e não selecionados
        List<Integer> selecionados = new ArrayList<>();
        List<Integer> naoSelecionados = new ArrayList<>();
        for (int p = 0; p < n; p++) {
            if (solucao.pedidoSelecionado(p)) {
                selecionados.add(p);
            } else {
                naoSelecionados.add(p);
            }
        }

        // 1. Vizinhança ADICIONAR (somente pedidos não selecionados que cabem no UB)
        int limiteAdd = Math.min(naoSelecionados.size(), Parametros.MAX_VIZINHOS_ADICIONAR);
        if (naoSelecionados.size() > limiteAdd) {
            Collections.shuffle(naoSelecionados, random);
        }
        int avaliadosAdd = 0;
        for (int p : naoSelecionados) {
            if (avaliadosAdd >= limiteAdd) break;
            if (solucao.totalUnidades() + instancia.totalPorPedido(p) > instancia.ub()) {
                continue;
            }
            if (estaTabu(p)) {
                continue; // aspiração é testada em avaliar se necessário, mas tabu já poda
            }
            Movimento m = avaliarAdicionar(solucao, p);
            if (m.viavel()) {
                lista.add(m);
                avaliadosAdd++;
            }
        }

        // 2. Vizinhança REMOVER (somente pedidos selecionados que não violam LB)
        int limiteRem = Math.min(selecionados.size(), Parametros.MAX_VIZINHOS_REMOVER);
        if (selecionados.size() > limiteRem) {
            Collections.shuffle(selecionados, random);
        }
        int avaliadosRem = 0;
        for (int p : selecionados) {
            if (avaliadosRem >= limiteRem) break;
            if (solucao.totalUnidades() - instancia.totalPorPedido(p) < instancia.lb()) {
                continue;
            }
            if (estaTabu(p)) {
                continue;
            }
            Movimento m = avaliarRemover(solucao, p);
            if (m.viavel()) {
                lista.add(m);
                avaliadosRem++;
            }
        }

        // 3. Vizinhança TROCAR (amostragem restrita para evitar O(n²))
        int totalTrocas = 0;
        int limiteTrocas = Parametros.MAX_VIZINHOS_TROCAR;
        if (!selecionados.isEmpty() && !naoSelecionados.isEmpty()) {
            int tentativasPorSelecionado = Math.max(1, limiteTrocas / Math.max(1, selecionados.size()));
            for (int pSai : selecionados) {
                if (totalTrocas >= limiteTrocas) break;
                int pesoSai = instancia.totalPorPedido(pSai);

                for (int t = 0; t < tentativasPorSelecionado && totalTrocas < limiteTrocas; t++) {
                    int pEntra = naoSelecionados.get(random.nextInt(naoSelecionados.size()));
                    if (estaTabu(pSai) || estaTabu(pEntra)) {
                        continue;
                    }
                    int pesoEntra = instancia.totalPorPedido(pEntra);
                    int delta = pesoEntra - pesoSai;
                    int novoTotal = solucao.totalUnidades() + delta;
                    if (novoTotal < instancia.lb() || novoTotal > instancia.ub()) {
                        continue;
                    }
                    Movimento m = avaliarTrocar(solucao, pSai, pEntra);
                    if (m.viavel()) {
                        lista.add(m);
                        totalTrocas++;
                    }
                }
            }
        }

        return lista;
    }

    /** Seleciona o candidato viável com maior objetivo (com penalidade leve de frequência se em estagnação). */
    private Movimento selecionarCandidato(List<Movimento> candidatos) {
        Movimento melhor = null;
        double melhorPontuacao = Double.NEGATIVE_INFINITY;
        boolean aplicarPenalidade = iteracoesSemMelhora > (Parametros.ITERACOES_SEM_MELHORA / 2);

        for (Movimento m : candidatos) {
            if (!m.viavel()) continue;
            double score = m.novoObjetivo();
            if (aplicarPenalidade && m.pedidoAdicionado() >= 0) {
                int freq = frequenciaSelecaoPedido[m.pedidoAdicionado()];
                if (freq > 0) {
                    score -= 0.005 * Math.log1p(freq);
                }
            }
            if (melhor == null || score > melhorPontuacao) {
                melhor = m;
                melhorPontuacao = score;
            }
        }
        return melhor;
    }

    private int identificarCorredorMenosProdutivo(Solucao solucao) {
        int nCorredores = instancia.numeroDeCorredores();
        int piorCorredor = -1;
        int menorEstoqueUtil = Integer.MAX_VALUE;

        for (int c = 0; c < nCorredores; c++) {
            if (!solucao.corredorVisitado(c)) continue;
            int estoqueUtil = 0;
            int qtdItens = instancia.quantidadeDeItensDoCorredor(c);
            for (int pos = 0; pos < qtdItens; pos++) {
                int item = instancia.itemDoCorredor(c, pos);
                int qtd = instancia.quantidadeDoItemDoCorredor(c, pos);
                estoqueUtil += Math.min(qtd, solucao.demandaPorItem(item));
            }
            if (estoqueUtil < menorEstoqueUtil) {
                menorEstoqueUtil = estoqueUtil;
                piorCorredor = c;
            }
        }
        return piorCorredor;
    }

    private void removerPedidosDependentesDoCorredor(Solucao solucao, int corredor) {
        int qtdItens = instancia.quantidadeDeItensDoCorredor(corredor);
        for (int pos = 0; pos < qtdItens; pos++) {
            int item = instancia.itemDoCorredor(corredor, pos);
            int ofertaSemCorredor = solucao.ofertaPorItem(item) - instancia.quantidadeDoItemDoCorredor(corredor, pos);
            if (ofertaSemCorredor < solucao.demandaPorItem(item)) {
                for (int p = 0; p < instancia.numeroDePedidos(); p++) {
                    if (!solucao.pedidoSelecionado(p)) continue;
                    if (solucao.totalUnidades() - instancia.totalPorPedido(p) < instancia.lb()) continue;
                    if (quantidadeDoItemNoPedido(p, item) > 0) {
                        solucao.removerPedido(p);
                        if (ofertaSemCorredor >= solucao.demandaPorItem(item)) {
                            break;
                        }
                    }
                }
            }
        }
    }

    private void validarSolucao(Solucao solucao) {
        if (solucao == null) {
            throw new IllegalArgumentException("A solução não pode ser nula.");
        }
        if (solucao.instancia() != instancia) {
            throw new IllegalArgumentException("A solução não pertence à instância desta busca.");
        }
    }

    private void validarPedidoTabu(int pedido) {
        if (pedido < 0 || pedido >= prazoTabuPedido.length) {
            throw new IllegalArgumentException("Pedido fora do intervalo: " + pedido);
        }
    }
}
