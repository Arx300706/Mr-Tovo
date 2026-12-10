package com.mrtovo.dto.achat;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Data;

import java.math.BigDecimal;

/** Paramètres du workflow d'achat (direction financière). */
@Data
public class ParametresAchatForm {

    @NotNull(message = "Indiquez le seuil de validation")
    @PositiveOrZero(message = "Le seuil doit être positif")
    private BigDecimal seuilValidation;

    @NotNull(message = "Indiquez le nombre minimum de fournisseurs")
    @Min(value = 1, message = "Au moins un fournisseur")
    private Integer nbMinFournisseurs;

    @NotNull(message = "Indiquez l'écart de prix")
    @PositiveOrZero(message = "L'écart doit être positif")
    private BigDecimal ecartPrixPct;

    @NotNull(message = "Indiquez l'écart de livraison")
    @Min(value = 0, message = "L'écart doit être positif")
    private Integer ecartLivraisonJours;

    @NotNull(message = "Indiquez l'écart de paiement")
    @Min(value = 0, message = "L'écart doit être positif")
    private Integer ecartPaiementJours;

    @NotBlank
    private String priorite1;

    @NotBlank
    private String priorite2;

    @NotBlank
    private String priorite3;

    private boolean blocagePaiementReclamation;

    @NotNull(message = "Indiquez la pondération du prix")
    @Min(value = 0, message = "Entre 0 et 100")
    @jakarta.validation.constraints.Max(value = 100, message = "Entre 0 et 100")
    private Integer poidsPrix;

    @NotNull(message = "Indiquez la pondération de la livraison")
    @Min(value = 0, message = "Entre 0 et 100")
    @jakarta.validation.constraints.Max(value = 100, message = "Entre 0 et 100")
    private Integer poidsLivraison;

    @NotNull(message = "Indiquez la pondération du paiement")
    @Min(value = 0, message = "Entre 0 et 100")
    @jakarta.validation.constraints.Max(value = 100, message = "Entre 0 et 100")
    private Integer poidsPaiement;
}
