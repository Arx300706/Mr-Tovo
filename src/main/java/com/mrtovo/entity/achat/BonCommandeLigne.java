package com.mrtovo.entity.achat;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Ligne de commande. Suivi des quantités :
 * reliquat = commandée - reçue (utilisable) - en quarantaine ; le surplus et les retours ne comptent pas.
 */
@Entity
@Table(name = "bon_commande_ligne")
@Getter
@Setter
public class BonCommandeLigne {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_bon_commande_ligne")
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_bon_commande")
    private BonCommande bonCommande;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_article")
    private Article article;

    private int quantiteCommandee;

    private BigDecimal prixUnitaire;

    private int quantiteRecue;

    private int quantiteQuarantaine;

    private int quantiteRetournee;

    private int quantiteSurplus;

    /** Produits restant à livrer. */
    public int reliquat() {
        return Math.max(0, quantiteCommandee - quantiteRecue - quantiteQuarantaine);
    }

    public BigDecimal montantCommande() {
        return prixUnitaire.multiply(BigDecimal.valueOf(quantiteCommandee));
    }

    /** Montant payable : on ne paie jamais plus que la quantité commandée. */
    public BigDecimal montantAccepte() {
        return prixUnitaire.multiply(BigDecimal.valueOf(Math.min(quantiteRecue, quantiteCommandee)));
    }
}
