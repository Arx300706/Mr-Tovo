package com.mrtovo.controller.achat;

import com.mrtovo.dto.achat.DemandeAchatForm;
import com.mrtovo.dto.achat.OffreForm;
import com.mrtovo.entity.Besoin;
import com.mrtovo.entity.HistoriqueStatut;
import com.mrtovo.entity.achat.DemandeAchat;
import com.mrtovo.entity.achat.OffreFournisseur;
import com.mrtovo.entity.reference.StatutBesoin;
import com.mrtovo.entity.reference.StatutDemandeAchat;
import com.mrtovo.exception.RegleMetierException;
import com.mrtovo.exception.RessourceIntrouvableException;
import com.mrtovo.repository.BesoinRepository;
import com.mrtovo.repository.EmployeRepository;
import com.mrtovo.repository.achat.FournisseurRepository;
import com.mrtovo.security.Roles;
import com.mrtovo.security.UtilisateurConnecte;
import com.mrtovo.service.ReferenceService;
import com.mrtovo.service.TraceService;
import com.mrtovo.service.achat.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

/**
 * Demandes d'achat : expression du besoin (tout employé), validation du supérieur, contrôle du stock et
 * consultation des fournisseurs (service achats), validations finance puis direction.
 * Le détail /achats/demandes/{id} est commun ; les boutons affichés dépendent du rôle et du statut.
 */
@Controller
@RequiredArgsConstructor
public class DemandeAchatController {

    private final DemandeAchatService demandeService;
    private final ConsultationService consultationService;
    private final CommandeService commandeService;
    private final ParametreAchatService parametres;
    private final StockService stockService;
    private final TraceService traceService;
    private final ReferenceService references;
    private final BesoinRepository besoinRepository;
    private final EmployeRepository employeRepository;
    private final FournisseurRepository fournisseurRepository;
    private final com.mrtovo.service.achat.FournisseurService fournisseurService;

    // ---------------------------------------------------------------- Expression du besoin

    @GetMapping("/espace/achats")
    public String mesDemandes(@AuthenticationPrincipal UtilisateurConnecte u, Model model) {
        model.addAttribute("titre", "Mes demandes d'achat");
        model.addAttribute("demandes", demandeService.mesDemandes(u));
        model.addAttribute("peutCreer", true);
        return "achat/demande/liste";
    }

    @GetMapping("/espace/achats/nouvelle")
    public String formulaire(@AuthenticationPrincipal UtilisateurConnecte u, Model model) {
        return afficherFormulaire(new DemandeAchatForm(), u, model);
    }

    @PostMapping("/espace/achats/nouvelle")
    public String creer(@Valid @ModelAttribute("form") DemandeAchatForm form, BindingResult erreurs,
                        @AuthenticationPrincipal UtilisateurConnecte u, Model model, RedirectAttributes redirect) {
        if (erreurs.hasErrors()) {
            return afficherFormulaire(form, u, model);
        }
        try {
            DemandeAchat d = demandeService.creer(form, u);
            redirect.addFlashAttribute("succes", "Demande " + d.getReference() + " enregistrée au statut « "
                    + d.getStatut().getLibelle() + " ».");
            return "redirect:/achats/demandes/" + d.getId();
        } catch (RegleMetierException e) {
            model.addAttribute("erreur", e.getMessage());
            return afficherFormulaire(form, u, model);
        }
    }

    // ---------------------------------------------------------------- Correction demandée par le supérieur

    @GetMapping("/espace/achats/{id}/corriger")
    public String formulaireCorrection(@PathVariable Integer id, @AuthenticationPrincipal UtilisateurConnecte u, Model model) {
        DemandeAchat d = demandeService.trouver(id);
        if (!demandeService.peutCorriger(d, u)) {
            throw new RegleMetierException("Cette demande n'est pas à corriger");
        }
        DemandeAchatForm form = new DemandeAchatForm();
        form.setTypeAchat(d.getTypeAchat());
        form.setObjet(d.getObjet());
        form.setMotif(d.getMotif());
        form.setDateSouhaitee(d.getDateSouhaitee());
        for (int i = 0; i < d.getLignes().size() && i < form.getLignes().size(); i++) {
            form.getLignes().get(i).setIdArticle(d.getLignes().get(i).getArticle().getId());
            form.getLignes().get(i).setQuantite(d.getLignes().get(i).getQuantiteDemandee());
        }
        model.addAttribute("actionForm", "/espace/achats/" + id + "/corriger");
        model.addAttribute("commentaireCorrection", d.getCommentaireCorrection());
        return afficherFormulaire(form, u, model);
    }

