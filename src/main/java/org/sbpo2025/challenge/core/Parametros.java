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

    private Parametros() {
    }
}
