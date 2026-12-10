package com.mrtovo.dto.achat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ArticleForm {

    @NotBlank(message = "Le code est obligatoire")
    @Size(max = 30, message = "30 caractères au maximum")
    private String code;

    @NotBlank(message = "Le libellé est obligatoire")
    @Size(max = 150, message = "150 caractères au maximum")
    private String libelle;

    @NotBlank(message = "L'unité est obligatoire")
    @Size(max = 20, message = "20 caractères au maximum")
    private String unite = "unité";

    private boolean estMatierePremiere;

    /** Catégorie de l'article : détermine les fournisseurs compatibles. */
    private Integer idCategorie;

    @PositiveOrZero(message = "Le stock initial doit être positif")
    private Integer stockInitial;
}
