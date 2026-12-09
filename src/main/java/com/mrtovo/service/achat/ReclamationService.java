package com.mrtovo.service.achat;

import com.mrtovo.dto.achat.ReclamationForm;
import com.mrtovo.entity.Employe;
import com.mrtovo.entity.HistoriqueStatut;
import com.mrtovo.entity.achat.*;
import com.mrtovo.entity.reference.StatutBonCommande;
import com.mrtovo.entity.reference.StatutReclamation;
import com.mrtovo.exception.RegleMetierException;
import com.mrtovo.exception.RessourceIntrouvableException;
import com.mrtovo.repository.EmployeRepository;
import com.mrtovo.repository.achat.BonCommandeLigneRepository;
import com.mrtovo.repository.achat.ReclamationRepository;
import com.mrtovo.security.UtilisateurConnecte;
import com.mrtovo.service.ReferenceService;
import com.mrtovo.service.TraceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Réclamations fournisseur, déclenchées depuis une ligne de commande : mauvaise qualité (qui déclenche un bon
 * de retour), retard de livraison ou anomalie. Chaque réclamation est envoyée par e-mail au fournisseur et,
 * si le paramètre est actif, bloque le paiement tant qu'elle est ouverte.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class ReclamationService {

    private final ReclamationRepository reclamationRepository;
    private final BonCommandeLigneRepository ligneRepository;
    private final EmployeRepository employeRepository;
    private final ReceptionService receptionService;
    private final FactureService factureService;
    private final StockService stockService;
    private final EmailService emailService;
    private final ReferenceService references;
    private final TraceService traceService;
    private final AchatNotifier notifier;

    @Transactional(readOnly = true)
    public List<Reclamation> lister(String statut) {
        return statut == null || statut.isBlank()
                ? reclamationRepository.findAllByOrderByDateCreationDesc()
                : reclamationRepository.findByStatutLibelleOrderByDateCreationDesc(statut);
    }

    @Transactional(readOnly = true)
    public List<Reclamation> parBonCommande(Integer idBonCommande) {
        return reclamationRepository.findByLigneCommandeBonCommandeIdOrderByDateCreationDesc(idBonCommande);
    }

    public Reclamation ouvrir(Integer idLigne, ReclamationForm f, UtilisateurConnecte u) {
        BonCommandeLigne ligne = ligneRepository.findById(idLigne)
                .orElseThrow(() -> new RessourceIntrouvableException("Ligne de commande introuvable"));
        BonCommande bc = ligne.getBonCommande();
        if (bc.statutEst(StatutBonCommande.PAYE)) {
            throw new RegleMetierException("Ce bon de commande est déjà payé : une réclamation n'est plus possible");
        }
        if (!List.of(Reclamation.MAUVAISE_QUALITE, Reclamation.RETARD_LIVRAISON, Reclamation.ANOMALIE).contains(f.getCause())) {
            throw new RegleMetierException("Choisissez la cause de la réclamation");
        }
        if (f.getDescription() == null || f.getDescription().isBlank()) {
            throw new RegleMetierException("Décrivez le problème rencontré");
        }
        Employe auteur = employeRepository.findById(u.getId())
                .orElseThrow(() -> new RegleMetierException("Employé introuvable"));

        Reclamation r = new Reclamation();
        r.setLigneCommande(ligne);
        r.setCause(f.getCause());
        r.setDescription(f.getDescription().trim());
        r.setAuteur(auteur);
        r.setStatut(references.parLibelle(StatutReclamation.class, StatutReclamation.OUVERTE));

        int aRetourner = 0;
        if (Reclamation.MAUVAISE_QUALITE.equals(f.getCause())) {
            aRetourner = f.getQuantiteConcernee() == null ? 0 : f.getQuantiteConcernee();
            if (aRetourner < 1 || aRetourner > ligne.getQuantiteRecue()) {
                throw new RegleMetierException("Indiquez la quantité de mauvaise qualité à renvoyer (entre 1 et "
                        + ligne.getQuantiteRecue() + ", les quantités déjà acceptées en stock)");
            }
            r.setQuantiteConcernee(aRetourner);
        }
        reclamationRepository.save(r);

        if (aRetourner > 0) {
            // Mauvaise qualité : bon de retour, sortie du stock utilisable ; la quantité repasse en reliquat
            stockService.mouvement(ligne.getArticle().getId(), MouvementStock.UTILISABLE, -aRetourner,
                    StockService.RETOUR_FOURNISSEUR, "Réclamation n°" + r.getId(), u);
            ligne.setQuantiteRecue(ligne.getQuantiteRecue() - aRetourner);
            ligne.setQuantiteRetournee(ligne.getQuantiteRetournee() + aRetourner);
            receptionService.creerRetour(ligne, aRetourner, BonRetour.RECLAMATION, null, r, u);
            receptionService.recalculerStatut(bc, u, "Retour de " + aRetourner + " × " + ligne.getArticle().getLibelle() + " (réclamation)");
        }

        r.setEmailStatut(emailService.envoyer(bc.getFournisseur().getEmail(),
                "Réclamation — bon de commande " + bc.getNumero(), corpsEmail(r, bc, ligne, aRetourner)));
        traceService.tracer(HistoriqueStatut.RECLAMATION, r.getId(), null, StatutReclamation.OUVERTE, u,
                r.getLibelleCause() + " sur " + ligne.getArticle().getLibelle() + " (" + bc.getNumero() + ")");
        factureService.recontrolerSiExiste(bc, u);
        notifier.serviceAchats(u, "Réclamation ouverte sur " + bc.getNumero() + " : " + r.getLibelleCause() + ".",
                "/achats/commandes/" + bc.getId());
        return r;
    }

    public void resoudre(Integer id, String resolution, UtilisateurConnecte u) {
        Reclamation r = reclamationRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Réclamation introuvable"));
        if (!r.estOuverte()) {
            throw new RegleMetierException("Cette réclamation est déjà résolue");
        }
        if (resolution == null || resolution.isBlank()) {
            throw new RegleMetierException("Indiquez comment la réclamation a été résolue");
        }
        r.setStatut(references.parLibelle(StatutReclamation.class, StatutReclamation.RESOLUE));
        r.setResolution(resolution.trim());
        r.setDateResolution(LocalDateTime.now());
        traceService.tracer(HistoriqueStatut.RECLAMATION, r.getId(), StatutReclamation.OUVERTE, StatutReclamation.RESOLUE, u, resolution.trim());
        BonCommande bc = r.getLigneCommande().getBonCommande();
        factureService.recontrolerSiExiste(bc, u);
        notifier.serviceAchats(u, "Réclamation résolue sur " + bc.getNumero() + " : le paiement n'est plus bloqué.",
                "/achats/commandes/" + bc.getId());
    }

    private String corpsEmail(Reclamation r, BonCommande bc, BonCommandeLigne ligne, int retour) {
        StringBuilder sb = new StringBuilder();
        sb.append("Bonjour,\n\nNous vous adressons une réclamation concernant notre bon de commande ")
                .append(bc.getNumero()).append(".\n\n")
                .append("Article : ").append(ligne.getArticle().getDesignation()).append('\n')
                .append("Cause : ").append(r.getLibelleCause()).append('\n')
                .append("Description : ").append(r.getDescription()).append('\n');
        if (retour > 0) {
            sb.append("Quantité renvoyée : ").append(retour).append(" (un bon de retour est établi)\n");
        }
        sb.append("\nMerci de nous répondre rapidement.\n\nService achats — Mr Tovo\n");
        return sb.toString();
    }
}
