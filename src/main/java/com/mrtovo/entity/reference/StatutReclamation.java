package com.mrtovo.entity.reference;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "statut_reclamation")
@Getter
@Setter
public class StatutReclamation {

    public static final String OUVERTE = "ouverte";
    public static final String REPONSE_RECUE = "reponse fournisseur recue";
    public static final String EN_COURS = "en cours de resolution";
    public static final String RESOLUE = "resolue";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_statut_reclamation")
    private Integer id;

    private String libelle;
}
