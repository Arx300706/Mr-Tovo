package com.mrtovo.security;

/** Rôles Spring Security (sans le préfixe ROLE_). */
public final class Roles {

    public static final String CANDIDAT = "CANDIDAT";
    public static final String EMPLOYE = "EMPLOYE";
    public static final String MANAGER = "MANAGER";
    public static final String RH = "RH";
    public static final String FINANCE = "FINANCE";
    public static final String DIRECTEUR = "DIRECTEUR";
    /** Département Achats (code ACH) : consultation des fournisseurs, commandes, réception. */
    public static final String ACHAT = "ACHAT";
    /** Poste marqué « chef comptable » : valide les achats sous le seuil. */
    public static final String CHEF_COMPTABLE = "CHEF_COMPTABLE";
    /** Manager du département Finance : valide les achats au-dessus du seuil et règle les paramètres. */
    public static final String DAF = "DAF";

    /** Poste « magasinier » : seul à enregistrer les réceptions (BR / BL) et les mouvements physiques. */
    public static final String MAGASINIER = "MAGASINIER";
    /** Fournisseur connecté à son espace : ne voit que ses propres consultations, commandes et réclamations. */
    public static final String FOURNISSEUR = "FOURNISSEUR";

    private Roles() {
    }
}
