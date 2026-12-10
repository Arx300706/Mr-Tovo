package com.mrtovo.entity.achat;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** Catégorie d'articles (informatique, papeterie, mobilier, matière première…) : sert à choisir les fournisseurs compatibles. */
@Entity
@Table(name = "categorie_article")
@Getter
@Setter
public class CategorieArticle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_categorie_article")
    private Integer id;

    private String libelle;
}
