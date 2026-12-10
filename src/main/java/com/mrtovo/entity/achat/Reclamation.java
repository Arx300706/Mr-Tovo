package com.mrtovo.entity.achat;

import com.mrtovo.entity.Employe;
import com.mrtovo.entity.reference.StatutReclamation;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/** Réclamation adressée à un fournisseur, déclenchée depuis une ligne de commande. */
@Entity
@Table(name = "reclamation")
@Getter
@Setter
public class Reclamation {

    public static final String MAUVAISE_QUALITE = "MAUVAISE_QUALITE";
    public static final String RETARD_LIVRAISON = "RETARD_LIVRAISON";
    public static final String ANOMALIE = "ANOMALIE";
    public static final String DETERIORATION = "DETERIORATION";
    public static final String NON_CONFORMITE = "NON_CONFORMITE";
    public static final String QUANTITE_MANQUANTE = "QUANTITE_MANQUANTE";
    public static final String DEFAUT_FONCTIONNEMENT = "DEFAUT_FONCTIONNEMENT";
    public static final String AUTRE = "AUTRE";
    /** Causes pour lesquelles les produits défectueux sont sortis du stock utilisable et renvoyés. */
    public static final java.util.List<String> CAUSES_AVEC_RETOUR =
            java.util.List.of(MAUVAISE_QUALITE, DETERIORATION, DEFAUT_FONCTIONNEMENT);
    public static final java.util.List<String> CAUSES = java.util.List.of(DETERIORATION, MAUVAISE_QUALITE,
            NON_CONFORMITE, QUANTITE_MANQUANTE, DEFAUT_FONCTIONNEMENT, RETARD_LIVRAISON, ANOMALIE, AUTRE);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_reclamation")
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_bon_commande_ligne")
    private BonCommandeLigne ligneCommande;

    private String cause;

    @Column(columnDefinition = "text")
    private String description;

    private Integer quantiteConcernee;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_statut_reclamation")
    private StatutReclamation statut;

    private String emailStatut;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_auteur")
    private Employe auteur;

    @Column(columnDefinition = "text")
    private String resolution;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime dateCreation;

    private LocalDateTime dateResolution;

    /** Réponse du fournisseur depuis son espace. */
    @Column(columnDefinition = "text")
    private String reponseFournisseur;

    /** REMPLACEMENT, AVOIR, REPARATION, REFUS ou AUTRE. */
    private String solutionFournisseur;

    private LocalDateTime dateReponse;

    /** Échanges avec le fournisseur, du plus ancien au plus récent. */
    @OneToMany(mappedBy = "reclamation")
    @OrderBy("dateMessage ASC, id ASC")
    private java.util.List<ReclamationMessage> messages = new java.util.ArrayList<>();

    public boolean estRepondue() {
        return reponseFournisseur != null;
    }

    /** Référence lisible, ex. REC-2026-0012. */
    public String getReference() {
        int annee = dateCreation != null ? dateCreation.getYear() : java.time.Year.now().getValue();
        return String.format("REC-%d-%04d", annee, id == null ? 0 : id);
    }

    /** Produits encore à livrer sur la ligne concernée. */
    public int getQuantiteRestanteALivrer() {
        return ligneCommande.reliquat();
    }

    public boolean retourneDesProduits() {
        return CAUSES_AVEC_RETOUR.contains(cause) && quantiteConcernee != null;
    }

    public String getLibelleSolution() {
        return libelleSolution(solutionFournisseur);
    }

    public static String libelleSolution(String solution) {
        if (solution == null) {
            return "—";
        }
        return switch (solution) {
            case "REMPLACEMENT" -> "Remplacement accepté";
            case "AVOIR" -> "Avoir accepté";
            case "REPARATION" -> "Réparation proposée";
            case "REFUS" -> "Réclamation refusée";
            case "LIVRAISON" -> "Livraison des quantités manquantes";
            default -> "Autre solution à négocier";
        };
    }

    /** Vrai tant que la réclamation n'est pas résolue (elle bloque alors le paiement, selon le paramètre). */
    public boolean estOuverte() {
        return statut != null && !StatutReclamation.RESOLUE.equals(statut.getLibelle());
    }

    public boolean estResolue() {
        return !estOuverte();
    }

    public boolean estEnCours() {
        return statut != null && StatutReclamation.EN_COURS.equals(statut.getLibelle());
    }

    public String getLibelleCause() {
        return switch (cause) {
            case MAUVAISE_QUALITE -> "Mauvaise qualité";
            case RETARD_LIVRAISON -> "Retard de livraison";
            case ANOMALIE -> "Anomalie";
            case DETERIORATION -> "Détérioration";
            case NON_CONFORMITE -> "Non-conformité";
            case QUANTITE_MANQUANTE -> "Quantité manquante";
            case DEFAUT_FONCTIONNEMENT -> "Défaut de fonctionnement";
            case AUTRE -> "Autre problème";
            default -> cause;
        };
    }

    public String getLibelleEmail() {
        if (emailStatut == null) {
            return "—";
        }
        return switch (emailStatut) {
            case "ENVOYE" -> "E-mail envoyé au fournisseur";
            default -> "Aucun e-mail envoyé (facultatif : la réclamation est transmise dans l'espace fournisseur)";
        };
    }
}
