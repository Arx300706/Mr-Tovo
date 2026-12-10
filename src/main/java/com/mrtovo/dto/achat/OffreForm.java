package com.mrtovo.dto.achat;

import lombok.Data;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

/** Offre (proforma) d'un fournisseur. {@code prix} : prix unitaire par id de ligne de demande. */
@Data
public class OffreForm {

    private Integer idFournisseur;

    private String referenceProforma;

    private Integer delaiLivraison;

    private Integer delaiPaiement;

    private String commentaire;

    /** Canal par lequel la proforma est arrivée : EMAIL, PAPIER ou AUTRE. */
    private String canalReponse = "AUTRE";

    /** Durée de validité de la proforma en jours (facultatif). */
    private Integer validiteJours;

    /** Quantité disponible par id de ligne de demande. */
    private Map<Integer, Integer> disponible = new HashMap<>();

    /** Proforma PDF jointe (espace fournisseur). */
    private org.springframework.web.multipart.MultipartFile proforma;

    private Map<Integer, BigDecimal> prix = new HashMap<>();
}