    @PostMapping("/espace/achats/{id}/corriger")
    public String corriger(@PathVariable Integer id, @ModelAttribute("form") DemandeAchatForm form,
                           @AuthenticationPrincipal UtilisateurConnecte u, RedirectAttributes redirect) {
        demandeService.corriger(id, form, u);
        redirect.addFlashAttribute("succes", "Demande corrigée et soumise de nouveau à votre supérieur.");
        return "redirect:/achats/demandes/" + id;
    }

    @PostMapping("/manager/achats/{id}/corriger")
    public String demanderCorrection(@PathVariable Integer id, @RequestParam(required = false) String commentaire,
                                     @AuthenticationPrincipal UtilisateurConnecte u, RedirectAttributes redirect) {
        demandeService.demanderCorrection(id, commentaire, u);
        redirect.addFlashAttribute("succes", "La demande est renvoyée au demandeur pour correction.");
        return "redirect:/manager/achats";
    }

    private String afficherFormulaire(DemandeAchatForm form, UtilisateurConnecte u, Model model) {
        model.addAttribute("form", form);
        model.addAttribute("articles", stockService.articles());
        model.addAttribute("estAchat", u.aRole(Roles.ACHAT));
        if (u.aRole(Roles.ACHAT)) {
            model.addAttribute("employes", employeRepository.findAll().stream()
                    .filter(e -> e.getPosteActuel() != null)
                    .sorted((a, b) -> a.getNomComplet().compareToIgnoreCase(b.getNomComplet())).toList());
        }
        List<Besoin> besoins = u.getIdDepartement() == null ? List.of()
                : besoinRepository.findByDepartementIdOrderByDateCreationDesc(u.getIdDepartement()).stream()
                .filter(b -> StatutBesoin.VALIDE_FINANCE.equals(b.getStatut().getLibelle())).toList();
        model.addAttribute("besoins", besoins);
        return "achat/demande/formulaire";
    }

    // ---------------------------------------------------------------- Détail commun

    @GetMapping("/achats/demandes/{id}")
    public String detail(@PathVariable Integer id, @AuthenticationPrincipal UtilisateurConnecte u, Model model) {
        DemandeAchat d = demandeService.trouver(id);
        if (!demandeService.peutVoir(d, u)) {
            throw new RessourceIntrouvableException("Demande d'achat introuvable");
        }
        boolean consultation = d.statutEst(StatutDemandeAchat.CONSULTATION);
        model.addAttribute("demande", d);
        model.addAttribute("historique", traceService.historique(HistoriqueStatut.DEMANDE_ACHAT, id));
        model.addAttribute("peutValiderSuperieur", demandeService.peutValiderSuperieur(d, u));
        model.addAttribute("peutValiderFinance", demandeService.peutValiderFinance(d, u));
        model.addAttribute("peutValiderDirection", d.statutEst(StatutDemandeAchat.A_VALIDER_DIRECTION) && u.aRole(Roles.DIRECTEUR));
        model.addAttribute("peutRefuser", demandeService.peutRefuser(d, u));
        model.addAttribute("peutCorriger", demandeService.peutCorriger(d, u));
        model.addAttribute("peutControlerStock", u.aRole(Roles.ACHAT) && d.statutEst(StatutDemandeAchat.VALIDEE_SUPERIEUR));
        model.addAttribute("consultation", consultation);
        model.addAttribute("offres", consultationService.comparer(id));
        model.addAttribute("peutSaisirOffre", consultation && u.aRole(Roles.ACHAT));
        var suivi = consultationService.suivi(id);
        var idsConsultes = suivi.stream().map(x -> x.cotation().getFournisseur().getId()).collect(java.util.stream.Collectors.toSet());
        var offresValides = consultationService.offresValides(id);
        model.addAttribute("suivi", suivi);
        model.addAttribute("nbOffresValides", offresValides.size());
        model.addAttribute("offresInvalides", consultationService.offres(id).stream().filter(o -> !o.estValide()).toList());
        model.addAttribute("categoriesRequises", fournisseurService.categoriesRequises(d));
        if (consultation && u.aRole(Roles.ACHAT)) {
            model.addAttribute("fournisseursACoter", fournisseurService.compatibles(d).stream()
                    .filter(f -> !idsConsultes.contains(f.getId())).toList());
        }
        model.addAttribute("seuil", parametres.seuilValidation());
        model.addAttribute("nbMin", parametres.nbMinFournisseurs());
        model.addAttribute("regles", parametres.regles());
        model.addAttribute("bonCommande", commandeService.parDemande(id).orElse(null));
        model.addAttribute("peutVoirCommande", commandeService.peutVoir(u));
        return "achat/demande/detail";
    }

