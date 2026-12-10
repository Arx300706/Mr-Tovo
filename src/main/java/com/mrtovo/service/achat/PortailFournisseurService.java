package com.mrtovo.service.achat;

import com.mrtovo.dto.achat.OffreForm;
import com.mrtovo.entity.HistoriqueStatut;
import com.mrtovo.entity.achat.*;
import com.mrtovo.entity.reference.StatutBonCommande;
import com.mrtovo.entity.reference.StatutDemandeAchat;
import com.mrtovo.entity.reference.StatutReclamation;
import com.mrtovo.exception.RegleMetierException;
import com.mrtovo.exception.RessourceIntrouvableException;
import com.mrtovo.repository.achat.BonCommandeRepository;
import com.mrtovo.repository.achat.DemandeCotationRepository;
import com.mrtovo.repository.achat.OffreFournisseurRepository;
import com.mrtovo.repository.achat.ReclamationMessageRepository;
import com.mrtovo.repository.achat.ReclamationRepository;
import com.mrtovo.security.UtilisateurConnecte;
import com.mrtovo.service.TraceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Espace fournisseur. Chaque méthode reçoit l'identifiant du fournisseur <b>tiré de la session</b> et filtre
 * dessus : un fournisseur ne voit jamais les offres, commandes ou réclamations d'un concurrent.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class PortailFournisseurService {

    private final DemandeCotationRepository cotationRepository;
    private final OffreFournisseurRepository offreRepository;
    private final BonCommandeRepository commandeRepository;
    private final ReclamationRepository reclamationRepository;
    private final ConsultationService consultationService;
    private final DemandeAchatService demandeService;
    private final CommandeService commandeService;
    private final TraceService traceService;
    private final AchatNotifier notifier;
    private final ReclamationMessageRepository messageRepository;
    private final com.mrtovo.service.ReferenceService references;

    // ------------------------------------------------------------------ consultations et offres

    /** Demandes de cotation reçues et encore ouvertes, sans offre déposée. */
    @Transactional(readOnly = true)
    public List<DemandeCotation> cotationsAttendues(Integer idFournisseur) {
        return cotationRepository.findByFournisseurIdOrderByDateEnvoiDesc(idFournisseur).stream()
                .filter(c -> c.getDemande().statutEst(StatutDemandeAchat.CONSULTATION) && !c.estRefusee())
                .filter(c -> !offreRepository.existsByDemandeIdAndFournisseurId(c.getDemande().getId(), idFournisseur))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<OffreFournisseur> mesOffres(Integer idFournisseur) {
        return offreRepository.findByFournisseurIdOrderByDateSaisieDesc(idFournisseur);
    }

    /** La demande de cotation adressée à ce fournisseur, sinon « introuvable » (jamais celle d'un autre). */
    @Transactional(readOnly = true)
    public DemandeCotation cotation(Integer idDemande, Integer idFournisseur) {
        return cotationRepository.findByFournisseurIdOrderByDateEnvoiDesc(idFournisseur).stream()
                .filter(c -> c.getDemande().getId().equals(idDemande)).findFirst()
                .orElseThrow(() -> new RessourceIntrouvableException("Consultation introuvable"));
    }

    @Transactional(readOnly = true)
    public OffreFournisseur monOffre(Integer idDemande, Integer idFournisseur) {
        return offreRepository.findByFournisseurIdOrderByDateSaisieDesc(idFournisseur).stream()
                .filter(o -> o.getDemande().getId().equals(idDemande)).findFirst().orElse(null);
    }

    /** Toutes mes demandes de cotation, avec leur état. */
    @Transactional(readOnly = true)
    public List<DemandeCotation> mesCotations(Integer idFournisseur) {
        return cotationRepository.findByFournisseurIdOrderByDateEnvoiDesc(idFournisseur);
    }

    public void marquerConsultee(Integer idDemande, Integer idFournisseur) {
        consultationService.marquerConsultee(idDemande, idFournisseur);
    }

    public void refuserCotation(Integer idDemande, Integer idFournisseur, String motif) {
        consultationService.refuserCotation(idDemande, idFournisseur, motif);
    }

    /** Aperçu PDF de la proforma d'après le formulaire en cours (rien n'est enregistré). */
    @Transactional(readOnly = true)
    public byte[] apercuProforma(Integer idDemande, Integer idFournisseur, OffreForm form) {
        return consultationService.apercuProforma(idDemande, idFournisseur, form);
    }

    public OffreFournisseur deposer(Integer idDemande, Integer idFournisseur, OffreForm f) {
        return consultationService.deposerDepuisPortail(idDemande, idFournisseur, f);
    }

    // ------------------------------------------------------------------ commandes

    @Transactional(readOnly = true)
    public List<BonCommande> mesCommandes(Integer idFournisseur) {
        return commandeRepository.findByFournisseurIdOrderByDateEmissionDesc(idFournisseur);
    }

    @Transactional(readOnly = true)
    public BonCommande maCommande(Integer id, Integer idFournisseur) {
        BonCommande bc = commandeService.trouver(id);
        if (!bc.getFournisseur().getId().equals(idFournisseur)) {
            throw new RessourceIntrouvableException("Bon de commande introuvable");
        }
        return bc;
    }

    public void confirmer(Integer id, Integer idFournisseur, UtilisateurConnecte u) {
        BonCommande bc = commandeAttendantReponse(id, idFournisseur);
        bc.setConfirmationFournisseur(BonCommande.CONFIRMEE);
        bc.setDateConfirmation(LocalDateTime.now());
        traceService.tracer(HistoriqueStatut.BON_COMMANDE, bc.getId(), bc.getStatut().getLibelle(), bc.getStatut().getLibelle(), u,
                "Commande confirmée par le fournisseur");
        notifier.serviceAchats(null, bc.getFournisseur().getNom() + " a confirmé le bon de commande " + bc.getNumero() + ".",
                "/achats/commandes/" + bc.getId());
    }

    public void refuser(Integer id, Integer idFournisseur, String motif, UtilisateurConnecte u) {
        if (motif == null || motif.isBlank()) {
            throw new RegleMetierException("Indiquez le motif du refus");
        }
        BonCommande bc = commandeAttendantReponse(id, idFournisseur);
        bc.setConfirmationFournisseur(BonCommande.REFUSEE);
        bc.setMotifRefus(motif.trim());
        bc.setDateConfirmation(LocalDateTime.now());
        traceService.tracer(HistoriqueStatut.BON_COMMANDE, bc.getId(), bc.getStatut().getLibelle(), bc.getStatut().getLibelle(), u,
                "Commande refusée par le fournisseur : " + motif.trim());
        notifier.serviceAchats(null, bc.getFournisseur().getNom() + " a REFUSÉ le bon de commande " + bc.getNumero() + " : " + motif.trim(),
                "/achats/commandes/" + bc.getId());
    }

    private BonCommande commandeAttendantReponse(Integer id, Integer idFournisseur) {
        BonCommande bc = maCommande(id, idFournisseur);
        if (!bc.statutEst(StatutBonCommande.EMIS)) {
            throw new RegleMetierException("Cette commande est déjà en cours de livraison : elle ne peut plus être confirmée ou refusée");
        }
        if (!BonCommande.EN_ATTENTE.equals(bc.getConfirmationFournisseur())) {
            throw new RegleMetierException("Vous avez déjà répondu à cette commande");
        }
        return bc;
    }

    // ------------------------------------------------------------------ réclamations

    @Transactional(readOnly = true)
    public List<Reclamation> mesReclamations(Integer idFournisseur) {
        return reclamationRepository.findByLigneCommandeBonCommandeFournisseurIdOrderByDateCreationDesc(idFournisseur);
    }

    public void repondre(Integer idReclamation, Integer idFournisseur, String solution, String texte, UtilisateurConnecte u) {
        Reclamation r = reclamationRepository.findById(idReclamation)
                .filter(x -> x.getLigneCommande().getBonCommande().getFournisseur().getId().equals(idFournisseur))
                .orElseThrow(() -> new RessourceIntrouvableException("Réclamation introuvable"));
        if (r.estResolue()) {
            throw new RegleMetierException("Cette réclamation est déjà résolue");
        }
        if (!List.of("REMPLACEMENT", "LIVRAISON", "AVOIR", "REPARATION", "REFUS", "AUTRE").contains(solution)) {
            throw new RegleMetierException("Choisissez votre réponse");
        }
        if (texte == null || texte.isBlank()) {
            throw new RegleMetierException("Expliquez votre réponse (justification obligatoire en cas de refus ou d'autre proposition)");
        }
        String ancien = r.getStatut().getLibelle();
        r.setSolutionFournisseur(solution);
        r.setReponseFournisseur(texte.trim());
        r.setDateReponse(LocalDateTime.now());
        // Une réponse n'est jamais une clôture : seule l'entreprise marque la réclamation comme résolue.
        r.setStatut(references.parLibelle(StatutReclamation.class, StatutReclamation.REPONSE_RECUE));
        ReclamationMessage m = new ReclamationMessage();
        m.setReclamation(r);
        m.setAuteurType(ReclamationMessage.FOURNISSEUR);
        m.setAuteurNom(r.getLigneCommande().getBonCommande().getFournisseur().getNom());
        m.setSolution(solution);
        m.setMessage(texte.trim());
        messageRepository.save(m);
        r.getMessages().add(m);
        BonCommande bc = r.getLigneCommande().getBonCommande();
        traceService.tracer(HistoriqueStatut.RECLAMATION, r.getId(), ancien, StatutReclamation.REPONSE_RECUE, u,
                "Réponse du fournisseur : " + r.getLibelleSolution() + " — " + texte.trim());
        notifier.serviceAchats(null, bc.getFournisseur().getNom() + " a répondu à la réclamation " + r.getReference() + " sur " + bc.getNumero()
                + " : " + r.getLibelleSolution() + ".", "/achats/commandes/" + bc.getId());
    }

    // ------------------------------------------------------------------ pastilles du menu

    @Transactional(readOnly = true)
    public long nbCotationsAttendues(Integer idFournisseur) {
        return cotationsAttendues(idFournisseur).size();
    }

    @Transactional(readOnly = true)
    public long nbCommandesAConfirmer(Integer idFournisseur) {
        return commandeRepository.countByFournisseurIdAndStatutLibelleAndConfirmationFournisseur(
                idFournisseur, StatutBonCommande.EMIS, BonCommande.EN_ATTENTE);
    }

    @Transactional(readOnly = true)
    public long nbReclamationsSansReponse(Integer idFournisseur) {
        return reclamationRepository.countByLigneCommandeBonCommandeFournisseurIdAndStatutLibelleAndReponseFournisseurIsNull(
                idFournisseur, StatutReclamation.OUVERTE);
    }
}
