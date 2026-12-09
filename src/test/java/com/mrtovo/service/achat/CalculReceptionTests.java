package com.mrtovo.service.achat;

import com.mrtovo.exception.RegleMetierException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CalculReceptionTests {

    @Test
    void livraisonConforme() {
        var c = CalculReception.calculer(100, 100, 0, 0);
        assertThat(c).isEqualTo(new CalculReception(0, 100, 0, 0));
    }

    @Test
    void livraisonPartielleLaisseUnReliquat() {
        var c = CalculReception.calculer(100, 60, 0, 0);
        assertThat(c.acceptee()).isEqualTo(60);
        assertThat(c.surplus()).isZero();
    }

    @Test
    void leSurplusN_estNiAccepteNiPaye() {
        var c = CalculReception.calculer(100, 120, 0, 0);
        assertThat(c.acceptee()).isEqualTo(100);
        assertThat(c.surplus()).isEqualTo(20);
    }

    @Test
    void nonConformeEtQuarantaineSontSeparesDuStockUtilisable() {
        var c = CalculReception.calculer(100, 100, 10, 5);
        assertThat(c).isEqualTo(new CalculReception(0, 85, 5, 10));
    }

    @Test
    void leSurplusNePeutPasEtreNonConforme() {
        // 120 comptés pour un reliquat de 100 : seuls 100 sont acceptables, donc 101 non conformes est impossible
        assertThatThrownBy(() -> CalculReception.calculer(100, 120, 101, 0)).isInstanceOf(RegleMetierException.class);
    }

    @Test
    void quantitesNegativesRefusees() {
        assertThatThrownBy(() -> CalculReception.calculer(10, -1, 0, 0)).isInstanceOf(RegleMetierException.class);
    }

    @Test
    void reliquatNulToutEstSurplus() {
        var c = CalculReception.calculer(0, 5, 0, 0);
        assertThat(c.surplus()).isEqualTo(5);
        assertThat(c.acceptee()).isZero();
    }
}
