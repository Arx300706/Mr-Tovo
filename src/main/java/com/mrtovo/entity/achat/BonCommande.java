package com.mrtovo.entity.achat;

import com.mrtovo.entity.reference.StatutBonCommande;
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

/** Bon de commande émis au fournisseur retenu, une fois la demande validée par la direction. */
@Entity
@Table(name = "bon_commande")
@Getter
@Setter
public class BonCommande {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_bon_commande")
    private Integer id;

    private String numero;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_demande_achat")
    private DemandeAchat demande;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_offre_fournisseur")
    private OffreFournisseur offre;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_fournisseur")
    private Fournisseur fournisseur;

    private BigDecimal montantTotal;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_statut_bon_commande")
    private StatutBonCommande statut;

    private int delaiPaiement;

    private LocalDate dateLivraisonPrevue;

    public static final String EN_ATTENTE = "EN_ATTENTE";
    public static final String CONFIRMEE = "CONFIRMEE";
    public static final String REFUSEE = "REFUSEE";

    /** Réponse du fournisseur au bon de commande : EN_ATTENTE, CONFIRMEE ou REFUSEE. */
    private String confirmationFournisseur = EN_ATTENTE;

    @Column(columnDefinition = "text")
    private String motifRefus;

    private LocalDateTime dateConfirmation;

    public String getLibelleConfirmation() {
        return switch (confirmationFournisseur == null ? EN_ATTENTE : confirmationFournisseur) {
            case CONFIRMEE -> "Confirmée par le fournisseur";
            case REFUSEE -> "Refusée par le fournisseur";
            default -> "En attente de confirmation du fournisseur";
        };
    }

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime dateEmission;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(insertable = false, updatable = false)
    private LocalDateTime dateModification;

    @OneToMany(mappedBy = "bonCommande", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<BonCommandeLigne> lignes = new ArrayList<>();

    public boolean statutEst(String libelle) {
        return statut != null && statut.getLibelle().equals(libelle);
    }

    /** Montant réellement dû : quantités acceptées (stock utilisable) x prix. Surplus et retours exclus. */
    public BigDecimal montantDu() {
        return lignes.stream().map(BonCommandeLigne::montantAccepte).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
