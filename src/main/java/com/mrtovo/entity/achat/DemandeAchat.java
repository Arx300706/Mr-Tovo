package com.mrtovo.entity.achat;

import com.mrtovo.entity.Besoin;
import com.mrtovo.entity.Departement;
import com.mrtovo.entity.Employe;
import com.mrtovo.entity.reference.StatutDemandeAchat;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Expression d'un besoin d'achat par un service, un département ou la direction. */
@Entity
@Table(name = "demande_achat")
@Getter
@Setter
public class DemandeAchat {

    public static final String MATIERE_PREMIERE = "MATIERE_PREMIERE";
    public static final String HORS_MATIERE_PREMIERE = "HORS_MATIERE_PREMIERE";
    public static final String SYSTEME = "SYSTEME";
    public static final String EMAIL = "EMAIL";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_demande_achat")
    private Integer id;

    private String reference;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_demandeur")
    private Employe demandeur;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_departement")
    private Departement departement;

    private String typeAchat;

    private String canal;

    private String objet;

    @Column(columnDefinition = "text")
    private String motif;

    private LocalDate dateSouhaitee;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_besoin")
    private Besoin besoin;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_statut_demande_achat")
    private StatutDemandeAchat statut;

    private LocalDateTime dateControleStock;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_offre_retenue")
    private OffreFournisseur offreRetenue;

    @Column(columnDefinition = "text")
    private String justificationChoix;

    /** Pourquoi le supérieur a demandé une correction (statut « a corriger »). */
    @Column(columnDefinition = "text")
    private String commentaireCorrection;

    /** Photographie de l'analyse comparative au moment du choix (écarts, seuils, pondérations, scores). */
    @Column(columnDefinition = "text")
    private String analyseSnapshot;

    private BigDecimal montantRetenu;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime dateCreation;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(insertable = false, updatable = false)
    private LocalDateTime dateModification;

    @OneToMany(mappedBy = "demande", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<DemandeAchatLigne> lignes = new ArrayList<>();

    public boolean estMatierePremiere() {
        return MATIERE_PREMIERE.equals(typeAchat);
    }

    public boolean statutEst(String libelle) {
        return statut != null && statut.getLibelle().equals(libelle);
    }

    public void ajouterLigne(DemandeAchatLigne ligne) {
        ligne.setDemande(this);
        lignes.add(ligne);
    }

    /** Vrai quand la demande a été contrôlée côté stock. */
    public boolean stockControle() {
        return dateControleStock != null;
    }
}
