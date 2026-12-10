package com.mrtovo.entity.achat;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Un règlement (total ou partiel) d'une facture fournisseur. */
@Entity
@Table(name = "paiement_facture")
@Getter
@Setter
public class PaiementFacture {

    public static final java.util.List<String> MODES = java.util.List.of("VIREMENT", "CHEQUE", "ESPECES", "MOBILE_MONEY", "AUTRE");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_paiement_facture")
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_facture")
    private Facture facture;

    private BigDecimal montant;

    private LocalDate datePaiement;

    private String modePaiement;

    private String reference;

    private String auteur;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime dateSaisie;

    public String getLibelleMode() {
        return switch (modePaiement) {
            case "VIREMENT" -> "Virement";
            case "CHEQUE" -> "Chèque";
            case "ESPECES" -> "Espèces";
            case "MOBILE_MONEY" -> "Mobile money";
            default -> "Autre";
        };
    }
}
