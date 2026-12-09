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

    private Map<Integer, BigDecimal> prix = new HashMap<>();
}
