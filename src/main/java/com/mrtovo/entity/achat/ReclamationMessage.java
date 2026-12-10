package com.mrtovo.entity.achat;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** Un échange sur une réclamation (réponse du fournisseur, suivi ou résolution par le service achats). */
@Entity
@Table(name = "reclamation_message")
@Getter
@Setter
public class ReclamationMessage {

    public static final String FOURNISSEUR = "FOURNISSEUR";
    public static final String ACHAT = "ACHAT";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_reclamation_message")
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_reclamation")
    private Reclamation reclamation;

    private String auteurType;

    private String auteurNom;

    private String solution;

    @Column(columnDefinition = "text")
    private String message;

    private LocalDateTime dateMessage = LocalDateTime.now();

    public String getLibelleSolution() {
        return Reclamation.libelleSolution(solution);
    }

    public boolean estFournisseur() {
        return FOURNISSEUR.equals(auteurType);
    }
}
