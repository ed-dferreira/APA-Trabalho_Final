package org.sbpo2025.challenge.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Busca local combinando Tabu Search e Late Acceptance Hill Climbing (LAHC).
 */
public class BuscaLocal {

    // -------------------------------------------------------------------------
    // Tipos internos
    // -------------------------------------------------------------------------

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

    // -------------------------------------------------------------------------
    // Campos
    // -------------------------------------------------------------------------

    private final Instancia instancia;
    private final CoberturaDeCorredores cobertura;

    private final int[] corredoresAdicionadosAuxiliar;
    private final int[] corredoresRemovidosAuxiliar;
    private final int[] prazoTabuPedido;
    private final double[] historicoLAHC;

    private int iteracaoAtual;
    private double melhorObjetivoGlobal;

    // -------------------------------------------------------------------------
    // Construtores
    // -------------------------------------------------------------------------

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
        this.historicoLAHC   = new double[Parametros.TAMANHO_HISTORICO_LAHC];
        Arrays.fill(this.historicoLAHC, Double.NEGATIVE_INFINITY);
        this.melhorObjetivoGlobal = Double.NEGATIVE_INFINITY;
        this.iteracaoAtual = 0;
    }

    // -------------------------------------------------------------------------
    // Acessores
    // -------------------------------------------------------------------------

    public Instancia instancia() { return instancia; }
    public CoberturaDeCorredores cobertura() { return cobertura; }
    public int getIteracaoAtual() { return iteracaoAtual; }
    public double getMelhorObjetivoGlobal() { return melhorObjetivoGlobal; }

    // -------------------------------------------------------------------------
    // API pública de movimentos
    // -------------------------------------------------------------------------

    /** Aplica o movimento previamente avaliado sobre a solução. */
    public boolean aplicarMovimento(Solucao solucao, Movimento movimento) {
        if (solucao == null)   throw new IllegalArgumentException("A solução não pode ser nula.");
        if (movimento == null) throw new IllegalArgumentException("O movimento não pode ser nulo.");
        if (!movimento.viavel()) return false;
        return switch (movimento.tipo()) {
            case ADICIONAR -> adicionarPedido(solucao, movimento.pedidoAdicionado());
            case REMOVER   -> removerPedido(solucao, movimento.pedidoRemovido());
            case TROCAR    -> trocarPedido(solucao, movimento.pedidoRemovido(), movimento.pedidoAdicionado());
        };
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

    // -------------------------------------------------------------------------
    // Avaliação incremental
    // -------------------------------------------------------------------------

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
        double novoObj = (double) novoTotal / Math.max(1, solucao.quantidadeCorredores());
        boolean viavel = novoTotal >= instancia.lb();
        return new Movimento(TipoMovimento.ADICIONAR, pedido, -1, deltaUnidades, 0, novoObj, viavel);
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
        double novoObj = (double) novoTotal / Math.max(1, solucao.quantidadeCorredores());
        return new Movimento(TipoMovimento.REMOVER, -1, pedido, deltaUnidades, 0, novoObj, true);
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
        double novoObj = (double) novoTotal / Math.max(1, solucao.quantidadeCorredores());
        return new Movimento(TipoMovimento.TROCAR, pedidoEntra, pedidoSai, deltaUnidades, 0, novoObj, true);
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
            return true;
        }
        return false;
    }

    public void reiniciarMemoriaDeCurtoPrazo() {
        Arrays.fill(prazoTabuPedido, 0);
        Arrays.fill(historicoLAHC, 0.0);
    }

    // -------------------------------------------------------------------------
    // Loop principal: Tabu + LAHC
    // -------------------------------------------------------------------------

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
        // Inicializa histórico LAHC e contadores
        Arrays.fill(this.historicoLAHC, solInicial.objetivo());
        this.iteracaoAtual        = 0;
        this.melhorObjetivoGlobal = solInicial.objetivo();

        Solucao corrente     = solInicial;
        Solucao melhorGlobal = solInicial.copiar();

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
                aplicarMovimento(corrente, escolhido);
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

            // 4. Atualiza histórico LAHC com o estado atual
            historicoLAHC[iteracaoAtual % historicoLAHC.length] = corrente.objetivo();

            // 5. Atualiza melhor global
            if (corrente.objetivo() > melhorObjetivoGlobal) {
                melhorObjetivoGlobal = corrente.objetivo();
                melhorGlobal         = corrente.copiar();
            }

            // 6. Log periódico
            if (iteracaoAtual % 1000 == 0) {
                System.out.println("[BuscaLocal] it=" + iteracaoAtual
                        + " obj=" + corrente.objetivo()
                        + " melhor=" + melhorObjetivoGlobal);
            }
            iteracaoAtual++;
        }
        return melhorGlobal;
    }

    // -------------------------------------------------------------------------
    // Helpers privados
    // -------------------------------------------------------------------------

    private List<Movimento> gerarCandidatos(Solucao solucao) {
        List<Movimento> lista = new ArrayList<>();
        int n = instancia.numeroDePedidos();
        for (int p = 0; p < n; p++) {
            lista.add(avaliarAdicionar(solucao, p));
            lista.add(avaliarRemover(solucao, p));
            for (int q = 0; q < n; q++) {
                if (p != q) lista.add(avaliarTrocar(solucao, p, q));
            }
        }
        return lista;
    }

    /** Seleciona o candidato viável com maior objetivo. */
    private Movimento selecionarCandidato(List<Movimento> candidatos) {
        Movimento melhor = null;
        for (Movimento m : candidatos) {
            if (!m.viavel()) continue;
            if (melhor == null || m.novoObjetivo() > melhor.novoObjetivo()) {
                melhor = m;
            }
        }
        return melhor;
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
