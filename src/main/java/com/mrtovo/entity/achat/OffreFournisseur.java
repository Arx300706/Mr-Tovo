package com.mrtovo.entity.achat;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Offre (proforma) d'un fournisseur pour une demande d'achat. */
@Entity
@Table(name = "offre_fournisseur")
@Getter
@Setter
public class OffreFournisseur {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_offre_fournisseur")
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_demande_achat")
    private DemandeAchat demande;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_fournisseur")
    private Fournisseur fournisseur;

    private String referenceProforma;

    /** Délai de livraison en jours. */
    private int delaiLivraison;

    /** Délai de paiement accordé en jours. */
    private int delaiPaiement;

    private BigDecimal montantTotal;

    @Column(columnDefinition = "text")
    private String commentaire;

    /** Comment le fournisseur a répondu : EMAIL, PAPIER ou AUTRE. */
    private String canalReponse = "AUTRE";

    /** Durée de validité de la proforma, en jours (facultatif). */
    private Integer validiteJours;

    /** Proforma PDF jointe par le fournisseur. */
    private String proformaNom;

    @Column(columnDefinition = "bytea")
    private byte[] proformaPdf;

    /** PDF importé manuellement par le fournisseur (facultatif), en plus de la proforma générée. */
    private String proformaImporteNom;

    @Column(columnDefinition = "bytea")
    private byte[] proformaImportePdf;

    public boolean aProformaImportee() {
        return proformaImportePdf != null && proformaImportePdf.length > 0;
    }

    public boolean aProforma() {
        return proformaPdf != null && proformaPdf.length > 0;
    }

    /** Valide : le fournisseur peut livrer toute la quantité à acheter sur chaque ligne (offres anciennes : valides). */
    public boolean estValide() {
        return lignes.stream().noneMatch(l -> l.getQuantiteDisponible() != null
                && l.getQuantiteDisponible() < l.getLigne().getQuantiteAAcheter());
    }

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime dateSaisie;

    public String getLibelleCanal() {
        return switch (canalReponse == null ? "AUTRE" : canalReponse) {
            case "EMAIL" -> "E-mail";
            case "PAPIER" -> "Papier";
            case "PORTAIL" -> "Espace fournisseur";
            default -> "Autre";
        };
    }

    @OneToMany(mappedBy = "offre", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<OffreFournisseurLigne> lignes = new ArrayList<>();
}
