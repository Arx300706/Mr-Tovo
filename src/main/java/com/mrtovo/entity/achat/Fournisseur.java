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
}
