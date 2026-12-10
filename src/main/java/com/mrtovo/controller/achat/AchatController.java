package com.mrtovo.controller.achat;

import com.mrtovo.dto.achat.*;
import com.mrtovo.entity.HistoriqueStatut;
import com.mrtovo.entity.achat.BonCommande;
import com.mrtovo.entity.achat.BonCommandeLigne;
import com.mrtovo.entity.reference.StatutBonCommande;
import com.mrtovo.entity.reference.StatutReclamation;
import com.mrtovo.exception.RessourceIntrouvableException;
import com.mrtovo.security.Roles;
import com.mrtovo.security.UtilisateurConnecte;
import com.mrtovo.service.ReferenceService;
import com.mrtovo.service.TraceService;
import com.mrtovo.service.achat.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

/**
 * Service achats : catalogue et stock, fournisseurs, bons de commande, réception (BR / BL),
 * quarantaine, facture et réclamations.
 */
@Controller
@RequiredArgsConstructor
public class AchatController {

    private final StockService stockService;
    private final FournisseurService fournisseurService;
    private final CommandeService commandeService;
    private final ReceptionService receptionService;
    private final FactureService factureService;
    private final ReclamationService reclamationService;
    private final TraceService traceService;
    private final ReferenceService references;

    // ---------------------------------------------------------------- Stock et catalogue

