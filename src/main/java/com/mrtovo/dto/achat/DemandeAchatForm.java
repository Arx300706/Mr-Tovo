package com.mrtovo.dto.achat;

import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Expression d'un besoin d'achat. Les lignes vides du formulaire sont ignorées. */
@Data
public class DemandeAchatForm {

    public static final int NB_LIGNES = 8;

    @NotBlank(message = "Choisissez le type d'achat")
    private String typeAchat = "HORS_MATIERE_PREMIERE";

    /** Service achats seulement : demandeur d'une demande reçue par e-mail. */
    private Integer idDemandeur;

    @NotBlank(message = "L'objet est obligatoire")
    @Size(max = 200, message = "200 caractères au maximum")
    private String objet;

    @NotBlank(message = "Le motif est obligatoire")
    private String motif;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    @FutureOrPresent(message = "La date souhaitée ne peut pas être passée")
    private LocalDate dateSouhaitee;

    /** Besoin en personnel auquel l'achat se rattache (facultatif). */
    private Integer idBesoin;

    private List<LigneForm> lignes = new ArrayList<>();

    public DemandeAchatForm() {
        for (int i = 0; i < NB_LIGNES; i++) {
            lignes.add(new LigneForm());
        }
    }

    @Data
    public static class LigneForm {
        private Integer idArticle;
        private Integer quantite;
    }
}
