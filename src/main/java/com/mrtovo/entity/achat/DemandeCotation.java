package com.mrtovo.entity.achat;

import com.mrtovo.entity.Employe;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/** Demande de cotation envoyée par le service achats à un fournisseur, avant de recevoir sa proforma. */
@Entity
@Table(name = "demande_cotation")
@Getter
@Setter
public class DemandeCotation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_demande_cotation")
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_demande_achat")
    private DemandeAchat demande;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_fournisseur")
    private Fournisseur fournisseur;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_expediteur")
    private Employe expediteur;

    private String emailStatut;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime dateEnvoi;

    public String getLibelleEmail() {
        if (emailStatut == null) {
            return "—";
        }
        return switch (emailStatut) {
            case "ENVOYE" -> "Envoyée par e-mail";
            case "NON_CONFIGURE" -> "À transmettre manuellement (messagerie non configurée)";
            case "SANS_ADRESSE" -> "À transmettre manuellement (pas d'e-mail du fournisseur)";
            default -> "Échec de l'envoi : à transmettre manuellement";
        };
    }
}
