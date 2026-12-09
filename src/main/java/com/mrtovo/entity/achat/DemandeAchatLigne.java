package com.mrtovo.entity.achat;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "demande_achat_ligne")
@Getter
@Setter
public class DemandeAchatLigne {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_demande_achat_ligne")
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_demande_achat")
    private DemandeAchat demande;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_article")
    private Article article;

    private int quantiteDemandee;

    /** Quantité servie depuis le stock lors du contrôle. */
    private int quantiteStock;

    /** Quantité à commander aux fournisseurs (demandée - servie par le stock). */
    @Column(name = "quantite_a_acheter")
    private int quantiteAAcheter;
}
