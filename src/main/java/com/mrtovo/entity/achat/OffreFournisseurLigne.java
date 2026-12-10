package com.mrtovo.entity.achat;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "offre_fournisseur_ligne")
@Getter
@Setter
public class OffreFournisseurLigne {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_offre_fournisseur_ligne")
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_offre_fournisseur")
    private OffreFournisseur offre;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_demande_achat_ligne")
    private DemandeAchatLigne ligne;

    private BigDecimal prixUnitaire;

    /** Quantité que le fournisseur peut livrer (null = non renseignée, offre saisie avant cette évolution). */
    private Integer quantiteDisponible;
}
