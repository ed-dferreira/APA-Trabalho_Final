package org.sbpo2025.challenge.core;

/**
 * Seleção dinâmica de corredores: cobre o déficit de itens da solução e
 * remove corredores que se tornaram redundantes.
 *
 * <p>O estoque útil de um corredor é medido contra o déficit atual da wave,
 * não contra o estoque total do armazém. A classe não mantém estado próprio:
 * toda consulta parte da {@link Instancia} associada à {@link Solucao}.
 */
public class CoberturaDeCorredores {

    /**
     * Calcula o estoque útil de um corredor para o déficit atual da solução.
     *
     * <p>Para cada item do corredor que ainda tem déficit, soma
     * {@code min(quantidade no corredor, déficit do item)}. Itens já cobertos
     * pela oferta atual são ignorados. A solução não é alterada.
     *
     * <p>A pontuação mede apenas o valor. Empates entre corredores devem ser
     * resolvidos de forma determinística pelo menor índice de corredor em quem
     * faz a seleção.
     *
     * @param corredor identificador do corredor
     * @param solucao  solução com a demanda e a oferta atuais
     * @return soma das quantidades úteis do corredor para o déficit atual
     * @throws IllegalArgumentException se a solução for nula ou o corredor for
     *                                  inválido
     */
    public int pontuarCorredor(int corredor, Solucao solucao) {
        if (solucao == null) {
            throw new IllegalArgumentException("A solução não pode ser nula.");
        }

        Instancia instancia = solucao.instancia();
        int pontuacao = 0;
        int quantidadeDeItens = instancia.quantidadeDeItensDoCorredor(corredor);
        for (int posicao = 0; posicao < quantidadeDeItens; posicao++) {
            int item = instancia.itemDoCorredor(corredor, posicao);
            int deficit = solucao.demandaPorItem(item) - solucao.ofertaPorItem(item);
            if (deficit <= 0) {
                continue;
            }

            int quantidadeNoCorredor = instancia.quantidadeDoItemDoCorredor(corredor, posicao);
            pontuacao += Math.min(quantidadeNoCorredor, deficit);
        }
        return pontuacao;
    }
}
