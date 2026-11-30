package org.sbpo2025.challenge.core;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Dados da instância em formato esparso, já pré-processados para consulta
 * rápida durante a construção e a busca.
 *
 * <p>Os pares {@code (item, quantidade)} de cada pedido e de cada corredor são
 * copiados para dois {@code int[]} paralelos. Os limites de cada linha ficam em
 * um vetor de offsets, formando uma estrutura CSR (<i>Compressed Sparse Row</i>).
 * Assim, nenhuma matriz densa {@code pedido × item} ou {@code corredor × item}
 * é alocada, o que mantém a memória proporcional ao número de pares existentes.
 *
 * <p>A classe é imutável: os mapas recebidos são apenas lidos, e nenhum vetor
 * interno é exposto. Todas as consultas são somente leitura.
 */
public final class Instancia {

    private final int nItens;
    private final int lb;
    private final int ub;
    private final int numeroDePedidos;
    private final int numeroDeCorredores;

    private final int[] inicioDosItensPorPedido;
    private final int[] itensPorPedido;
    private final int[] quantidadesPorPedido;
    private final int[] totalPorPedido;

    private final int[] inicioDosItensPorCorredor;
    private final int[] itensPorCorredor;
    private final int[] quantidadesPorCorredor;
    private final int[] totalPorCorredor;

    private final int[] inicioDosCorredoresPorItem;
    private final int[] corredoresPorItem;
    private final int[] quantidadesDosCorredoresPorItem;

    /** Demanda total de cada item somando todos os pedidos do backlog. */
    private final long[] demandaTotalPorItem;

    private Instancia(
            int nItens,
            int lb,
            int ub,
            int numeroDePedidos,
            int numeroDeCorredores,
            int[] inicioDosItensPorPedido,
            int[] itensPorPedido,
            int[] quantidadesPorPedido,
            int[] totalPorPedido,
            int[] inicioDosItensPorCorredor,
            int[] itensPorCorredor,
            int[] quantidadesPorCorredor,
            int[] totalPorCorredor,
            int[] inicioDosCorredoresPorItem,
            int[] corredoresPorItem,
            int[] quantidadesDosCorredoresPorItem,
            long[] demandaTotalPorItem) {
        this.nItens = nItens;
        this.lb = lb;
        this.ub = ub;
        this.numeroDePedidos = numeroDePedidos;
        this.numeroDeCorredores = numeroDeCorredores;
        this.inicioDosItensPorPedido = inicioDosItensPorPedido;
        this.itensPorPedido = itensPorPedido;
        this.quantidadesPorPedido = quantidadesPorPedido;
        this.totalPorPedido = totalPorPedido;
        this.inicioDosItensPorCorredor = inicioDosItensPorCorredor;
        this.itensPorCorredor = itensPorCorredor;
        this.quantidadesPorCorredor = quantidadesPorCorredor;
        this.totalPorCorredor = totalPorCorredor;
        this.inicioDosCorredoresPorItem = inicioDosCorredoresPorItem;
        this.corredoresPorItem = corredoresPorItem;
        this.quantidadesDosCorredoresPorItem = quantidadesDosCorredoresPorItem;
        this.demandaTotalPorItem = demandaTotalPorItem;
    }

