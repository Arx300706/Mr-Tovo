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

    public boolean estOuverte() {
        return statut != null && StatutReclamation.OUVERTE.equals(statut.getLibelle());
    }

    public String getLibelleCause() {
        return switch (cause) {
            case MAUVAISE_QUALITE -> "Mauvaise qualité";
            case RETARD_LIVRAISON -> "Retard de livraison";
            case ANOMALIE -> "Anomalie";
            default -> cause;
        };
    }

    public String getLibelleEmail() {
        if (emailStatut == null) {
            return "—";
        }
        return switch (emailStatut) {
            case "ENVOYE" -> "E-mail envoyé au fournisseur";
            case "NON_CONFIGURE" -> "E-mail non envoyé (serveur de messagerie non configuré)";
            case "SANS_ADRESSE" -> "E-mail non envoyé (fournisseur sans adresse e-mail)";
            default -> "Échec de l'envoi de l'e-mail";
        };
    }
}
