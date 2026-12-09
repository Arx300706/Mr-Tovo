package com.mrtovo.entity.achat;

import com.mrtovo.entity.Employe;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Bon de réception (BR) établi par le réceptionnaire ; le bon de livraison (BL) du livreur est facultatif. */
@Entity
@Table(name = "bon_reception")
@Getter
@Setter
public class BonReception {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_bon_reception")
    private Integer id;

    private String numero;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_bon_commande")
    private BonCommande bonCommande;

    private String numeroBl;

    private LocalDate dateReception;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_receptionnaire")
    private Employe receptionnaire;

    /** Vrai quand le BL ne correspond pas au BR (quantité). */
    private boolean ecartBl;

    @Column(columnDefinition = "text")
    private String commentaire;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime dateCreation;

    @OneToMany(mappedBy = "bonReception", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<BonReceptionLigne> lignes = new ArrayList<>();
}
