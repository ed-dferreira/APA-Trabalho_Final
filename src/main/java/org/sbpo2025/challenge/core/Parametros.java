package org.sbpo2025.challenge.core;

/**
 * Centraliza os parâmetros ajustáveis da solução.
 *
 * <p>Todos os valores usados pela construção, pela busca local e pelo controle
 * de tempo devem ficar aqui, evitando números mágicos espalhados pelo código.
 */
public final class Parametros {

    /** Tempo total disponível por instância, em milissegundos (600 s). */
    public static final long TEMPO_LIMITE_MS = 600_000L;

    /** Margem de segurança para encerrar e escrever a saída, em milissegundos (10 s). */
    public static final long MARGEM_SEGURANCA_MS = 10_000L;

    /** Liga ou desliga os logs opcionais de métricas enviados para stderr. */
    public static final boolean LOG_METRICAS = true;

    /** Intervalo de iterações do laço principal entre registros de métricas. */
    public static final int INTERVALO_LOG_METRICAS = 10_000;

    /** Fração dos candidatos incluída na RCL (25% dos candidatos viáveis). */
    public static final double TAMANHO_RCL = 0.25;

    /** Intervalo de construções entre atualizações dos pesos do R-GRASP. */
    public static final int INTERVALO_ATUALIZACAO_PESOS = 100;

    /** Número de iterações em que um pedido removido fica proibido na busca tabu. */
    public static final int TENURE_TABU = 10;

    /** Tamanho do histórico circular usado pelo LAHC. */
    public static final int HISTORICO_LAHC = 300;

    /** Iterações sem melhora antes de perturbar ou reiniciar a busca. */
    public static final int ITERACOES_SEM_MELHORA = 1_000;

    /** Número de threads usadas pelo solver (1 = execução sequencial). */
    public static final int QUANTIDADE_THREADS = 1;

    private Parametros() {
    }
}
