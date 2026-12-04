package org.sbpo2025.challenge.core;

/**
 * Centraliza os parâmetros ajustáveis da solução.
 *
 * <p>Todos os valores usados pela construção, pela busca local e pelo controle
 * de tempo devem ficar aqui, evitando números mágicos espalhados pelo código.
 */
public final class Parametros {

    /** Tempo total disponível por instância, em milissegundos (10 minutos por padrão). */
    public static final long TEMPO_LIMITE_MS = Long.getLong("tempo.limite.ms", 600_000L);

    /** Margem reservada para encerrar e escrever a saída, em milissegundos. */
    public static final long MARGEM_SEGURANCA_MS = Long.getLong("margem.seguranca.ms", 10_000L);

    /** Liga ou desliga os logs opcionais de métricas enviados para stderr. */
    public static final boolean LOG_METRICAS = Boolean.getBoolean("log.metricas");

    /** Intervalo de iterações do laço principal entre registros de métricas. */
    public static final int INTERVALO_LOG_METRICAS = 10_000;

    /** Fração dos candidatos incluída na RCL (25% dos candidatos viáveis). */
    public static final double TAMANHO_RCL = 0.25;

    /** Intervalo de construções entre atualizações dos pesos do R-GRASP. */
    public static final int INTERVALO_ATUALIZACAO_PESOS = 100;

    /** Iterações em que um pedido removido fica proibido na busca tabu. */
    public static final int TENURE_TABU = 10;

    /** Tamanho do histórico circular usado pelo LAHC. */
    public static final int TAMANHO_HISTORICO_LAHC = 200;

    /** Iterações sem melhora antes de perturbar ou reiniciar a busca. */
    public static final int ITERACOES_SEM_MELHORA = 1_000;

    /**
     * Número de threads usadas pelo solver.
     * Detecta os núcleos disponíveis (entre 1 e 8), aproveitando o ambiente
     * multithread do desafio SBPO 2025.
     */
    public static final int QUANTIDADE_THREADS = Math.max(1, Math.min(8, Runtime.getRuntime().availableProcessors()));

    /** Limite máximo de candidatos a ADICIONAR avaliados por iteração na busca local. */
    public static final int MAX_VIZINHOS_ADICIONAR = 150;

    /** Limite máximo de candidatos a REMOVER avaliados por iteração na busca local. */
    public static final int MAX_VIZINHOS_REMOVER = 150;

    /** Limite máximo de pares a TROCAR avaliados por iteração na busca local (evita O(n²)). */
    public static final int MAX_VIZINHOS_TROCAR = 300;

    /** Tempo máximo dedicado à busca local por iteração do R-GRASP, em milissegundos. */
    public static final long TEMPO_BUSCA_LOCAL_POR_ITERACAO_MS = 2_000L;

    /**
     * Fatia inicial de tempo dedicada a uma única construção R-GRASP, em
     * milissegundos. A fatia cresce quando a construção termina sem solução
     * viável, garantindo que instâncias muito grandes (milhares de pedidos)
     * eventualmente recebam tempo suficiente para fechar o LB.
     */
    public static final long TEMPO_MAX_CONSTRUCAO_MS = 60_000L;

    /** Fator de crescimento da fatia de construção quando não há solução viável. */
    public static final double FATOR_CRESCIMENTO_FATIA_CONSTRUCAO = 2.0;

    /**
     * Fração do orçamento restante usada como fatia inicial de uma construção.
     * Evita que uma única construção consuma todo o orçamento em instâncias
     * grandes.
     */
    public static final double FRACAO_ORCAMENTO_POR_CONSTRUCAO = 0.10;

    /**
     * Número máximo de pedidos avaliados por passo na montagem da RCL. Em
     * instâncias com dezenas de milhares de pedidos, varrer e ordenar todos os
     * candidatos a cada pedido adicionado tornava a construção inviável.
     */
    public static final int MAX_CANDIDATOS_AVALIADOS_POR_PASSO = 3_000;

    /**
     * A partir deste número de pedidos a instância é tratada como "grande":
     * usa seleção de corredores orientada a potencial e prioriza pedidos já
     * cobertos pelos corredores abertos.
     */
    public static final int LIMIAR_INSTANCIA_GRANDE = 5_000;

    /**
     * Peso do potencial residual de um corredor na pontuação de seleção.
     * Somado ao ganho imediato de déficit (em unidades).
     */
    public static final double PESO_POTENCIAL_CORREDOR = 1.0;

    private Parametros() {
    }
}
