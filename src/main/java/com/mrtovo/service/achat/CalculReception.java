package com.mrtovo.service.achat;

import com.mrtovo.exception.RegleMetierException;

/**
 * Répartition d'une quantité comptée à la réception.
 * <ul>
 *   <li>surplus : ce qui dépasse le reliquat (on n'accepte et ne paie que la quantité commandée) ;</li>
 *   <li>non conforme : refusé, fait l'objet d'un bon de retour ;</li>
 *   <li>quarantaine : substitution ou produit douteux, en attente de décision ;</li>
 *   <li>acceptée : le reste, versé au stock utilisable.</li>
 * </ul>
 */
public record CalculReception(int surplus, int acceptee, int quarantaine, int nonConforme) {

    public static CalculReception calculer(int reliquat, int comptee, int nonConforme, int quarantaine) {
        if (comptee < 0 || nonConforme < 0 || quarantaine < 0) {
            throw new RegleMetierException("Les quantités ne peuvent pas être négatives");
        }
        int surplus = Math.max(0, comptee - Math.max(0, reliquat));
        int valides = comptee - surplus;
        if (nonConforme + quarantaine > valides) {
            throw new RegleMetierException("Les quantités non conformes et en quarantaine (" + (nonConforme + quarantaine)
                    + ") dépassent la quantité acceptable (" + valides + ")");
        }
        return new CalculReception(surplus, valides - nonConforme - quarantaine, quarantaine, nonConforme);
    }
}
