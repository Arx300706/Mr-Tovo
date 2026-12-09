package com.mrtovo.dto.achat;

import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Bon de réception (BR) saisi par le réceptionnaire, avec les quantités du bon de livraison (BL) s'il existe. */
@Data
public class ReceptionForm {

    private String numeroBl;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate dateReception = LocalDate.now();

    private String commentaire;

    private List<LigneForm> lignes = new ArrayList<>();

    @Data
    public static class LigneForm {
        /** Id de la ligne du bon de commande. */
        private Integer idLigne;
        /** Quantité inscrite sur le BL (vide s'il n'y a pas de BL). */
        private Integer quantiteBl;
        /** Quantité réellement comptée (BR). */
        private Integer quantiteComptee;
        private Integer quantiteNonConforme;
        private Integer quantiteQuarantaine;
        private String commentaire;
    }
}
