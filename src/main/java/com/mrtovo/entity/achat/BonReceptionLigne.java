package com.mrtovo.entity.achat;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "bon_reception_ligne")
@Getter
@Setter
public class BonReceptionLigne {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_bon_reception_ligne")
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_bon_reception")
    private BonReception bonReception;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_bon_commande_ligne")
    private BonCommandeLigne ligneCommande;

    /** Quantité écrite sur le BL (null s'il n'y a pas de BL). */
    private Integer quantiteBl;

    private int quantiteComptee;

    private int quantiteAcceptee;

    private int quantiteQuarantaine;

    private int quantiteNonConforme;

    private int quantiteSurplus;

    private String commentaire;
}
