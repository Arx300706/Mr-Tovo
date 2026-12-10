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
import com.mrtovo.repository.achat.ReclamationMessageRepository;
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
 * de retour), retard de livraison ou anomalie. Chaque réclamation est transmise dans l'espace du fournisseur (e-mail facultatif) et,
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
    private final ReclamationMessageRepository messageRepository;
    private final com.mrtovo.service.NotificationService notificationService;

    /** Filtre « non résolues » de la liste. */
    public static final String ACTIVES = "actives";

    @Transactional(readOnly = true)
    public List<Reclamation> lister(String statut) {
        if (statut == null || statut.isBlank()) {
            return reclamationRepository.findAllByOrderByDateCreationDesc();
        }
        return ACTIVES.equals(statut)
                ? reclamationRepository.findByStatutLibelleNotOrderByDateCreationDesc(StatutReclamation.RESOLUE)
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
        if (!Reclamation.CAUSES.contains(f.getCause())) {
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
        if (Reclamation.CAUSES_AVEC_RETOUR.contains(f.getCause())) {
            aRetourner = f.getQuantiteConcernee() == null ? 0 : f.getQuantiteConcernee();
            if (aRetourner < 1 || aRetourner > ligne.getQuantiteRecue()) {
                throw new RegleMetierException("Indiquez la quantité défectueuse à renvoyer (entre 1 et "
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

        // Transmission interne : la réclamation apparaît dans l'espace du fournisseur, qui est notifié.
        notificationService.notifierFournisseur(bc.getFournisseur(), "Nouvelle réclamation " + r.getReference() + " sur le bon de commande "
                + bc.getNumero() + " : " + r.getLibelleCause() + " (" + ligne.getArticle().getLibelle() + ").", "/fournisseur#reclamations");
        // E-mail purement facultatif : son échec ou son absence de configuration ne bloque jamais la transmission interne.
        try {
            r.setEmailStatut(emailService.envoyer(bc.getFournisseur().getEmail(),
                    "Réclamation " + r.getReference() + " — bon de commande " + bc.getNumero(), corpsEmail(r, bc, ligne, aRetourner)));
        } catch (RuntimeException e) {
            r.setEmailStatut(EmailService.ECHEC);
        }
        traceService.tracer(HistoriqueStatut.RECLAMATION, r.getId(), null, StatutReclamation.OUVERTE, u,
                r.getLibelleCause() + " sur " + ligne.getArticle().getLibelle() + " (" + bc.getNumero() + ")");
        factureService.recontrolerSiExiste(bc, u);
        notifier.serviceAchats(u, "Réclamation ouverte sur " + bc.getNumero() + " : " + r.getLibelleCause() + ".",
                "/achats/commandes/" + bc.getId());
        return r;
    }

    /** Le service achats prend en charge la solution proposée : la réclamation passe « en cours de résolution ». */
    public void demarrerResolution(Integer id, String commentaire, UtilisateurConnecte u) {
        Reclamation r = trouver(id);
        if (r.estResolue()) {
            throw new RegleMetierException("Cette réclamation est déjà résolue");
        }
        if (r.estEnCours()) {
            throw new RegleMetierException("La résolution est déjà en cours");
        }
        if (commentaire == null || commentaire.isBlank()) {
            throw new RegleMetierException("Indiquez la solution retenue (ex. remplacement attendu le …)");
        }
        String ancien = r.getStatut().getLibelle();
        r.setStatut(references.parLibelle(StatutReclamation.class, StatutReclamation.EN_COURS));
        ajouterMessage(r, commentaire.trim(), u);
        traceService.tracer(HistoriqueStatut.RECLAMATION, r.getId(), ancien, StatutReclamation.EN_COURS, u, commentaire.trim());
        BonCommande bc = r.getLigneCommande().getBonCommande();
        notificationService.notifierFournisseur(bc.getFournisseur(), "Réclamation " + r.getReference() + " : le service achats a pris en compte la solution (« "
                + commentaire.trim() + " »).", "/fournisseur#reclamations");
    }

    public void resoudre(Integer id, String resolution, UtilisateurConnecte u) {
        Reclamation r = trouver(id);
        if (r.estResolue()) {
            throw new RegleMetierException("Cette réclamation est déjà résolue");
        }
        if (resolution == null || resolution.isBlank()) {
            throw new RegleMetierException("Indiquez comment la réclamation a été résolue");
        }
        String ancien = r.getStatut().getLibelle();
        r.setStatut(references.parLibelle(StatutReclamation.class, StatutReclamation.RESOLUE));
        r.setResolution(resolution.trim());
        r.setDateResolution(LocalDateTime.now());
        ajouterMessage(r, "Réclamation résolue : " + resolution.trim(), u);
        traceService.tracer(HistoriqueStatut.RECLAMATION, r.getId(), ancien, StatutReclamation.RESOLUE, u, resolution.trim());
        BonCommande bc = r.getLigneCommande().getBonCommande();
        notificationService.notifierFournisseur(bc.getFournisseur(), "Réclamation " + r.getReference() + " résolue : " + resolution.trim(), "/fournisseur#reclamations");
        factureService.recontrolerSiExiste(bc, u);
        notifier.serviceAchats(u, "Réclamation résolue sur " + bc.getNumero() + " : le paiement n'est plus bloqué.",
                "/achats/commandes/" + bc.getId());
    }

    private Reclamation trouver(Integer id) {
        return reclamationRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Réclamation introuvable"));
    }

    private void ajouterMessage(Reclamation r, String texte, UtilisateurConnecte u) {
        ReclamationMessage m = new ReclamationMessage();
        m.setReclamation(r);
        m.setAuteurType(ReclamationMessage.ACHAT);
        m.setAuteurNom(u.getNomComplet());
        m.setMessage(texte);
        messageRepository.save(m);
        r.getMessages().add(m);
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
