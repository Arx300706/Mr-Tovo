package com.mrtovo.entity.achat;

import com.mrtovo.entity.reference.StatutFacture;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Facture du fournisseur (une par bon de commande), contrôlée avant paiement. */
@Entity
@Table(name = "facture")
@Getter
@Setter
public class Facture {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_facture")
    private Integer id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_bon_commande")
    private BonCommande bonCommande;

    private String numeroFacture;

    private LocalDate dateFacture;

    private BigDecimal montant;

    /** Avoir émis par le fournisseur : déduit du montant dû. */
    private String numeroAvoir;

    private BigDecimal montantAvoir = BigDecimal.ZERO;

    @OneToMany(mappedBy = "facture", cascade = CascadeType.ALL)
    @OrderBy("id")
    private java.util.List<PaiementFacture> paiements = new java.util.ArrayList<>();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_statut_facture")
    private StatutFacture statut;

    @Column(columnDefinition = "text")
    private String resultatControle;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime dateSaisie;

    private LocalDateTime datePaiement;

    /** Montant net à payer : facture moins avoir. */
    public BigDecimal montantNet() {
        return montant.subtract(montantAvoir == null ? BigDecimal.ZERO : montantAvoir);
    }

    public BigDecimal montantPaye() {
        return paiements.stream().map(PaiementFacture::getMontant).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public BigDecimal resteDu() {
        return montantNet().subtract(montantPaye());
    }

    /** Facture dont le règlement est commencé ou terminé : plus de modification possible. */
    public boolean reglementCommence() {
        return statutEst(com.mrtovo.entity.reference.StatutFacture.PAYEE)
                || statutEst(com.mrtovo.entity.reference.StatutFacture.PARTIELLEMENT_PAYEE);
    }

    public boolean statutEst(String libelle) {
        return statut != null && statut.getLibelle().equals(libelle);
    }
}