    /** Refus à n'importe quelle étape : le service vérifie que l'utilisateur est bien le valideur de l'étape. */
    @PostMapping("/achats/demandes/{id}/refuser")
    public String refuser(@PathVariable Integer id, @RequestParam(required = false) String commentaire,
                          @AuthenticationPrincipal UtilisateurConnecte u, RedirectAttributes redirect) {
        demandeService.refuser(id, commentaire, u);
        redirect.addFlashAttribute("succes", "Demande refusée.");
        return "redirect:/achats/demandes/" + id;
    }

    // ---------------------------------------------------------------- Supérieur hiérarchique

    @GetMapping("/manager/achats")
    public String aValiderSuperieur(@AuthenticationPrincipal UtilisateurConnecte u, Model model) {
        model.addAttribute("titre", "Demandes d'achat à valider");
        model.addAttribute("demandes", demandeService.aValiderParSuperieur(u));
        return "achat/demande/liste";
    }

    @PostMapping("/manager/achats/{id}/valider")
    public String validerSuperieur(@PathVariable Integer id, @RequestParam(required = false) String commentaire,
                                   @AuthenticationPrincipal UtilisateurConnecte u, RedirectAttributes redirect) {
        demandeService.validerSuperieur(id, commentaire, u);
        redirect.addFlashAttribute("succes", "Demande validée : elle est transmise au service achats.");
        return "redirect:/achats/demandes/" + id;
    }

    // ---------------------------------------------------------------- Service achats

    @GetMapping("/achat/demandes")
    public String listeAchats(@RequestParam(defaultValue = StatutDemandeAchat.VALIDEE_SUPERIEUR) String statut, Model model) {
        model.addAttribute("titre", "Demandes d'achat");
        model.addAttribute("demandes", demandeService.listerParStatut(statut));
        model.addAttribute("statuts", references.tous(StatutDemandeAchat.class));
        model.addAttribute("statut", statut);
        model.addAttribute("urlFiltre", "/achat/demandes");
        return "achat/demande/liste";
    }

    @PostMapping("/achat/demandes/{id}/controle-stock")
    public String controlerStock(@PathVariable Integer id, @AuthenticationPrincipal UtilisateurConnecte u, RedirectAttributes redirect) {
        demandeService.controlerStock(id, u);
        redirect.addFlashAttribute("succes", "Stock contrôlé.");
        return "redirect:/achats/demandes/" + id;
    }

    @PostMapping("/achat/demandes/{id}/cotations")
    public String envoyerCotations(@PathVariable Integer id, @RequestParam(required = false) List<Integer> idFournisseurs,
                                   @AuthenticationPrincipal UtilisateurConnecte u, RedirectAttributes redirect) {
        var envoyees = consultationService.envoyerCotations(id, idFournisseurs, u);
        long manuelles = envoyees.stream().filter(c -> !"ENVOYE".equals(c.getEmailStatut())).count();
        redirect.addFlashAttribute("succes", "Demande de cotation enregistrée pour " + envoyees.size() + " fournisseur(s)"
                + (manuelles > 0 ? " — " + manuelles + " à transmettre manuellement (e-mail non envoyé)." : "."));
        return "redirect:/achats/demandes/" + id;
    }

