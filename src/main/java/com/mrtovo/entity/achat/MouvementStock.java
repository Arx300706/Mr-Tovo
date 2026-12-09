package com.mrtovo.entity.achat;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/** Ligne du journal de stock : quantite > 0 pour une entrée, < 0 pour une sortie. */
@Entity
@Table(name = "mouvement_stock")
@Getter
@Setter
public class MouvementStock {

    public static final String UTILISABLE = "UTILISABLE";
    public static final String QUARANTAINE = "QUARANTAINE";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_mouvement_stock")
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_article")
    private Article article;

    private String stock;

    private int quantite;

    private String type;

    private String reference;

    private String auteur;

    @CreationTimestamp
    @Column(name = "date_mouvement", updatable = false)
    private LocalDateTime date;
}
