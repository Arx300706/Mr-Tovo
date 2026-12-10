package com.mrtovo.entity.achat;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.time.LocalDateTime;

/** Article du catalogue, avec ses deux stocks : utilisable et quarantaine. */
@Entity
@Table(name = "article")
@Getter
@Setter
public class Article {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_article")
    private Integer id;

    private String code;

    private String libelle;

    private String unite;

    private boolean estMatierePremiere;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_categorie_article")
    private CategorieArticle categorie;

    private int quantiteUtilisable;

    private int quantiteQuarantaine;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(insertable = false, updatable = false)
    private LocalDateTime dateModification;

    public String getDesignation() {
        return code + " — " + libelle;
    }
}
