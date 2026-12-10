package com.mrtovo.dto.achat;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class FournisseurForm {

    @NotBlank(message = "Le nom est obligatoire")
    @Size(max = 150, message = "150 caractères au maximum")
    private String nom;

    @Email(message = "Adresse e-mail invalide")
    @Size(max = 150, message = "150 caractères au maximum")
    private String email;

    @Size(max = 40, message = "40 caractères au maximum")
    private String telephone;

    @Size(max = 255, message = "255 caractères au maximum")
    private String adresse;

    @jakarta.validation.constraints.Pattern(regexp = "^$|.{4,60}", message = "4 à 60 caractères")
    private String motDePasse;

    /** Catégories d'articles commercialisées. */
    private java.util.List<Integer> idCategories = new java.util.ArrayList<>();
}
