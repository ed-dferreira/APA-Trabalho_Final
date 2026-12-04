package org.sbpo2025.challenge.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.SplittableRandom;
import java.util.function.BooleanSupplier;

/**
 * Construção Aisle-Centric com GRASP reativo (R-GRASP): avalia pedidos candidatos,
 * monta a lista restrita de candidatos (RCL) e ajusta dinamicamente as probabilidades
 * das estratégias de pontuação conforme a qualidade média obtida.
 *
 * <p>As estratégias ponderam os três componentes da medida Aisle-Centric:
 * <ul>
 *   <li><b>ganho</b>: unidades do pedido que cabem no limite superior;</li>
 *   <li><b>custo</b>: estimativa de novos corredores necessários;</li>
 *   <li><b>sinergia</b>: unidades do pedido já cobertas pela folga atual.</li>
 * </ul>
 */
public class ConstrutorRGRASP {

    private static final int CUSTO_INVIAVEL = Integer.MAX_VALUE;
    private static final double PISO_MINIMO = 0.05;

    /**
     * Bônus aplicado a pedidos já cobertos pelos corredores abertos em
     * instâncias grandes. Domina a pontuação normal, garantindo que a
     * construção satura os corredores antes de abrir novos.
     */
    private static final double BONUS_PEDIDO_JA_COBERTO = 1_000_000.0;

    /** Estratégias de ponderação usadas pelo R-GRASP para pontuar pedidos. */
    public enum Estrategia {
        GANHO_DE_UNIDADES("Mais unidades", 2.0, 0.5, 0.5),
        CUSTO_DE_CORREDORES("Menos corredores novos", 0.5, 2.0, 0.5),
        SINERGIA("Melhor sinergia", 0.5, 0.5, 2.0);

        private final String descricao;
        private final double pesoGanho;
        private final double pesoCusto;
        private final double pesoSinergia;

        Estrategia(String descricao, double pesoGanho, double pesoCusto, double pesoSinergia) {
            this.descricao = descricao;
            this.pesoGanho = pesoGanho;
            this.pesoCusto = pesoCusto;
            this.pesoSinergia = pesoSinergia;
        }

        public String descricao() {
            return descricao;
        }

        public double pesoGanho() {
            return pesoGanho;
        }

        public double pesoCusto() {
            return pesoCusto;
        }

        public double pesoSinergia() {
            return pesoSinergia;
        }
    }

    private final Instancia instancia;
    private final int[] maiorQuantidadePorItem;
    private final CoberturaDeCorredores cobertura;
    private final SplittableRandom aleatorioPadrao;

    private final double[] probabilidades;
    private final double[] somaQualidades;
    private final int[] contagemUso;
    private int totalExecucoes;

    /**
     * Contador de passos de construção usado para rotacionar a janela de
     * pedidos avaliados quando a instância é grande. Garante que todos os
     * pedidos sejam considerados ao longo de várias chamadas.
     */
    private long passoDeConstrucao;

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