    /**
     * Copia os dados do framework para o formato esparso interno.
     *
     * <p>Os mapas recebidos não são modificados nem retidos. As chaves são
     * interpretadas como índices de item, na ordem em que aparecem nos mapas.
     *
     * @param orders  pedidos do backlog; o índice na lista é o identificador do
     *                pedido e o mapa interno associa item a quantidade
     * @param aisles  corredores; o índice na lista é o identificador do corredor
     *                e o mapa interno associa item a quantidade
     * @param nItems  tamanho do universo de itens
     * @param lb      limite inferior do tamanho da wave, em unidades
     * @param ub      limite superior do tamanho da wave, em unidades
     * @return instância imutável com os dados copiados e os índices calculados
     * @throws IllegalArgumentException se algum dado violar o contrato do
     *                                  problema
     */
    public static Instancia criar(
            List<Map<Integer, Integer>> orders,
            List<Map<Integer, Integer>> aisles,
            int nItems,
            int lb,
            int ub) {
        validarCabecalho(orders, aisles, nItems, lb, ub);

        int numeroDePedidos = orders.size();
        int numeroDeCorredores = aisles.size();
        int totalDeParesDePedidos = contarPares(orders, "pedido");
        int totalDeParesDeCorredores = contarPares(aisles, "corredor");

        int[] inicioDosItensPorPedido = new int[numeroDePedidos + 1];
        int[] itensPorPedido = new int[totalDeParesDePedidos];
        int[] quantidadesPorPedido = new int[totalDeParesDePedidos];
        int[] totalPorPedido = new int[numeroDePedidos];

        int[] inicioDosItensPorCorredor = new int[numeroDeCorredores + 1];
        int[] itensPorCorredor = new int[totalDeParesDeCorredores];
        int[] quantidadesPorCorredor = new int[totalDeParesDeCorredores];
        int[] totalPorCorredor = new int[numeroDeCorredores];

        preencherLinhas(
                orders,
                nItems,
                "pedido",
                inicioDosItensPorPedido,
                itensPorPedido,
                quantidadesPorPedido,
                totalPorPedido);
        preencherLinhas(
                aisles,
                nItems,
                "corredor",
                inicioDosItensPorCorredor,
                itensPorCorredor,
                quantidadesPorCorredor,
                totalPorCorredor);

        IndicePorItem indicePorItem = criarIndicePorItem(
                nItems,
                numeroDeCorredores,
                inicioDosItensPorCorredor,
                itensPorCorredor,
                quantidadesPorCorredor);

        long[] demandaTotalPorItem = calcularDemandaTotalPorItem(
                nItems,
                inicioDosItensPorPedido,
                itensPorPedido,
                quantidadesPorPedido);

        return new Instancia(
                nItems,
                lb,
                ub,
                numeroDePedidos,
                numeroDeCorredores,
                inicioDosItensPorPedido,
                itensPorPedido,
                quantidadesPorPedido,
                totalPorPedido,
                inicioDosItensPorCorredor,
                itensPorCorredor,
                quantidadesPorCorredor,
                totalPorCorredor,
                indicePorItem.inicio(),
                indicePorItem.corredores(),
                indicePorItem.quantidades(),
                demandaTotalPorItem);
    }

    /** Número de itens do universo da instância. */
    public int nItens() {
        return nItens;
    }

    /** Limite inferior do tamanho da wave, em unidades. */
    public int lb() {
        return lb;
    }

    /** Limite superior do tamanho da wave, em unidades. */
    public int ub() {
        return ub;
    }

    /**
     * Retorna um identificador de pedido escolhido aleatoriamente.
     * @return índice de pedido entre 0 (inclusive) e numeroDePedidos()-1.
     */
    public int pedidoAleatorio() {
        return java.util.concurrent.ThreadLocalRandom.current().nextInt(numeroDePedidos);
    }

    public int numeroDePedidos() {
        return numeroDePedidos;
    }

    /** Número de corredores no armazém. */
    public int numeroDeCorredores() {
        return numeroDeCorredores;
    }

    /** Total de unidades solicitadas por um pedido. */
    public int totalPorPedido(int pedido) {
        validarPedido(pedido);
        return totalPorPedido[pedido];
    }

    /** Total de unidades disponíveis em um corredor. */
    public int totalPorCorredor(int corredor) {
        validarCorredor(corredor);
        return totalPorCorredor[corredor];
    }

    /**
     * Número de pares {@code (item, quantidade)} de um pedido, isto é, a
     * quantidade de posições consultáveis em {@link #itemDoPedido(int, int)}.
     */
    public int quantidadeDeItensDoPedido(int pedido) {
        validarPedido(pedido);
        return inicioDosItensPorPedido[pedido + 1] - inicioDosItensPorPedido[pedido];
    }

    /** Item armazenado na posição informada de um pedido. */
    public int itemDoPedido(int pedido, int posicao) {
        validarPedido(pedido);
        validarPosicao(posicao, quantidadeDeItensDoPedido(pedido), "pedido");
        return itensPorPedido[inicioDosItensPorPedido[pedido] + posicao];
    }

    /** Quantidade solicitada do item na posição informada de um pedido. */
    public int quantidadeDoItemDoPedido(int pedido, int posicao) {
        validarPedido(pedido);
        validarPosicao(posicao, quantidadeDeItensDoPedido(pedido), "pedido");
        return quantidadesPorPedido[inicioDosItensPorPedido[pedido] + posicao];
    }

