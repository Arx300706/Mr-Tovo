package com.mrtovo.entity.reference;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "statut_facture")
@Getter
@Setter
public class StatutFacture {

    public static final String ENREGISTREE = "enregistree";
    public static final String CONFORME = "conforme";
    public static final String NON_CONFORME = "non conforme";
    public static final String PAYEE = "payee";
    public static final String PARTIELLEMENT_PAYEE = "partiellement payee";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_statut_facture")
    private Integer id;

    private String libelle;
}
