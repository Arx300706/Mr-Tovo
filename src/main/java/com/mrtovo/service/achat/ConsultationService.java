package com.mrtovo.service.achat;

import com.mrtovo.dto.achat.OffreForm;
import com.mrtovo.entity.HistoriqueStatut;
import com.mrtovo.entity.achat.*;
import com.mrtovo.entity.reference.StatutDemandeAchat;
import com.mrtovo.exception.RegleMetierException;
import com.mrtovo.exception.RessourceIntrouvableException;
import com.mrtovo.repository.achat.FournisseurRepository;
import com.mrtovo.repository.achat.OffreFournisseurRepository;
import com.mrtovo.security.UtilisateurConnecte;
import com.mrtovo.service.TraceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/** Consultation des fournisseurs : saisie des offres (proforma), comparaison et choix du fournisseur. */
@Service
@RequiredArgsConstructor
@Transactional
public class ConsultationService {

    /** Une offre avec ses écarts par rapport au meilleur prix / délai, et l'indication « proposée par le système ». */
    public record OffreComparee(OffreFournisseur offre, SelectionFournisseur.Ecarts ecarts, boolean proposee) {
    }

    private final DemandeAchatService demandeService;
    private final OffreFournisseurRepository offreRepository;
    private final FournisseurRepository fournisseurRepository;
    private final ParametreAchatService parametres;
    private final TraceService traceService;
    private final AchatNotifier notifier;

    @Transactional(readOnly = true)
    public List<OffreFournisseur> offres(Integer idDemande) {
        return offreRepository.findByDemandeIdOrderByDateSaisieAscIdAsc(idDemande);
    }

    /** Saisie d'une proforma : un prix unitaire pour chaque ligne à acheter, plus les deux délais. */
    public OffreFournisseur saisir(Integer idDemande, OffreForm f, UtilisateurConnecte u) {
        DemandeAchat d = demandeService.trouver(idDemande);
        verifierConsultation(d);
        if (f.getIdFournisseur() == null) {
            throw new RegleMetierException("Choisissez le fournisseur");
        }
        Fournisseur fournisseur = fournisseurRepository.findById(f.getIdFournisseur())
                .filter(Fournisseur::isEstActif)
                .orElseThrow(() -> new RegleMetierException("Fournisseur introuvable ou inactif"));
        if (offreRepository.existsByDemandeIdAndFournisseurId(idDemande, fournisseur.getId())) {
            throw new RegleMetierException("Une offre de « " + fournisseur.getNom() + " » est déjà saisie pour cette demande");
        }
        if (f.getDelaiLivraison() == null || f.getDelaiLivraison() < 0) {
            throw new RegleMetierException("Indiquez le délai de livraison (en jours)");
        }
        if (f.getDelaiPaiement() == null || f.getDelaiPaiement() < 0) {
            throw new RegleMetierException("Indiquez le délai de paiement (en jours)");
        }

        OffreFournisseur offre = new OffreFournisseur();
        offre.setDemande(d);
        offre.setFournisseur(fournisseur);
        offre.setReferenceProforma(f.getReferenceProforma() == null || f.getReferenceProforma().isBlank()
                ? null : f.getReferenceProforma().trim());
        offre.setDelaiLivraison(f.getDelaiLivraison());
        offre.setDelaiPaiement(f.getDelaiPaiement());
        offre.setCommentaire(f.getCommentaire());
        BigDecimal total = BigDecimal.ZERO;
        for (DemandeAchatLigne l : d.getLignes()) {
            if (l.getQuantiteAAcheter() <= 0) {
                continue;
            }
            BigDecimal prix = f.getPrix().get(l.getId());
            if (prix == null || prix.signum() < 0) {
                throw new RegleMetierException("Indiquez le prix unitaire de « " + l.getArticle().getLibelle() + " »");
            }
            OffreFournisseurLigne ol = new OffreFournisseurLigne();
            ol.setOffre(offre);
            ol.setLigne(l);
            ol.setPrixUnitaire(prix);
            offre.getLignes().add(ol);
            total = total.add(prix.multiply(BigDecimal.valueOf(l.getQuantiteAAcheter())));
        }
        offre.setMontantTotal(total);
        offreRepository.save(offre);
        traceService.tracer(HistoriqueStatut.DEMANDE_ACHAT, d.getId(), d.getStatut().getLibelle(), d.getStatut().getLibelle(), u,
                "Offre saisie : " + fournisseur.getNom() + " — " + total.toPlainString() + " Ar, livraison " + offre.getDelaiLivraison()
                        + " j, paiement " + offre.getDelaiPaiement() + " j");
        return offre;
    }