    /** Proforma PDF jointe par un fournisseur : consultation seule, réservée au service achats, à la finance et à la direction. */
    @GetMapping("/achats/offres/{idOffre}/proforma")
    public ResponseEntity<byte[]> proforma(@PathVariable Integer idOffre, @AuthenticationPrincipal UtilisateurConnecte u) {
        if (!commandeService.peutVoir(u)) {
            throw new RessourceIntrouvableException("Proforma introuvable");
        }
        return pdf(consultationService.offre(idOffre));
    }

    @GetMapping("/achats/offres/{idOffre}/proforma-importee")
    public ResponseEntity<byte[]> proformaImportee(@PathVariable Integer idOffre, @AuthenticationPrincipal UtilisateurConnecte u) {
        if (!commandeService.peutVoir(u)) {
            throw new RessourceIntrouvableException("Proforma introuvable");
        }
        return pdfImporte(consultationService.offre(idOffre));
    }

    static ResponseEntity<byte[]> pdfImporte(OffreFournisseur o) {
        if (!o.aProformaImportee()) {
            throw new RessourceIntrouvableException("Document introuvable");
        }
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(o.getProformaImporteNom()).build().toString())
                .body(o.getProformaImportePdf());
    }

    static ResponseEntity<byte[]> pdf(OffreFournisseur o) {
        if (!o.aProforma()) {
            throw new RessourceIntrouvableException("Proforma introuvable");
        }
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(o.getProformaNom()).build().toString())
                .body(o.getProformaPdf());
    }

    @PostMapping("/achat/demandes/{id}/choisir")
    public String choisir(@PathVariable Integer id, @RequestParam(required = false) Integer idOffre,
                          @RequestParam(required = false) String justification,
                          @AuthenticationPrincipal UtilisateurConnecte u, RedirectAttributes redirect) {
        if (idOffre == null) {
            throw new RegleMetierException("Sélectionnez l'offre du fournisseur retenu");
        }
        consultationService.choisir(id, idOffre, justification, u);
        redirect.addFlashAttribute("succes", "Fournisseur retenu : la demande est transmise à la validation financière.");
        return "redirect:/achats/demandes/" + id;
    }

    // ---------------------------------------------------------------- Finance

    @GetMapping("/finance/achats")
    public String aValiderFinance(@AuthenticationPrincipal UtilisateurConnecte u, Model model) {
        model.addAttribute("titre", "Achats à valider (Finance)");
        model.addAttribute("demandes", demandeService.aValiderFinance(u));
        model.addAttribute("vueMontant", true);
        return "achat/demande/liste";
    }

    @PostMapping("/finance/achats/{id}/valider")
    public String validerFinance(@PathVariable Integer id, @RequestParam(required = false) String commentaire,
                                 @AuthenticationPrincipal UtilisateurConnecte u, RedirectAttributes redirect) {
        demandeService.validerFinance(id, commentaire, u);
        redirect.addFlashAttribute("succes", "Achat validé : la direction générale doit trancher.");
        return "redirect:/achats/demandes/" + id;
    }

    // ---------------------------------------------------------------- Direction générale

    @GetMapping("/directeur/achats")
    public String aValiderDirection(Model model) {
        model.addAttribute("titre", "Achats à valider (Direction)");
        model.addAttribute("demandes", demandeService.aValiderParDirection());
        model.addAttribute("vueMontant", true);
        return "achat/demande/liste";
    }

    @PostMapping("/directeur/achats/{id}/nouvelle-consultation")
    public String nouvelleConsultation(@PathVariable Integer id, @RequestParam(required = false) String commentaire,
                                       @AuthenticationPrincipal UtilisateurConnecte u, RedirectAttributes redirect) {
        demandeService.rejeterConsultation(id, commentaire, u);
        redirect.addFlashAttribute("succes", "Consultation rejetée : le service achats est invité à relancer la consultation.");
        return "redirect:/achats/demandes/" + id;
    }

    @PostMapping("/directeur/achats/{id}/valider")
    public String validerDirection(@PathVariable Integer id, @RequestParam(required = false) String commentaire,
                                   @AuthenticationPrincipal UtilisateurConnecte u, RedirectAttributes redirect) {
        var bc = demandeService.validerDirection(id, commentaire, u);
        redirect.addFlashAttribute("succes", "Achat validé : bon de commande " + bc.getNumero() + " émis.");
        return "redirect:/achats/demandes/" + id;
    }
}
