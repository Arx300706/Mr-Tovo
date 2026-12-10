package com.mrtovo.service.achat;

import com.mrtovo.service.achat.SelectionFournisseur.Critere;
import com.mrtovo.service.achat.SelectionFournisseur.Regles;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SelectionFournisseurTests {

    private static final Regles SANS_TOLERANCE = new Regles(BigDecimal.ZERO, 0, 0, SelectionFournisseur.ORDRE_PAR_DEFAUT);

    private static Critere offre(int id, String total, int livraison, int paiement) {
        return new Critere(id, new BigDecimal(total), livraison, paiement);
    }

    @Test
    void aucuneOffre() {
        assertThat(SelectionFournisseur.meilleure(List.of(), SANS_TOLERANCE)).isNull();
    }

    @Test
    void lePrixTotalLePlusBasGagne() {
        var offres = List.of(offre(1, "1000", 2, 30), offre(2, "900", 10, 0), offre(3, "950", 1, 60));
        assertThat(SelectionFournisseur.meilleure(offres, SANS_TOLERANCE)).isEqualTo(2);
    }

    @Test
    void aPrixEgalLaLivraisonLaPlusRapideGagne() {
        var offres = List.of(offre(1, "1000", 7, 60), offre(2, "1000", 3, 0), offre(3, "1000", 5, 90));
        assertThat(SelectionFournisseur.meilleure(offres, SANS_TOLERANCE)).isEqualTo(2);
    }

    @Test
    void aPrixEtDelaiEgauxLePaiementLePlusLongGagne() {
        var offres = List.of(offre(1, "1000", 3, 15), offre(2, "1000", 3, 45), offre(3, "1000", 3, 30));
        assertThat(SelectionFournisseur.meilleure(offres, SANS_TOLERANCE)).isEqualTo(2);
    }

    @Test
    void sousLeSeuilDEcartDePrixLesOffresSontAEgalite() {
        // 1 030 est à 3 % de 1 000 : avec un seuil de 5 %, on départage sur la livraison
        var regles = new Regles(new BigDecimal("5"), 0, 0, SelectionFournisseur.ORDRE_PAR_DEFAUT);
        var offres = List.of(offre(1, "1000", 10, 30), offre(2, "1030", 2, 30));
        assertThat(SelectionFournisseur.meilleure(offres, regles)).isEqualTo(2);
    }

    @Test
    void auDessusDuSeuilDEcartDePrixLeMoinsCherResteGagnant() {
        var regles = new Regles(new BigDecimal("5"), 0, 0, SelectionFournisseur.ORDRE_PAR_DEFAUT);
        var offres = List.of(offre(1, "1000", 10, 30), offre(2, "1200", 2, 30));
        assertThat(SelectionFournisseur.meilleure(offres, regles)).isEqualTo(1);
    }

    @Test
    void lOrdreDePrioriteEstParametrable() {
        var regles = new Regles(BigDecimal.ZERO, 0, 0, List.of("LIVRAISON", "PRIX", "PAIEMENT"));
        var offres = List.of(offre(1, "900", 10, 30), offre(2, "1000", 2, 30));
        assertThat(SelectionFournisseur.meilleure(offres, regles)).isEqualTo(2);
    }

    @Test
    void ordreIncompletOuInvalideEstCompleteParDefaut() {
        assertThat(SelectionFournisseur.completer(List.of("paiement", "n'importe quoi", "PAIEMENT")))
                .containsExactly("PAIEMENT", "PRIX", "LIVRAISON");
    }

    @Test
    void ecartsCalculesSurLeMontantTotal() {
        var offres = List.of(offre(1, "1000", 2, 60), offre(2, "1100", 5, 30));
        var regles = new Regles(new BigDecimal("5"), 2, 10, SelectionFournisseur.ORDRE_PAR_DEFAUT);
        var ecarts = SelectionFournisseur.ecarts(offres.get(1), offres, regles);
        assertThat(ecarts.prixPct()).isEqualByComparingTo("10.0");
        assertThat(ecarts.livraisonJours()).isEqualTo(3);
        assertThat(ecarts.paiementJours()).isEqualTo(30);
        assertThat(ecarts.prixHorsSeuil()).isTrue();
        assertThat(ecarts.livraisonHorsSeuil()).isTrue();
        assertThat(ecarts.paiementHorsSeuil()).isTrue();

        var meilleure = SelectionFournisseur.ecarts(offres.get(0), offres, regles);
        assertThat(meilleure.prixPct()).isEqualByComparingTo("0");
        assertThat(meilleure.prixHorsSeuil()).isFalse();
    }

    @Test
    void scoreMulticritereDeLExempleDeLaSpecification() {
        var a = offre(1, "10000000", 5, 30);
        var b = offre(2, "9500000", 10, 0);
        var c = offre(3, "10500000", 3, 60);
        var toutes = List.of(a, b, c);
        var poids = SelectionFournisseur.Poids.DEFAUT;
        assertThat(SelectionFournisseur.score(a, toutes, poids)).isEqualByComparingTo("75.50");
        assertThat(SelectionFournisseur.score(b, toutes, poids)).isEqualByComparingTo("59.00");
        assertThat(SelectionFournisseur.score(c, toutes, poids)).isEqualByComparingTo("95.24");
    }

    @Test
    void scoreSansDivisionParZeroQuandToutEstEgalOuNul() {
        var a = offre(1, "100", 0, 0);
        var b = offre(2, "100", 0, 0);
        assertThat(SelectionFournisseur.score(a, List.of(a, b), SelectionFournisseur.Poids.DEFAUT)).isEqualByComparingTo("100.00");
        var seule = offre(3, "0", 0, 0);
        assertThat(SelectionFournisseur.score(seule, List.of(seule), SelectionFournisseur.Poids.DEFAUT)).isEqualByComparingTo("100.00");
    }
}