    public void supprimer(Integer idDemande, Integer idOffre, UtilisateurConnecte u) {
        DemandeAchat d = demandeService.trouver(idDemande);
        verifierConsultation(d);
        OffreFournisseur offre = offreRepository.findById(idOffre)
                .filter(o -> o.getDemande().getId().equals(idDemande))
                .orElseThrow(() -> new RessourceIntrouvableException("Offre introuvable"));
        offreRepository.delete(offre);
        traceService.tracer(HistoriqueStatut.DEMANDE_ACHAT, d.getId(), d.getStatut().getLibelle(), d.getStatut().getLibelle(), u,
                "Offre de " + offre.getFournisseur().getNom() + " supprimée");
    }

    /** Offres avec leurs écarts ; l'offre « proposée » est la plus avantageuse selon les règles paramétrées. */
    @Transactional(readOnly = true)
    public List<OffreComparee> comparer(Integer idDemande) {
        List<OffreFournisseur> offres = offres(idDemande);
        List<SelectionFournisseur.Critere> criteres = criteres(offres);
        SelectionFournisseur.Regles regles = parametres.regles();
        Integer proposee = SelectionFournisseur.meilleure(criteres, regles);
        return offres.stream()
                .map(o -> new OffreComparee(o,
                        SelectionFournisseur.ecarts(critere(o), criteres, regles), o.getId().equals(proposee)))
                .toList();
    }

    /** Choix du fournisseur puis transmission à la validation financière, selon le seuil sur le montant total. */
    public void choisir(Integer idDemande, Integer idOffre, String justification, UtilisateurConnecte u) {
        DemandeAchat d = demandeService.trouver(idDemande);
        verifierConsultation(d);
        List<OffreFournisseur> offres = offres(idDemande);
        int minimum = parametres.nbMinFournisseurs();
        if (offres.size() < minimum) {
            throw new RegleMetierException("Il faut consulter au moins " + minimum + " fournisseurs ("
                    + offres.size() + " offre(s) saisie(s))");
        }
        OffreFournisseur retenue = offres.stream().filter(o -> o.getId().equals(idOffre)).findFirst()
                .orElseThrow(() -> new RegleMetierException("Offre introuvable pour cette demande"));
        Integer proposee = SelectionFournisseur.meilleure(criteres(offres), parametres.regles());
        boolean ecartAvecProposition = !retenue.getId().equals(proposee);
        if (ecartAvecProposition && (justification == null || justification.isBlank())) {
            throw new RegleMetierException("Ce n'est pas l'offre proposée par le système : justifiez votre choix");
        }
        d.setOffreRetenue(retenue);
        d.setMontantRetenu(retenue.getMontantTotal());
        d.setJustificationChoix(justification == null || justification.isBlank() ? null : justification.trim());

        BigDecimal seuil = parametres.seuilValidation();
        boolean auDessus = retenue.getMontantTotal().compareTo(seuil) > 0;
        String nouveau = auDessus ? StatutDemandeAchat.A_VALIDER_DAF : StatutDemandeAchat.A_VALIDER_COMPTABLE;
        demandeService.changerStatut(d, nouveau, u, "Fournisseur retenu : " + retenue.getFournisseur().getNom()
                + " (" + retenue.getMontantTotal().toPlainString() + " Ar, seuil " + seuil.toPlainString() + " Ar → "
                + (auDessus ? "direction financière" : "chef comptable") + ")"
                + (ecartAvecProposition ? ". Justification : " + justification.trim() : ""));
        String message = "Demande d'achat " + d.getReference() + " : " + retenue.getFournisseur().getNom() + " retenu pour "
                + retenue.getMontantTotal().toPlainString() + " Ar, validation attendue.";
        if (auDessus) {
            notifier.validateursAuDessusSeuil(u, message, DemandeAchatService.lien(d));
        } else {
            notifier.validateursSousSeuil(u, message, DemandeAchatService.lien(d));
        }
    }

    private void verifierConsultation(DemandeAchat d) {
        if (!d.statutEst(StatutDemandeAchat.CONSULTATION)) {
            throw new RegleMetierException("La demande n'est pas en consultation des fournisseurs (statut : « "
                    + d.getStatut().getLibelle() + " »)");
        }
    }

    private List<SelectionFournisseur.Critere> criteres(List<OffreFournisseur> offres) {
        return offres.stream().map(this::critere).toList();
    }

    private SelectionFournisseur.Critere critere(OffreFournisseur o) {
        return new SelectionFournisseur.Critere(o.getId(), o.getMontantTotal(), o.getDelaiLivraison(), o.getDelaiPaiement());
    }
}
