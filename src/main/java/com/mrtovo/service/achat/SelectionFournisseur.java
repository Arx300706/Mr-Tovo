package com.mrtovo.service.achat;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Proposition du fournisseur le plus avantageux.
 * <p>
 * Les critères sont examinés dans l'ordre de priorité (par défaut PRIX, LIVRAISON, PAIEMENT).
 * Deux offres sont « à égalité » sur un critère quand leur écart reste sous le seuil paramétré : on
 * passe alors au critère suivant. Le prix est toujours comparé sur le <b>montant total</b> de l'offre,
 * jamais sur le prix unitaire.
 * <ul>
 *   <li>PRIX : montant total le plus bas</li>
 *   <li>LIVRAISON : délai de livraison le plus court</li>
 *   <li>PAIEMENT : délai de paiement le plus long</li>
 * </ul>
 */
public final class SelectionFournisseur {

    public static final String PRIX = "PRIX";
    public static final String LIVRAISON = "LIVRAISON";
    public static final String PAIEMENT = "PAIEMENT";
    public static final List<String> ORDRE_PAR_DEFAUT = List.of(PRIX, LIVRAISON, PAIEMENT);

    private SelectionFournisseur() {
    }

    /** Ce qui compte dans une offre : son total et ses deux délais (en jours). */
    public record Critere(Integer idOffre, BigDecimal total, int livraison, int paiement) {
    }

    /** Seuils d'écart (sous lesquels deux offres sont à égalité) et ordre de priorité des critères. */
    public record Regles(BigDecimal ecartPrixPct, int ecartLivraison, int ecartPaiement, List<String> ordre) {
    }

    /** KPI d'écart d'une offre par rapport à la meilleure valeur de chaque critère. */
    public record Ecarts(BigDecimal prixPct, int livraisonJours, int paiementJours,
                         boolean prixHorsSeuil, boolean livraisonHorsSeuil, boolean paiementHorsSeuil) {
    }

    /** Identifiant de l'offre proposée, ou null s'il n'y a aucune offre. */
    public static Integer meilleure(List<Critere> offres, Regles regles) {
        if (offres == null || offres.isEmpty()) {
            return null;
        }
        List<String> ordre = completer(regles.ordre());
        List<Critere> candidates = new ArrayList<>(offres);
        for (String critere : ordre) {
            if (candidates.size() == 1) {
                break;
            }
            candidates = switch (critere) {
                case PRIX -> {
                    BigDecimal min = candidates.stream().map(Critere::total).min(BigDecimal::compareTo).orElseThrow();
                    BigDecimal plafond = min.multiply(BigDecimal.ONE.add(
                            regles.ecartPrixPct().divide(BigDecimal.valueOf(100), 10, RoundingMode.HALF_UP)));
                    yield candidates.stream().filter(o -> o.total().compareTo(plafond) <= 0).toList();
                }
                case LIVRAISON -> {
                    int min = candidates.stream().mapToInt(Critere::livraison).min().orElseThrow();
                    yield candidates.stream().filter(o -> o.livraison() <= min + regles.ecartLivraison()).toList();
                }
                default -> {
                    int max = candidates.stream().mapToInt(Critere::paiement).max().orElseThrow();
                    yield candidates.stream().filter(o -> o.paiement() >= max - regles.ecartPaiement()).toList();
                }
            };
        }
        // Départage final, valeurs exactes, dans l'ordre de priorité
        Comparator<Critere> comparateur = (a, b) -> 0;
        for (String critere : ordre) {
            Comparator<Critere> suivant = switch (critere) {
                case PRIX -> Comparator.comparing(Critere::total);
                case LIVRAISON -> Comparator.comparingInt(Critere::livraison);
                default -> Comparator.comparingInt(Critere::paiement).reversed();
            };
            comparateur = comparateur.thenComparing(suivant);
        }
        return candidates.stream()
                .sorted(comparateur.thenComparing(Critere::idOffre, Comparator.nullsLast(Comparator.naturalOrder())))
                .findFirst().orElseThrow().idOffre();
    }

    /** Écarts d'une offre par rapport au meilleur prix, au délai de livraison le plus court et au paiement le plus long. */
    public static Ecarts ecarts(Critere offre, List<Critere> toutes, Regles regles) {
        BigDecimal minTotal = toutes.stream().map(Critere::total).min(BigDecimal::compareTo).orElse(offre.total());
        int minLivraison = toutes.stream().mapToInt(Critere::livraison).min().orElse(offre.livraison());
        int maxPaiement = toutes.stream().mapToInt(Critere::paiement).max().orElse(offre.paiement());
        BigDecimal pct = minTotal.signum() == 0 ? BigDecimal.ZERO
                : offre.total().subtract(minTotal).multiply(BigDecimal.valueOf(100))
                .divide(minTotal, 1, RoundingMode.HALF_UP);
        int livraison = offre.livraison() - minLivraison;
        int paiement = maxPaiement - offre.paiement();
        return new Ecarts(pct, livraison, paiement,
                pct.compareTo(regles.ecartPrixPct()) > 0,
                livraison > regles.ecartLivraison(),
                paiement > regles.ecartPaiement());
    }

    /** Garde les critères connus, sans doublon, puis ajoute ceux qui manquent dans l'ordre par défaut. */
    static List<String> completer(List<String> ordre) {
        List<String> resultat = new ArrayList<>();
        if (ordre != null) {
            for (String c : ordre) {
                String valeur = c == null ? "" : c.trim().toUpperCase();
                if (ORDRE_PAR_DEFAUT.contains(valeur) && !resultat.contains(valeur)) {
                    resultat.add(valeur);
                }
            }
        }
        ORDRE_PAR_DEFAUT.stream().filter(c -> !resultat.contains(c)).forEach(resultat::add);
        return resultat;
    }
}