    /**
     * Número de pares {@code (item, quantidade)} de um corredor, isto é, a
     * quantidade de posições consultáveis em {@link #itemDoCorredor(int, int)}.
     */
    public int quantidadeDeItensDoCorredor(int corredor) {
        validarCorredor(corredor);
        return inicioDosItensPorCorredor[corredor + 1] - inicioDosItensPorCorredor[corredor];
    }

    /** Item armazenado na posição informada de um corredor. */
    public int itemDoCorredor(int corredor, int posicao) {
        validarCorredor(corredor);
        validarPosicao(posicao, quantidadeDeItensDoCorredor(corredor), "corredor");
        return itensPorCorredor[inicioDosItensPorCorredor[corredor] + posicao];
    }

    /** Quantidade disponível do item na posição informada de um corredor. */
    public int quantidadeDoItemDoCorredor(int corredor, int posicao) {
        validarCorredor(corredor);
        validarPosicao(posicao, quantidadeDeItensDoCorredor(corredor), "corredor");
        return quantidadesPorCorredor[inicioDosItensPorCorredor[corredor] + posicao];
    }

    /** Número de corredores que possuem ao menos uma unidade de um item. */
    public int quantidadeDeCorredoresComItem(int item) {
        validarItem(item);
        return inicioDosCorredoresPorItem[item + 1] - inicioDosCorredoresPorItem[item];
    }

    /**
     * Corredor na posição informada da lista de corredores que possuem o item.
     * A lista não tem ordem garantida.
     */
    public int corredorComItem(int item, int posicao) {
        validarItem(item);
        validarPosicao(posicao, quantidadeDeCorredoresComItem(item), "item");
        return corredoresPorItem[inicioDosCorredoresPorItem[item] + posicao];
    }

    /** Quantidade disponível do item no corredor correspondente à posição. */
    public int quantidadeDisponivelDoItem(int item, int posicao) {
        validarItem(item);
        validarPosicao(posicao, quantidadeDeCorredoresComItem(item), "item");
        return quantidadesDosCorredoresPorItem[inicioDosCorredoresPorItem[item] + posicao];
    }

    /** Demanda total de um item, somando todos os pedidos do backlog. */
    public long demandaTotalPorItem(int item) {
        validarItem(item);
        return demandaTotalPorItem[item];
    }

    private static void validarCabecalho(
            List<Map<Integer, Integer>> orders,
            List<Map<Integer, Integer>> aisles,
            int nItems,
            int lb,
            int ub) {
        if (orders == null) {
            throw new IllegalArgumentException("A lista de pedidos não pode ser nula.");
        }
        if (aisles == null) {
            throw new IllegalArgumentException("A lista de corredores não pode ser nula.");
        }
        if (nItems < 0) {
            throw new IllegalArgumentException("O número de itens não pode ser negativo: " + nItems + ".");
        }
        if (lb < 0) {
            throw new IllegalArgumentException("O limite inferior não pode ser negativo: " + lb + ".");
        }
        if (lb > ub) {
            throw new IllegalArgumentException(
                    "O limite inferior (" + lb + ") não pode superar o limite superior (" + ub + ").");
        }
    }

    private static int contarPares(
            List<Map<Integer, Integer>> linhas,
            String tipoDeLinha) {
        long total = 0;
        for (int indice = 0; indice < linhas.size(); indice++) {
            Map<Integer, Integer> linha = linhas.get(indice);
            if (linha == null) {
                throw new IllegalArgumentException(
                        "O " + tipoDeLinha + " " + indice + " não pode ser nulo.");
            }
            total += linha.size();
        }
        if (total > Integer.MAX_VALUE) {
            throw new IllegalArgumentException(
                    "A instância possui pares demais para o formato esparso em int[].");
        }
        return (int) total;
    }

    private static void preencherLinhas(
            List<Map<Integer, Integer>> linhas,
            int nItens,
            String tipoDeLinha,
            int[] inicio,
            int[] itens,
            int[] quantidades,
            int[] totais) {
        int cursor = 0;
        for (int indice = 0; indice < linhas.size(); indice++) {
            inicio[indice] = cursor;
            int total = 0;
            for (Map.Entry<Integer, Integer> entrada : linhas.get(indice).entrySet()) {
                validarPar(entrada, nItens, tipoDeLinha, indice);
                itens[cursor] = entrada.getKey();
                quantidades[cursor] = entrada.getValue();
                total += entrada.getValue();
                cursor++;
            }
            totais[indice] = total;
        }
        inicio[linhas.size()] = cursor;
    }

