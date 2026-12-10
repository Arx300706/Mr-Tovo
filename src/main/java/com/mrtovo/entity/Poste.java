package com.mrtovo.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.time.LocalDateTime;

@Entity
@Table(name = "poste")
@Getter
@Setter
public class Poste {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_poste")
    private Integer id;

    private String libelle;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_departement")
    private Departement departement;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_service")
    private ServiceEntreprise service;

    private boolean estManager;

    private boolean estDirecteur;

    private boolean estOccupe;

    /** Chef comptable : valide les demandes d'achat dont le montant ne dépasse pas le seuil. */
    private boolean estChefComptable;

    /** Magasinier : enregistre les réceptions de marchandises. */
    private boolean estMagasinier;

    private boolean estActif = true;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(insertable = false, updatable = false)
    private LocalDateTime dateModification;
}
