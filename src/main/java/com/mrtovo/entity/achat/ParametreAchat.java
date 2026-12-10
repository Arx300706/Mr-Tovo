package com.mrtovo.entity.achat;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** Paramètre du workflow d'achat (clé / valeur), modifiable par la direction financière. */
@Entity
@Table(name = "parametre_achat")
@Getter
@Setter
public class ParametreAchat {

    public static final String SEUIL_VALIDATION = "seuil_validation";
    public static final String NB_MIN_FOURNISSEURS = "nb_min_fournisseurs";
    public static final String ECART_PRIX_PCT = "ecart_prix_pct";
    public static final String ECART_LIVRAISON_JOURS = "ecart_livraison_jours";
    public static final String ECART_PAIEMENT_JOURS = "ecart_paiement_jours";
    public static final String ORDRE_PRIORITE = "ordre_priorite";
    public static final String BLOCAGE_PAIEMENT_RECLAMATION = "blocage_paiement_reclamation";

    public static final String POIDS_PRIX = "poids_prix";
    public static final String POIDS_LIVRAISON = "poids_livraison";
    public static final String POIDS_PAIEMENT = "poids_paiement";

    @Id
    private String cle;

    private String valeur;

    private String description;
}
