package com.mrtovo.entity.achat;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/** Bon de retour : marchandise renvoyée au fournisseur (non conforme, surplus, quarantaine rejetée, réclamation). */
@Entity
@Table(name = "bon_retour")
@Getter
@Setter
public class BonRetour {

    public static final String NON_CONFORME = "NON_CONFORME";
    public static final String SURPLUS = "SURPLUS";
    public static final String QUARANTAINE_REJET = "QUARANTAINE_REJET";
    public static final String RECLAMATION = "RECLAMATION";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_bon_retour")
    private Integer id;

    private String numero;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_bon_commande_ligne")
    private BonCommandeLigne ligneCommande;

    private int quantite;

    private String motif;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_bon_reception")
    private BonReception bonReception;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_reclamation")
    private Reclamation reclamation;

    private String auteur;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime dateCreation;

    public String getLibelleMotif() {
        return switch (motif) {
            case NON_CONFORME -> "Produit non conforme";
            case SURPLUS -> "Surplus livré";
            case QUARANTAINE_REJET -> "Quarantaine rejetée";
            case RECLAMATION -> "Réclamation";
            default -> motif;
        };
    }
}
