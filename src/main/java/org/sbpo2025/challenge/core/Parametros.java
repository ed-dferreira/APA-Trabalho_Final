package org.sbpo2025.challenge.core;

/**
 * Centraliza os parâmetros ajustáveis da solução.
 *
 * <p>Todos os valores usados pela construção, pela busca local e pelo controle
 * de tempo devem ficar aqui, evitando números mágicos espalhados pelo código.
 */
public final class Parametros {

    /** Tempo total disponível por instância, em milissegundos (10 minutos). */
    public static final long TEMPO_LIMITE_MS = 600_000L;

    /** Margem reservada para encerrar e escrever a saída, em milissegundos. */
    public static final long MARGEM_SEGURANCA_MS = 10_000L;

    /** Liga ou desliga os logs opcionais de métricas enviados para stderr. */
    public static final boolean LOG_METRICAS = true;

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

    /** Alias mantido para os chamadores que usam o nome anterior. */
    public static final int HISTORICO_LAHC = TAMANHO_HISTORICO_LAHC;

    /** Iterações sem melhora antes de perturbar ou reiniciar a busca. */
    public static final int ITERACOES_SEM_MELHORA = 1_000;

    /** Alias usado para o limite de iterações antes do reinício. */
    public static final int ITERACOES_SEM_MELHORA_PARA_REINICIO = ITERACOES_SEM_MELHORA;

    /** Número de threads usadas pelo solver (1 = execução sequencial). */
    public static final int QUANTIDADE_THREADS = 1;

    /** Fração alternativa dos melhores candidatos na RCL. */
    public static final double FRACAO_RCL = 0.20;

    /** Intervalo alternativo de atualização dos pesos reativos do R-GRASP. */
    public static final int INTERVALO_ATUALIZACAO_PESOS_RGRASP = 50;

    /** Tempo máximo dedicado à busca local por iteração do R-GRASP, em milissegundos. */
    public static final long TEMPO_BUSCA_LOCAL_POR_ITERACAO_MS = 2_000L;

    private Parametros() {
    }
}