        int numEstrategias = Estrategia.values().length;
        this.probabilidades = new double[numEstrategias];
        this.somaQualidades = new double[numEstrategias];
        this.contagemUso = new int[numEstrategias];
        Arrays.fill(this.probabilidades, 1.0 / numEstrategias);
    }

    /**
     * Sorteia uma estratégia de construção baseando-se nas probabilidades atuais do R-GRASP.
     *
     * @param aleatorio gerador aleatório
     * @return estratégia selecionada
     */
    public Estrategia selecionarEstrategia(SplittableRandom aleatorio) {
        double sorteio = aleatorio.nextDouble();
        double acumulado = 0.0;
        for (int i = 0; i < probabilidades.length; i++) {
            acumulado += probabilidades[i];
            if (sorteio <= acumulado || i == probabilidades.length - 1) {
                return Estrategia.values()[i];
            }
        }
        return Estrategia.values()[0];
    }

    /**
     * Registra a qualidade (valor objetivo) obtida por uma estratégia e atualiza os pesos se atingir o intervalo.
     *
     * @param estrategia estratégia utilizada
     * @param qualidade  objetivo alcançado
     */
    public void registrarResultado(Estrategia estrategia, double qualidade) {
        int idx = estrategia.ordinal();
        somaQualidades[idx] += qualidade;
        contagemUso[idx]++;
        totalExecucoes++;

        if (totalExecucoes % Parametros.INTERVALO_ATUALIZACAO_PESOS == 0) {
            atualizarPesos();
        }
    }

    /**
     * Atualiza as probabilidades de escolha de cada estratégia do R-GRASP
     * proporcionalmente à qualidade média observada, garantindo piso mínimo.
     */
    public void atualizarPesos() {
        double melhorMedia = 0.0;
        double[] medias = new double[Estrategia.values().length];
        for (int i = 0; i < medias.length; i++) {
            if (contagemUso[i] > 0) {
                medias[i] = somaQualidades[i] / contagemUso[i];
            } else {
                medias[i] = 1.0;
            }
            if (medias[i] > melhorMedia) {
                melhorMedia = medias[i];
            }
        }

        if (melhorMedia <= 0.0) {
            Arrays.fill(probabilidades, 1.0 / probabilidades.length);
            return;
        }

        double soma = 0.0;
        for (int i = 0; i < probabilidades.length; i++) {
            double relativo = medias[i] / melhorMedia;
            probabilidades[i] = Math.max(PISO_MINIMO, relativo * relativo);
            soma += probabilidades[i];
        }

        for (int i = 0; i < probabilidades.length; i++) {
            probabilidades[i] /= soma;
        }
    }

    /** Probabilidade atual associada à estratégia. */
    public double probabilidade(Estrategia estrategia) {
        return probabilidades[estrategia.ordinal()];
    }

    /** Média histórica de qualidade das soluções geradas pela estratégia. */
    public double mediaQualidade(Estrategia estrategia) {
        int idx = estrategia.ordinal();
        return contagemUso[idx] == 0 ? 0.0 : somaQualidades[idx] / contagemUso[idx];
    }

    /** Quantidade de vezes em que a estratégia foi utilizada. */
    public int contagemUso(Estrategia estrategia) {
        return contagemUso[estrategia.ordinal()];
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
     * Constrói uma solução inicial viável sorteando uma estratégia com as probabilidades do R-GRASP.
     *
     * @param aleatorio gerador determinístico de números aleatórios
     * @return solução viável
     */
    public Solucao construir(SplittableRandom aleatorio) {
        return construir(aleatorio, () -> true);
    }

    /**
     * Constrói uma solução respeitando a disponibilidade de tempo indicada.
     * Se o prazo vencer, devolve a melhor solução viável concluída até então.
     *
     * @param aleatorio gerador determinístico de números aleatórios
     * @param tempoDisponivel indica se a construção ainda pode continuar
     * @return melhor solução viável concluída, ou {@code null} se nenhuma foi encontrada
     */
    public Solucao construir(SplittableRandom aleatorio, BooleanSupplier tempoDisponivel) {
        if (aleatorio == null) {
            throw new IllegalArgumentException("O gerador aleatório não pode ser nulo.");
        }
        if (tempoDisponivel == null) {
            throw new IllegalArgumentException("O verificador de tempo não pode ser nulo.");
        }
        Estrategia estrategia = selecionarEstrategia(aleatorio);
        return construir(aleatorio, estrategia, tempoDisponivel);
    }

    /**
     * Constrói uma solução inicial viável utilizando uma estratégia específica de pontuação.
     *
     * @param aleatorio  gerador aleatório
     * @param estrategia estratégia de ponderação
     * @return solução viável respeitando LB e UB
     */
    public Solucao construir(SplittableRandom aleatorio, Estrategia estrategia) {
        return construir(aleatorio, estrategia, () -> true);
    }

    /** Constrói uma solução com uma estratégia e um limite de tempo. */
    public Solucao construir(
            SplittableRandom aleatorio,
            Estrategia estrategia,
            BooleanSupplier tempoDisponivel) {
        if (tempoDisponivel == null) {
            throw new IllegalArgumentException("O verificador de tempo não pode ser nulo.");
        }
        if (estrategia == null) {
            estrategia = Estrategia.GANHO_DE_UNIDADES;
        }

        Solucao solucao = new Solucao(instancia);
        Solucao melhorViavel = null;
        boolean[] pedidosComFalha = new boolean[instancia.numeroDePedidos()];

        // Fase 1: garantir o fechamento de LB (e evitar solução vazia se LB == 0)
        while (tempoDisponivel.getAsBoolean()
                && (solucao.totalUnidades() < instancia.lb() || solucao.vazia())) {
            if (instanciaGrande()) {
                saturarPedidosCobertos(solucao, tempoDisponivel);
                if (solucao.viavel()) {
                    melhorViavel = melhorSolucaoViavel(melhorViavel, solucao);
                }
                if (solucao.totalUnidades() >= instancia.ub()) {
                    break;
                }
            }
            List<Integer> rcl = montarListaRestrita(solucao, pedidosComFalha, estrategia, tempoDisponivel);
            if (rcl.isEmpty()) {
                break;
            }

            int posicao = (aleatorio == null) ? 0 : aleatorio.nextInt(rcl.size());
            int pedido = rcl.get(posicao);

            Solucao tentativa = solucao.copiar();
            tentativa.adicionarPedido(pedido);

            if (cobertura.completar(tentativa) && tentativa.totalUnidades() <= instancia.ub()) {
                solucao = tentativa;
                melhorViavel = melhorSolucaoViavel(melhorViavel, solucao);
            } else {
                pedidosComFalha[pedido] = true;
            }
        }

        // Limpeza intermediária e poda de corredores ineficientes após atingir LB
        cobertura.removerRedundantes(solucao);
        cobertura.podarCorredoresIneficientes(solucao);
        if (solucao.viavel()) {
            melhorViavel = melhorSolucaoViavel(melhorViavel, solucao);
        }

        // Fase 2: continuar agregando pedidos se melhorar estritamente o objetivo sem estourar UB
        while (tempoDisponivel.getAsBoolean() && solucao.viavel() && solucao.totalUnidades() < instancia.ub()) {
            if (instanciaGrande()) {
                saturarPedidosCobertos(solucao, tempoDisponivel);
                if (solucao.viavel()) {
                    melhorViavel = melhorSolucaoViavel(melhorViavel, solucao);
                }
                if (solucao.totalUnidades() >= instancia.ub()) {
                    break;
                }
            }
            List<Integer> rcl = montarListaRestrita(solucao, pedidosComFalha, estrategia, tempoDisponivel);
            if (rcl.isEmpty()) {
                break;
            }

            int posicao = (aleatorio == null) ? 0 : aleatorio.nextInt(rcl.size());
            int pedido = rcl.get(posicao);

            Solucao tentativa = solucao.copiar();
            tentativa.adicionarPedido(pedido);

            if (cobertura.completar(tentativa) && tentativa.totalUnidades() <= instancia.ub()) {
                cobertura.removerRedundantes(tentativa);
                if (tentativa.objetivo() > solucao.objetivo()) {
                    solucao = tentativa;
                    melhorViavel = melhorSolucaoViavel(melhorViavel, solucao);
                } else {
                    pedidosComFalha[pedido] = true;
                }
            } else {
                pedidosComFalha[pedido] = true;
            }
        }

        if (!tempoDisponivel.getAsBoolean()) {
            registrarResultado(estrategia, melhorViavel == null ? 0.0 : melhorViavel.objetivo());
            return melhorViavel;
        }

        // Se total ainda for menor que LB, aciona tentativa de reparo para fechar LB
        if (solucao.totalUnidades() < instancia.lb()) {
            solucao = repararParaAtingirLB(solucao, pedidosComFalha, tempoDisponivel);
            melhorViavel = melhorSolucaoViavel(melhorViavel, solucao);
        }

        if (!tempoDisponivel.getAsBoolean()) {
            registrarResultado(estrategia, melhorViavel == null ? 0.0 : melhorViavel.objetivo());
            return melhorViavel;
        }

        // Se por qualquer eventualidade total > UB, remove pedidos excedentes
        if (solucao.totalUnidades() > instancia.ub()) {
            podarParaRespeitarUB(solucao);
        }

        // Limpeza final de corredores que se tornaram redundantes ou ineficientes
        cobertura.removerRedundantes(solucao);
        cobertura.podarCorredoresIneficientes(solucao);

        // Registra o desempenho para o mecanismo reativo do R-GRASP
        registrarResultado(estrategia, solucao.objetivo());

        return solucao;
    }

    /**
     * Indica se a instância deve usar o caminho otimizado para instâncias
     * grandes (milhares de pedidos).
     */
    private boolean instanciaGrande() {
        return instancia.numeroDePedidos() >= Parametros.LIMIAR_INSTANCIA_GRANDE;
    }

    /**
     * Adiciona, em uma única passagem, todos os pedidos que já estão
     * integralmente cobertos pelos corredores abertos e que ainda cabem no UB.
     *
     * <p>Como adicionar um pedido apenas aumenta a demanda, um pedido que não
     * está coberto nesta passagem também não estará depois; por isso uma única
     * varredura é suficiente. Isso evita abrir corredores novos enquanto ainda
     * há demanda coberta disponível para saturar os corredores atuais.
     *
     * @param solucao         solução em construção (modificada in-place)
     * @param tempoDisponivel verificação de prazo
     */
    private void saturarPedidosCobertos(Solucao solucao, BooleanSupplier tempoDisponivel) {
        int numeroDePedidos = instancia.numeroDePedidos();
        for (int pedido = 0; pedido < numeroDePedidos; pedido++) {
            if ((pedido & 1023) == 0 && !tempoDisponivel.getAsBoolean()) {
                return;
            }
            if (solucao.pedidoSelecionado(pedido)) {
                continue;
            }
            int totalDoPedido = instancia.totalPorPedido(pedido);
            if (totalDoPedido <= 0
                    || solucao.totalUnidades() + totalDoPedido > instancia.ub()) {
                continue;
            }
            if (!pedidoCoberto(solucao, pedido)) {
                continue;
            }
            solucao.adicionarPedido(pedido);
            if (solucao.totalUnidades() >= instancia.ub()) {
                return;
            }
        }
    }

    /** Verifica se todos os itens de um pedido têm oferta suficiente na solução. */
    private boolean pedidoCoberto(Solucao solucao, int pedido) {
        int quantidadeDeItens = instancia.quantidadeDeItensDoPedido(pedido);
        for (int posicao = 0; posicao < quantidadeDeItens; posicao++) {
            int item = instancia.itemDoPedido(pedido, posicao);
            int quantidade = instancia.quantidadeDoItemDoPedido(pedido, posicao);
            if (solucao.demandaPorItem(item) + quantidade > solucao.ofertaPorItem(item)) {
                return false;
            }
        }
        return true;
    }

    private Solucao repararParaAtingirLB(
            Solucao solucao, boolean[] pedidosComFalha, BooleanSupplier tempoDisponivel) {
        int espacoRestante = instancia.ub() - solucao.totalUnidades();
        for (int pedido = 0; pedido < instancia.numeroDePedidos() && tempoDisponivel.getAsBoolean(); pedido++) {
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
     * Monta a lista restrita de candidatos com os melhores pedidos que ainda cabem no UB.
     *
     * @param solucao solução em construção
     * @return índices dos pedidos na RCL
     */
    public List<Integer> montarListaRestrita(Solucao solucao) {
        return montarListaRestrita(solucao, null, null);
    }

    /**
     * Monta a lista restrita de candidatos desconsiderando pedidos excluídos.
     *
     * @param solucao          solução em construção
     * @param pedidosExcluidos vetor indicando pedidos a ignorar, ou {@code null}
     * @return índices dos pedidos na RCL
     */
    public List<Integer> montarListaRestrita(Solucao solucao, boolean[] pedidosExcluidos) {
        return montarListaRestrita(solucao, pedidosExcluidos, null);
    }

    /**
     * Monta a lista restrita de candidatos utilizando uma estratégia de pontuação específica.
     *
     * @param solucao          solução em construção
     * @param pedidosExcluidos vetor indicando pedidos a ignorar, ou {@code null}
     * @param estrategia       estratégia de ponderação
     * @return índices dos pedidos na RCL
     */
    public List<Integer> montarListaRestrita(
            Solucao solucao,
            boolean[] pedidosExcluidos,
            Estrategia estrategia) {
        return montarListaRestrita(solucao, pedidosExcluidos, estrategia, () -> true);
    }

    private List<Integer> montarListaRestrita(
            Solucao solucao,
            boolean[] pedidosExcluidos,
            Estrategia estrategia,
            BooleanSupplier tempoDisponivel) {
        validarSolucao(solucao);

        int espacoRestante = instancia.ub() - solucao.totalUnidades();
        if (espacoRestante <= 0) {
            return List.of();
        }

        int numeroDePedidos = instancia.numeroDePedidos();
        int limiteVarredura = Math.min(
                numeroDePedidos, Parametros.MAX_CANDIDATOS_AVALIADOS_POR_PASSO);
        int inicio = 0;
        if (limiteVarredura < numeroDePedidos) {
            inicio = (int) Math.floorMod(passoDeConstrucao, (long) numeroDePedidos);
        }
        passoDeConstrucao++;

        List<Candidato> candidatos = new ArrayList<>(limiteVarredura);
        for (int deslocamento = 0; deslocamento < limiteVarredura; deslocamento++) {
            if (!tempoDisponivel.getAsBoolean()) {
                return List.of();
            }
            int pedido = inicio + deslocamento;
            if (pedido >= numeroDePedidos) {
                pedido -= numeroDePedidos;
            }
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

            candidatos.add(avaliarPedido(pedido, solucao, espacoRestante, estrategia));
        }

        if (!tempoDisponivel.getAsBoolean()) {
            return List.of();
        }

        if (candidatos.isEmpty()) {
            return List.of();
        }

        if (instancia.numeroDePedidos() >= Parametros.LIMIAR_INSTANCIA_GRANDE) {
            List<Candidato> cobertos = null;
            for (Candidato candidato : candidatos) {
                if (!candidato.coberto()) {
                    continue;
                }
                if (cobertos == null) {
                    cobertos = new ArrayList<>();
                }
                cobertos.add(candidato);
            }
            // Satura os corredores já abertos antes de considerar pedidos que
            // exigiriam abrir um novo corredor.
            if (cobertos != null) {
                candidatos = cobertos;
            }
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

    private Solucao melhorSolucaoViavel(Solucao atual, Solucao candidata) {
        if (!candidata.viavel()) {
            return atual;
        }
        return atual == null || candidata.objetivo() > atual.objetivo() ? candidata.copiar() : atual;
    }

    /**
     * Calcula a pontuação de um pedido para o estado atual da solução.
     *
     * @param pedido  identificador do pedido
     * @param solucao solução em construção
     * @return pontuação do pedido
     */
    public double pontuarPedido(int pedido, Solucao solucao) {
        return pontuarPedido(pedido, solucao, null);
    }

    /**
     * Calcula a pontuação de um pedido considerando uma estratégia específica.
     *
     * @param pedido     identificador do pedido
     * @param solucao    solução em construção
     * @param estrategia estratégia de ponderação
     * @return pontuação do pedido
     */
    public double pontuarPedido(int pedido, Solucao solucao, Estrategia estrategia) {
        validarSolucao(solucao);

        int espacoRestante = instancia.ub() - solucao.totalUnidades();
        int totalDoPedido = instancia.totalPorPedido(pedido);
        if (solucao.pedidoSelecionado(pedido)
                || totalDoPedido <= 0
                || totalDoPedido > espacoRestante) {
            return 0.0;
        }
        return avaliarPedido(pedido, solucao, espacoRestante, estrategia).pontuacao();
    }

    private Candidato avaliarPedido(
            int pedido,
            Solucao solucao,
            int espacoRestante,
            Estrategia estrategia) {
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

        double wGanho = estrategia != null ? estrategia.pesoGanho() : 1.0;
        double wCusto = estrategia != null ? estrategia.pesoCusto() : 1.0;
        double wSinergia = estrategia != null ? estrategia.pesoSinergia() : 1.0;

        double pontuacao = (wGanho * ganho) / (1.0 + wCusto * custo) + (wSinergia * sinergia);
        boolean jaCoberto = custo == 0;
        if (jaCoberto
                && instancia.numeroDePedidos() >= Parametros.LIMIAR_INSTANCIA_GRANDE) {
            // Em instâncias grandes, prioriza pedidos que já estão totalmente
            // cobertos pelos corredores abertos: eles aumentam o objetivo sem
            // abrir novos corredores.
            pontuacao += BONUS_PEDIDO_JA_COBERTO;
        }
        return new Candidato(pedido, pontuacao, jaCoberto);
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
    private record Candidato(int pedido, double pontuacao, boolean coberto) {
    }
}
