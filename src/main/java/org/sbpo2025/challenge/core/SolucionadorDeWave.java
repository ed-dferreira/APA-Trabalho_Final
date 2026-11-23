package org.sbpo2025.challenge.core;

import org.apache.commons.lang3.time.StopWatch;
import org.sbpo2025.challenge.ChallengeSolution;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.sbpo2025.challenge.core.Instancia;
import org.sbpo2025.challenge.core.Solucao;
import org.sbpo2025.challenge.core.BuscaLocal;

/**
 * Fachada do solver: orquestra a construção, a busca local e a conversão da
 * melhor solução para o formato do framework.
 *
 * <p>Esta é a única porta de entrada do pacote {@code core} no framework. O
 * {@code ChallengeSolver} não deve conter lógica de solução: apenas instancia
 * esta classe e delega a execução.
 *
 * <p><b>Integração — diff exato em {@code ChallengeSolver.solve}:</b>
 * <pre>{@code
 * -        // Implement your solution here
 * -        return null;
 * +        return new org.sbpo2025.challenge.core.SolucionadorDeWave(orders, aisles, nItems, waveSizeLB, waveSizeUB).resolver(stopWatch);
 * }</pre>
 * O nome totalmente qualificado evita alterar os imports de
 * {@code ChallengeSolver}. Nenhuma outra mudança fora de {@code core/} é
 * necessária.
 */
public class SolucionadorDeWave {

    private final List<Map<Integer, Integer>> orders;
    private final List<Map<Integer, Integer>> aisles;
    private final int nItems;
    private final int waveSizeLB;
    private final int waveSizeUB;
    private Solucao melhorSolucao;

    /**
     * Cria a fachada com os dados da instância recebidos do framework.
     *
     * <p>As listas são mantidas por referência; o framework não as modifica
     * durante a execução.
     *
     * @param orders     pedidos do backlog; o índice na lista é o identificador
     *                   do pedido e o mapa interno associa item a quantidade
     * @param aisles     corredores; o índice na lista é o identificador do
     *                   corredor e o mapa interno associa item a quantidade
     * @param nItems     tamanho do universo de itens
     * @param waveSizeLB limite inferior do tamanho da wave, em unidades
     * @param waveSizeUB limite superior do tamanho da wave, em unidades
     */
    public SolucionadorDeWave(
            List<Map<Integer, Integer>> orders,
            List<Map<Integer, Integer>> aisles,
            int nItems,
            int waveSizeLB,
            int waveSizeUB) {
        this.orders = orders;
        this.aisles = aisles;
        this.nItems = nItems;
        this.waveSizeLB = waveSizeLB;
        this.waveSizeUB = waveSizeUB;
    }

    /**
     * Converte a melhor solução já registrada para o formato do framework.
     *
     * @return solução pronta para {@code Challenge.writeOutput}
     * @throws IllegalStateException se nenhuma solução tiver sido registrada
     */
    public ChallengeSolution paraChallengeSolution() {
        if (melhorSolucao == null) {
            throw new IllegalStateException("Nenhuma solução disponível para conversão.");
        }
        return paraChallengeSolution(melhorSolucao);
    }

    /**
     * Converte uma solução interna para o formato do framework.
     *
     * <p>Os conjuntos usam {@link TreeSet} para ordem crescente e estável, sem
     * duplicatas. Somente pedidos e corredores marcados são incluídos. O
     * contrato de {@link ChallengeSolution} não é alterado.
     *
     * @param solucao solução interna a converter
     * @return solução pronta para {@code Challenge.writeOutput}
     * @throws IllegalArgumentException se a solução for nula
     */
    public ChallengeSolution paraChallengeSolution(Solucao solucao) {
        if (solucao == null) {
            throw new IllegalArgumentException("A solução não pode ser nula.");
        }

        Instancia instancia = solucao.instancia();
        Set<Integer> pedidosSelecionados = new TreeSet<>();
        for (int pedido = 0; pedido < instancia.numeroDePedidos(); pedido++) {
            if (solucao.pedidoSelecionado(pedido)) {
                pedidosSelecionados.add(pedido);
            }
        }

        Set<Integer> corredoresVisitados = new TreeSet<>();
        for (int corredor = 0; corredor < instancia.numeroDeCorredores(); corredor++) {
            if (solucao.corredorVisitado(corredor)) {
                corredoresVisitados.add(corredor);
            }
        }

        return new ChallengeSolution(pedidosSelecionados, corredoresVisitados);
    }

    /**
     * Registra uma cópia da melhor solução para conversão posterior.
     *
     * @param solucao melhor solução encontrada, ou {@code null} para limpar
     */
    void registrarMelhorSolucao(Solucao solucao) {
        this.melhorSolucao = solucao == null ? null : solucao.copiar();
    }

    /**
     * Resolve a instância e devolve a wave no formato do framework.
     *
     * <p>O retorno deve conter os pedidos selecionados em
     * {@link ChallengeSolution#orders()} e os corredores visitados em
     * {@link ChallengeSolution#aisles()}, ambos sem elementos nulos. O
     * contrato de {@link ChallengeSolution} permanece inalterado.
     *
     * <p>Enquanto a implementação não existe, retorna {@code null}.
     *
     * @param cronometro cronômetro iniciado pelo framework, usado para
     *                   controlar o tempo restante
     * @return solução no formato do framework, ou {@code null} enquanto não
     *         implementado
     */
    public ChallengeSolution resolver(StopWatch cronometro) {
        // Criar a instância imutável a partir dos dados de entrada
        Instancia instancia = Instancia.criar(orders, aisles, nItems, waveSizeLB, waveSizeUB);

        // Solução inicial vazia (pode ser substituída por heurística inicial)
        Solucao solInicial = new Solucao(instancia);

        // Configurar a busca local (LAHC)
        BuscaLocal busca = new BuscaLocal(instancia);

        // Número de iterações – pode ser ajustado de acordo com o tempo restante
        int maxIter = 5000; // valor exemplo; pode ser adaptado dinamicamente
        Solucao melhor = busca.executarLAHC(solInicial, maxIter);

        // Registrar a melhor solução encontrada e converter para o formato do framework
        registrarMelhorSolucao(melhor);
        return paraChallengeSolution(melhor);
    }
}
