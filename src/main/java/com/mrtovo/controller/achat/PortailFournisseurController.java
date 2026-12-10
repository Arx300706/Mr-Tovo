package com.mrtovo.controller.achat;

import com.mrtovo.dto.achat.OffreForm;
import com.mrtovo.security.UtilisateurConnecte;
import com.mrtovo.service.achat.PortailFournisseurService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Espace fournisseur (rôle FOURNISSEUR). L'identifiant du fournisseur vient toujours de la session
 * authentifiée, jamais d'un paramètre de la requête : un fournisseur n'accède qu'à ses propres données.
 */
@Controller
@RequestMapping("/fournisseur")
@RequiredArgsConstructor
public class PortailFournisseurController {

    private final PortailFournisseurService portail;

    @GetMapping
    public String accueil(@AuthenticationPrincipal UtilisateurConnecte u, Model model) {
        model.addAttribute("cotations", portail.cotationsAttendues(u.getId()));
        model.addAttribute("offres", portail.mesOffres(u.getId()));
        model.addAttribute("commandes", portail.mesCommandes(u.getId()));
        model.addAttribute("reclamations", portail.mesReclamations(u.getId()));
        return "fournisseur/accueil";
    }

    // ---------------------------------------------------------------- Consultations : déposer sa proforma

    @GetMapping("/cotations/{idDemande}")
    public String cotation(@PathVariable Integer idDemande, @AuthenticationPrincipal UtilisateurConnecte u, Model model) {
        var cotation = portail.cotation(idDemande, u.getId());
        model.addAttribute("demande", cotation.getDemande());
        model.addAttribute("monOffre", portail.monOffre(idDemande, u.getId()));
        model.addAttribute("ouverte", cotation.getDemande().statutEst("consultation fournisseurs"));
        return "fournisseur/cotation";
    }

    @PostMapping("/cotations/{idDemande}")
    public String deposer(@PathVariable Integer idDemande, @ModelAttribute OffreForm form,
                          @AuthenticationPrincipal UtilisateurConnecte u, RedirectAttributes redirect) {
        portail.deposer(idDemande, u.getId(), form);
        redirect.addFlashAttribute("succes", "Votre proforma est enregistrée : le service achats l'étudie.");
        return "redirect:/fournisseur/cotations/" + idDemande;
    }

    // ---------------------------------------------------------------- Commandes

    @GetMapping("/commandes/{id}")
    public String commande(@PathVariable Integer id, @AuthenticationPrincipal UtilisateurConnecte u, Model model) {
        model.addAttribute("bc", portail.maCommande(id, u.getId()));
        return "fournisseur/commande";
    }

    @PostMapping("/commandes/{id}/confirmer")
    public String confirmer(@PathVariable Integer id, @AuthenticationPrincipal UtilisateurConnecte u, RedirectAttributes redirect) {
        portail.confirmer(id, u.getId(), u);
        redirect.addFlashAttribute("succes", "Commande confirmée.");
        return "redirect:/fournisseur/commandes/" + id;
    }

    @PostMapping("/commandes/{id}/refuser")
    public String refuser(@PathVariable Integer id, @RequestParam(required = false) String motif,
                          @AuthenticationPrincipal UtilisateurConnecte u, RedirectAttributes redirect) {
        portail.refuser(id, u.getId(), motif, u);
        redirect.addFlashAttribute("succes", "Commande refusée : le service achats est prévenu.");
        return "redirect:/fournisseur/commandes/" + id;
    }

    // ---------------------------------------------------------------- Réclamations

    @PostMapping("/reclamations/{id}/repondre")
    public String repondre(@PathVariable Integer id, @RequestParam(required = false) String solution,
                           @RequestParam(required = false) String reponse,
                           @AuthenticationPrincipal UtilisateurConnecte u, RedirectAttributes redirect) {
        portail.repondre(id, u.getId(), solution, reponse, u);
        redirect.addFlashAttribute("succes", "Votre réponse est transmise au service achats.");
        return "redirect:/fournisseur#reclamations";
    }
}
