package com.mrtovo.controller.achat;

import com.mrtovo.dto.achat.PaiementForm;
import com.mrtovo.dto.achat.ParametresAchatForm;
import com.mrtovo.exception.RegleMetierException;
import com.mrtovo.security.Roles;
import com.mrtovo.security.UtilisateurConnecte;
import com.mrtovo.service.achat.FactureService;
import com.mrtovo.service.achat.ParametreAchatService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Finance : paiement des factures contrôlées et paramètres du workflow d'achat. */
@Controller
@RequiredArgsConstructor
public class FinanceAchatController {

    private final FactureService factureService;
    private final ParametreAchatService parametres;

    @GetMapping("/finance/achats/factures")
    public String factures(Model model) {
        model.addAttribute("factures", factureService.lister());
        return "achat/factures";
    }

    @PostMapping("/finance/achats/factures/{id}/payer")
    public String payer(@PathVariable Integer id, @ModelAttribute PaiementForm form,
                        @RequestParam(required = false) Integer retour,
                        @AuthenticationPrincipal UtilisateurConnecte u, RedirectAttributes redirect) {
        factureService.payer(id, form, u);
        var f = factureService.trouver(id);
        redirect.addFlashAttribute("succes", f.getStatut().getLibelle().equals("payee") ? "Facture soldée."
                : "Paiement enregistré : reste " + f.resteDu().toPlainString() + " Ar à payer.");
        return retour != null ? "redirect:/achats/commandes/" + retour : "redirect:/finance/achats/factures";
    }

    @PostMapping("/finance/achats/factures/{id}/recontroler")
    public String recontroler(@PathVariable Integer id, @AuthenticationPrincipal UtilisateurConnecte u, RedirectAttributes redirect) {
        factureService.recontroler(id, u);
        redirect.addFlashAttribute("succes", "Contrôle de la facture relancé.");
        return "redirect:/finance/achats/factures";
    }

    @GetMapping("/finance/achats/parametres")
    public String parametres(@AuthenticationPrincipal UtilisateurConnecte u, Model model) {
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", parametres.formulaire());
        }
        model.addAttribute("peutModifier", u.aRole(Roles.DAF) || u.aRole(Roles.DIRECTEUR));
        model.addAttribute("criteres", java.util.List.of("PRIX", "LIVRAISON", "PAIEMENT"));
        return "achat/parametres";
    }

    @PostMapping("/finance/achats/parametres")
    public String modifier(@Valid @ModelAttribute("form") ParametresAchatForm form, BindingResult erreurs,
                           @AuthenticationPrincipal UtilisateurConnecte u, Model model, RedirectAttributes redirect) {
        if (erreurs.hasErrors()) {
            return parametres(u, model);
        }
        try {
            parametres.modifier(form, u);
        } catch (RegleMetierException e) {
            model.addAttribute("erreur", e.getMessage());
            return parametres(u, model);
        }
        redirect.addFlashAttribute("succes", "Paramètres enregistrés.");
        return "redirect:/finance/achats/parametres";
    }
}