    @GetMapping("/achat/stock")
    public String stock(Model model) {
        model.addAttribute("articles", stockService.articles());
        model.addAttribute("categories", fournisseurService.categories());
        model.addAttribute("journal", stockService.journal());
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", new ArticleForm());
        }
        return "achat/stock";
    }

    @PostMapping("/achat/articles")
    public String creerArticle(@Valid @ModelAttribute("form") ArticleForm form, BindingResult erreurs,
                               @AuthenticationPrincipal UtilisateurConnecte u, Model model, RedirectAttributes redirect) {
        if (erreurs.hasErrors()) {
            return stock(model);
        }
        stockService.creer(form, u);
        redirect.addFlashAttribute("succes", "Article « " + form.getLibelle() + " » ajouté au catalogue.");
        return "redirect:/achat/stock";
    }

    @PostMapping("/achat/articles/{id}/entree")
    public String entrerStock(@PathVariable Integer id, @RequestParam int quantite, @RequestParam(required = false) String motif,
                              @AuthenticationPrincipal UtilisateurConnecte u, RedirectAttributes redirect) {
        stockService.entrer(id, quantite, motif, u);
        redirect.addFlashAttribute("succes", quantite + " unité(s) entrée(s) en stock.");
        return "redirect:/achat/stock";
    }

    // ---------------------------------------------------------------- Fournisseurs

    @GetMapping("/achat/fournisseurs")
    public String fournisseurs(Model model) {
        model.addAttribute("fournisseurs", fournisseurService.lister());
        model.addAttribute("categories", fournisseurService.categories());
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", new FournisseurForm());
        }
        return "achat/fournisseurs";
    }

    @PostMapping("/achat/fournisseurs")
    public String creerFournisseur(@Valid @ModelAttribute("form") FournisseurForm form, BindingResult erreurs,
                                   Model model, RedirectAttributes redirect) {
        if (erreurs.hasErrors()) {
            return fournisseurs(model);
        }
        fournisseurService.creer(form);
        redirect.addFlashAttribute("succes", "Fournisseur « " + form.getNom() + " » ajouté.");
        return "redirect:/achat/fournisseurs";
    }

    @PostMapping("/achat/fournisseurs/{id}/categories")
    public String categoriesFournisseur(@PathVariable Integer id, @RequestParam(required = false) java.util.List<Integer> idCategories,
                                        RedirectAttributes redirect) {
        fournisseurService.definirCategories(id, idCategories);
        redirect.addFlashAttribute("succes", "Catégories du fournisseur mises à jour.");
        return "redirect:/achat/fournisseurs";
    }

    @PostMapping("/achat/fournisseurs/{id}/basculer")
    public String basculerFournisseur(@PathVariable Integer id, RedirectAttributes redirect) {
        fournisseurService.basculerActif(id);
        redirect.addFlashAttribute("succes", "Fournisseur mis à jour.");
        return "redirect:/achat/fournisseurs";
    }

    // ---------------------------------------------------------------- Bons de commande (achats, finance, direction)

    @GetMapping("/achats/commandes")
    public String commandes(@RequestParam(defaultValue = "") String filtre, @AuthenticationPrincipal UtilisateurConnecte u, Model model) {
        verifierAcces(u);
        List<String> statuts = switch (filtre) {
            case "a-recevoir" -> List.of(StatutBonCommande.EMIS, StatutBonCommande.PARTIELLEMENT_RECU);
            case "recues" -> List.of(StatutBonCommande.RECU);
            case "payees" -> List.of(StatutBonCommande.PAYE);
            default -> List.of();
        };
        model.addAttribute("commandes", commandeService.lister(statuts));
        model.addAttribute("filtre", filtre);
        return "achat/commandes";
    }

    @GetMapping("/achats/commandes/{id}")
    public String commande(@PathVariable Integer id, @AuthenticationPrincipal UtilisateurConnecte u, Model model) {
        verifierAcces(u);
        BonCommande bc = commandeService.trouver(id);
        var facture = factureService.parBonCommande(id).orElse(null);
        model.addAttribute("bc", bc);
        model.addAttribute("receptions", receptionService.receptions(id));
        model.addAttribute("retours", receptionService.retours(id));
        model.addAttribute("reclamations", reclamationService.parBonCommande(id));
        model.addAttribute("facture", facture);
        model.addAttribute("controles", factureService.controler(bc, facture));
        model.addAttribute("peutRecevoir", u.aRole(Roles.MAGASINIER)
                && (bc.statutEst(StatutBonCommande.EMIS) || bc.statutEst(StatutBonCommande.PARTIELLEMENT_RECU)));
        model.addAttribute("historique", traceService.historique(HistoriqueStatut.BON_COMMANDE, id));
        model.addAttribute("causes", com.mrtovo.entity.achat.Reclamation.CAUSES);
        model.addAttribute("modesPaiement", com.mrtovo.entity.achat.PaiementFacture.MODES);
        if (facture != null) {
            model.addAttribute("historiqueFacture", traceService.historique(HistoriqueStatut.FACTURE, facture.getId()));
        }
        if (!model.containsAttribute("formFacture")) {
            model.addAttribute("formFacture", new FactureForm());
        }
        return "achat/commande";
    }

    // ---------------------------------------------------------------- Réception

    @GetMapping("/achat/commandes/{id}/reception")
    public String formulaireReception(@PathVariable Integer id, Model model) {
        BonCommande bc = commandeService.trouver(id);
        ReceptionForm form = new ReceptionForm();
        for (BonCommandeLigne l : bc.getLignes()) {
            ReceptionForm.LigneForm lf = new ReceptionForm.LigneForm();
            lf.setIdLigne(l.getId());
            form.getLignes().add(lf);
        }
        model.addAttribute("bc", bc);
        model.addAttribute("form", form);
        return "achat/reception";
    }

    @PostMapping("/achat/commandes/{id}/reception")
    public String receptionner(@PathVariable Integer id, @ModelAttribute("form") ReceptionForm form,
                               @AuthenticationPrincipal UtilisateurConnecte u, RedirectAttributes redirect) {
        var br = receptionService.receptionner(id, form, u);
        redirect.addFlashAttribute("succes", "Bon de réception " + br.getNumero() + " enregistré"
                + (br.isEcartBl() ? " — attention : le bon de livraison ne correspond pas au bon de réception." : "."));
        return "redirect:/achats/commandes/" + id;
    }

    @PostMapping("/achat/commandes/{id}/lignes/{idLigne}/quarantaine")
    public String quarantaine(@PathVariable Integer id, @PathVariable Integer idLigne, @RequestParam int quantite,
                              @RequestParam String decision, @AuthenticationPrincipal UtilisateurConnecte u, RedirectAttributes redirect) {
        boolean liberer = "liberer".equals(decision);
        receptionService.traiterQuarantaine(idLigne, quantite, liberer, u);
        redirect.addFlashAttribute("succes", liberer ? "Quantité libérée vers le stock utilisable."
                : "Quantité renvoyée au fournisseur (bon de retour établi).");
        return "redirect:/achats/commandes/" + id;
    }

    // ---------------------------------------------------------------- Facture

    @PostMapping("/achat/commandes/{id}/facture")
    public String facture(@PathVariable Integer id, @ModelAttribute FactureForm form,
                          @AuthenticationPrincipal UtilisateurConnecte u, RedirectAttributes redirect) {
        var f = factureService.enregistrer(id, form, u);
        redirect.addFlashAttribute("succes", "Facture enregistrée : statut « " + f.getStatut().getLibelle() + " ».");
        return "redirect:/achats/commandes/" + id;
    }

    @PostMapping("/achat/factures/{id}/avoir")
    public String avoir(@PathVariable Integer id, @RequestParam(required = false) String numeroAvoir,
                        @RequestParam(required = false) java.math.BigDecimal montantAvoir,
                        @AuthenticationPrincipal UtilisateurConnecte u, RedirectAttributes redirect) {
        factureService.enregistrerAvoir(id, numeroAvoir, montantAvoir, u);
        redirect.addFlashAttribute("succes", "Avoir enregistré : il est déduit du montant dû.");
        return "redirect:/achats/commandes/" + factureService.trouver(id).getBonCommande().getId();
    }

    @PostMapping("/achat/factures/{id}/recontroler")
    public String recontroler(@PathVariable Integer id, @AuthenticationPrincipal UtilisateurConnecte u, RedirectAttributes redirect) {
        factureService.recontroler(id, u);
        redirect.addFlashAttribute("succes", "Contrôle de la facture relancé.");
        return "redirect:/achats/commandes/" + factureService.trouver(id).getBonCommande().getId();
    }

    // ---------------------------------------------------------------- Réclamations

    @GetMapping("/achat/reclamations")
    public String reclamations(@RequestParam(defaultValue = ReclamationService.ACTIVES) String statut, Model model) {
        model.addAttribute("reclamations", reclamationService.lister(statut));
        model.addAttribute("statuts", references.tous(StatutReclamation.class));
        model.addAttribute("statut", statut);
        return "achat/reclamations";
    }

    @PostMapping("/achat/commandes/{id}/lignes/{idLigne}/reclamation")
    public String ouvrirReclamation(@PathVariable Integer id, @PathVariable Integer idLigne, @ModelAttribute ReclamationForm form,
                                    @AuthenticationPrincipal UtilisateurConnecte u, RedirectAttributes redirect) {
        var r = reclamationService.ouvrir(idLigne, form, u);
        redirect.addFlashAttribute("succes", "Réclamation enregistrée et transmise au fournisseur avec succès.");
        return "redirect:/achats/commandes/" + id;
    }

    @PostMapping("/achat/reclamations/{id}/en-cours")
    public String reclamationEnCours(@PathVariable Integer id, @RequestParam(required = false) String commentaire,
                                     @RequestParam(required = false) Integer retour,
                                     @AuthenticationPrincipal UtilisateurConnecte u, RedirectAttributes redirect) {
        reclamationService.demarrerResolution(id, commentaire, u);
        redirect.addFlashAttribute("succes", "Réclamation en cours de résolution : le fournisseur est informé.");
        return retour != null ? "redirect:/achats/commandes/" + retour : "redirect:/achat/reclamations";
    }

    @PostMapping("/achat/reclamations/{id}/resoudre")
    public String resoudre(@PathVariable Integer id, @RequestParam(required = false) String resolution,
                           @RequestParam(required = false) Integer retour,
                           @AuthenticationPrincipal UtilisateurConnecte u, RedirectAttributes redirect) {
        reclamationService.resoudre(id, resolution, u);
        redirect.addFlashAttribute("succes", "Réclamation résolue : le paiement n'est plus bloqué par elle.");
        return retour != null ? "redirect:/achats/commandes/" + retour : "redirect:/achat/reclamations";
    }

    private void verifierAcces(UtilisateurConnecte u) {
        if (!commandeService.peutVoir(u)) {
            throw new RessourceIntrouvableException("Page introuvable");
        }
    }
}
