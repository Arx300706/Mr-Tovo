package com.mrtovo.entity.achat;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "fournisseur")
@Getter
@Setter
public class Fournisseur {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_fournisseur")
    private Integer id;

    private String nom;

    private String email;

    private String telephone;

    private String adresse;

    private boolean estActif = true;

    /** Mot de passe (BCrypt) de l'espace fournisseur ; l'identifiant de connexion est l'e-mail. */
    private String motDePasse;

    /** Catégories d'articles que le fournisseur commercialise. */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "fournisseur_categorie",
            joinColumns = @JoinColumn(name = "id_fournisseur"),
            inverseJoinColumns = @JoinColumn(name = "id_categorie_article"))
    @OrderBy("libelle")
    private java.util.Set<CategorieArticle> categories = new java.util.LinkedHashSet<>();

    /** Compatible si le fournisseur couvre toutes les catégories données (un article sans catégorie ne limite rien). */
    public boolean couvre(java.util.Collection<Integer> idsCategories) {
        java.util.Set<Integer> miennes = new java.util.HashSet<>();
        categories.forEach(c -> miennes.add(c.getId()));
        return miennes.containsAll(idsCategories);
    }
}
