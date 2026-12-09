package com.mrtovo.dto.achat;

import lombok.Data;

@Data
public class ReclamationForm {

    private String cause;

    private String description;

    /** Mauvaise qualité : quantité (déjà acceptée en stock) à renvoyer au fournisseur. */
    private Integer quantiteConcernee;
}
