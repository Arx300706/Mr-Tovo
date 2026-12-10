package com.mrtovo.entity.reference;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "statut_demande_achat")
@Getter
@Setter
public class StatutDemandeAchat {

    public static final String CREE = "cree";
    public static final String VALIDEE_SUPERIEUR = "validee superieur";
    public static final String SATISFAITE_STOCK = "satisfaite par le stock";
    public static final String CONSULTATION = "consultation fournisseurs";
    public static final String A_VALIDER_COMPTABLE = "a valider comptable";
    public static final String A_VALIDER_DAF = "a valider directeur financier";
    public static final String A_VALIDER_DIRECTION = "a valider direction";
    public static final String COMMANDEE = "commandee";
    public static final String REFUSEE = "refusee";
    public static final String A_CORRIGER = "a corriger";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_statut_demande_achat")
    private Integer id;

    private String libelle;
}
