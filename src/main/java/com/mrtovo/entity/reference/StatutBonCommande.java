package com.mrtovo.entity.reference;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "statut_bon_commande")
@Getter
@Setter
public class StatutBonCommande {

    public static final String EMIS = "emis";
    public static final String PARTIELLEMENT_RECU = "partiellement recu";
    public static final String RECU = "recu";
    public static final String PAYE = "paye";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_statut_bon_commande")
    private Integer id;

    private String libelle;
}