    private static void validarPar(
            Map.Entry<Integer, Integer> entrada,
            int nItens,
            String tipoDeLinha,
            int indice) {
        if (entrada.getKey() == null || entrada.getValue() == null) {
            throw new IllegalArgumentException(
                    "O " + tipoDeLinha + " " + indice + " possui item ou quantidade nula.");
        }
        int item = entrada.getKey();
        int quantidade = entrada.getValue();
        if (item < 0 || item >= nItens) {
            throw new IllegalArgumentException(
                    "O " + tipoDeLinha + " " + indice + " referencia item inválido: " + item + ".");
        }
        if (quantidade < 0) {
            throw new IllegalArgumentException(
                    "O " + tipoDeLinha + " " + indice + " possui quantidade negativa para o item "
                            + item + ": " + quantidade + ".");
        }
    }

    private static long[] calcularDemandaTotalPorItem(
            int nItens,
            int[] inicioDosItensPorPedido,
            int[] itensPorPedido,
            int[] quantidadesPorPedido) {
        long[] demanda = new long[nItens];
        int numeroDePedidos = inicioDosItensPorPedido.length - 1;
        for (int pedido = 0; pedido < numeroDePedidos; pedido++) {
            for (int posicao = inicioDosItensPorPedido[pedido];
                    posicao < inicioDosItensPorPedido[pedido + 1];
                    posicao++) {
                demanda[itensPorPedido[posicao]] += quantidadesPorPedido[posicao];
            }
        }
        return demanda;
    }

    private static IndicePorItem criarIndicePorItem(
            int nItens,
            int numeroDeCorredores,
            int[] inicioDosItensPorCorredor,
            int[] itensPorCorredor,
            int[] quantidadesPorCorredor) {
        int[] contagemPorItem = new int[nItens];
        for (int corredor = 0; corredor < numeroDeCorredores; corredor++) {
            for (int posicao = inicioDosItensPorCorredor[corredor];
                    posicao < inicioDosItensPorCorredor[corredor + 1];
                    posicao++) {
                contagemPorItem[itensPorCorredor[posicao]]++;
            }
        }

        int[] inicioDosCorredoresPorItem = new int[nItens + 1];
        for (int item = 0; item < nItens; item++) {
            inicioDosCorredoresPorItem[item + 1] = inicioDosCorredoresPorItem[item] + contagemPorItem[item];
        }

        int totalDePares = inicioDosCorredoresPorItem[nItens];
        int[] corredoresPorItem = new int[totalDePares];
        int[] quantidadesDosCorredoresPorItem = new int[totalDePares];
        int[] cursor = Arrays.copyOf(inicioDosCorredoresPorItem, nItens);

        for (int corredor = 0; corredor < numeroDeCorredores; corredor++) {
            for (int posicao = inicioDosItensPorCorredor[corredor];
                    posicao < inicioDosItensPorCorredor[corredor + 1];
                    posicao++) {
                int item = itensPorCorredor[posicao];
                int destino = cursor[item]++;
                corredoresPorItem[destino] = corredor;
                quantidadesDosCorredoresPorItem[destino] = quantidadesPorCorredor[posicao];
            }
        }

        return new IndicePorItem(
                inicioDosCorredoresPorItem,
                corredoresPorItem,
                quantidadesDosCorredoresPorItem);
    }

    private void validarPedido(int pedido) {
        if (pedido < 0 || pedido >= numeroDePedidos) {
            throw new IllegalArgumentException("Pedido inválido: " + pedido + ".");
        }
    }

    private void validarCorredor(int corredor) {
        if (corredor < 0 || corredor >= numeroDeCorredores) {
            throw new IllegalArgumentException("Corredor inválido: " + corredor + ".");
        }
    }

    private void validarItem(int item) {
        if (item < 0 || item >= nItens) {
            throw new IllegalArgumentException("Item inválido: " + item + ".");
        }
    }

    private static void validarPosicao(int posicao, int tamanho, String tipoDeLinha) {
        if (posicao < 0 || posicao >= tamanho) {
            throw new IllegalArgumentException(
                    "Posição inválida para " + tipoDeLinha + ": " + posicao + " (tamanho " + tamanho + ").");
        }
    }

    /** Três vetores CSR que indexam os corredores por item. */
    private record IndicePorItem(int[] inicio, int[] corredores, int[] quantidades) {
    }
}
