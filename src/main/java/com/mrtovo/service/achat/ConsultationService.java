package com.mrtovo.service.achat;

import com.mrtovo.dto.achat.OffreForm;
import com.mrtovo.entity.HistoriqueStatut;
import com.mrtovo.entity.achat.*;
import com.mrtovo.entity.reference.StatutDemandeAchat;
import com.mrtovo.exception.RegleMetierException;
import com.mrtovo.exception.RessourceIntrouvableException;
import com.mrtovo.repository.EmployeRepository;
import com.mrtovo.repository.achat.DemandeCotationRepository;
import com.mrtovo.repository.achat.FournisseurRepository;
import com.mrtovo.repository.achat.OffreFournisseurRepository;
import com.mrtovo.security.UtilisateurConnecte;
import com.mrtovo.service.TraceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Consultation des fournisseurs : saisie des offres (proforma), comparaison et choix du fournisseur. */
@Service
@RequiredArgsConstructor
@Transactional
public class ConsultationService {

    /** Une offre avec ses écarts par rapport au meilleur prix / délai, et l'indication « proposée par le système ». */
    public record OffreComparee(OffreFournisseur offre, SelectionFournisseur.Ecarts ecarts, boolean proposee,
                                BigDecimal ecartPrixMontant, BigDecimal score, boolean meilleurScore) {
    }

    private final DemandeAchatService demandeService;
    private final OffreFournisseurRepository offreRepository;
    private final FournisseurRepository fournisseurRepository;
    private final DemandeCotationRepository cotationRepository;
    private final EmployeRepository employeRepository;
    private final EmailService emailService;
    private final ParametreAchatService parametres;
    private final TraceService traceService;
    private final AchatNotifier notifier;

    @Transactional(readOnly = true)
    public List<OffreFournisseur> offres(Integer idDemande) {
        return offreRepository.findByDemandeIdOrderByDateSaisieAscIdAsc(idDemande);
    }

    @Transactional(readOnly = true)
    public List<DemandeCotation> cotations(Integer idDemande) {
        return cotationRepository.findByDemandeIdOrderByDateEnvoiAscIdAsc(idDemande);
    }

    /**
     * Le service achats choisit les fournisseurs à consulter (au moins 3 au total) et leur envoie la demande de
     * cotation : les articles et quantités à acheter, par e-mail quand la messagerie est configurée.
     */
    public List<DemandeCotation> envoyerCotations(Integer idDemande, List<Integer> idsFournisseurs, UtilisateurConnecte u) {
        DemandeAchat d = demandeService.trouver(idDemande);
        verifierConsultation(d);
        Set<Integer> ids = new LinkedHashSet<>(idsFournisseurs == null ? List.<Integer>of() : idsFournisseurs);
        ids.removeIf(id -> id == null || cotationRepository.existsByDemandeIdAndFournisseurId(idDemande, id));
        if (ids.isEmpty()) {
            throw new RegleMetierException("Choisissez au moins un fournisseur qui n'a pas encore reçu la demande de cotation");
        }
        int dejaConsultes = cotationRepository.findByDemandeIdOrderByDateEnvoiAscIdAsc(idDemande).size();
        int minimum = parametres.nbMinFournisseurs();
        if (dejaConsultes + ids.size() < minimum) {
            throw new RegleMetierException("Il faut consulter au moins " + minimum + " fournisseurs : "
                    + dejaConsultes + " déjà consulté(s), " + ids.size() + " sélectionné(s)");
        }
        List<Fournisseur> fournisseurs = ids.stream().map(id -> fournisseurRepository.findById(id)
                .filter(Fournisseur::isEstActif)
                .orElseThrow(() -> new RegleMetierException("Fournisseur introuvable ou inactif"))).toList();
        var expediteur = employeRepository.findById(u.getId()).orElse(null);
        List<DemandeCotation> envoyees = new java.util.ArrayList<>();
        for (Fournisseur f : fournisseurs) {
            DemandeCotation c = new DemandeCotation();
            c.setDemande(d);
            c.setFournisseur(f);
            c.setExpediteur(expediteur);
            c.setEmailStatut(emailService.envoyer(f.getEmail(),
                    "Demande de cotation " + d.getReference(), corpsCotation(d, f, u)));
            cotationRepository.save(c);
            envoyees.add(c);
        }
        traceService.tracer(HistoriqueStatut.DEMANDE_ACHAT, d.getId(), d.getStatut().getLibelle(), d.getStatut().getLibelle(), u,
                "Demande de cotation envoyée à : " + String.join(", ", fournisseurs.stream().map(Fournisseur::getNom).toList()));
        return envoyees;
    }

    private String corpsCotation(DemandeAchat d, Fournisseur f, UtilisateurConnecte u) {
        StringBuilder sb = new StringBuilder("Bonjour,\n\nNous souhaitons recevoir votre proforma pour la demande d'achat ")
                .append(d.getReference()).append(" (").append(d.getObjet()).append(") :\n\n");
        for (DemandeAchatLigne l : d.getLignes()) {
            if (l.getQuantiteAAcheter() > 0) {
                sb.append(" - ").append(l.getArticle().getLibelle()).append(" : ").append(l.getQuantiteAAcheter())
                        .append(' ').append(l.getArticle().getUnite()).append('\n');
            }
        }
        sb.append("\nMerci d'indiquer, pour chaque ligne, le prix unitaire, ainsi que votre délai de livraison et votre délai de paiement.\n")
                .append("\nCordialement,\n").append(u.getNomComplet()).append(" — Service achats, Mr Tovo\n");
        return sb.toString();
    }

    /** Saisie par le service achats d'une proforma reçue du fournisseur (e-mail, papier ou autre). */
    public OffreFournisseur saisir(Integer idDemande, OffreForm f, UtilisateurConnecte u) {
        DemandeAchat d = demandeService.trouver(idDemande);
        verifierConsultation(d);
        if (f.getIdFournisseur() == null) {
            throw new RegleMetierException("Choisissez le fournisseur");
        }
        Fournisseur fournisseur = fournisseurRepository.findById(f.getIdFournisseur())
                .filter(Fournisseur::isEstActif)
                .orElseThrow(() -> new RegleMetierException("Fournisseur introuvable ou inactif"));
        String canal = f.getCanalReponse() == null || f.getCanalReponse().isBlank() ? "AUTRE" : f.getCanalReponse();
        if (!List.of("EMAIL", "PAPIER", "AUTRE").contains(canal)) {
            throw new RegleMetierException("Canal de réponse invalide");
        }
        return enregistrerOffre(d, fournisseur, f, canal, u);
    }

    /**
     * Le fournisseur dépose lui-même sa proforma depuis son espace. L'identité vient de la session : on ne
     * l'accepte jamais depuis le formulaire, et il faut que la demande de cotation lui ait bien été adressée.
     */
    public OffreFournisseur deposerDepuisPortail(Integer idDemande, Integer idFournisseur, OffreForm f) {
        DemandeAchat d = demandeService.trouver(idDemande);
        Fournisseur fournisseur = fournisseurRepository.findById(idFournisseur)
                .orElseThrow(() -> new RessourceIntrouvableException("Fournisseur introuvable"));
        if (!cotationRepository.existsByDemandeIdAndFournisseurId(idDemande, idFournisseur)) {
            throw new RessourceIntrouvableException("Consultation introuvable");
        }
        verifierConsultation(d);
        OffreFournisseur offre = enregistrerOffre(d, fournisseur, f, "PORTAIL", null);
        notifier.serviceAchats(null, fournisseur.getNom() + " a déposé sa proforma pour la demande " + d.getReference() + ".",
                DemandeAchatService.lien(d));
        return offre;
    }

    private OffreFournisseur enregistrerOffre(DemandeAchat d, Fournisseur fournisseur, OffreForm f, String canal, UtilisateurConnecte u) {
        Integer idDemande = d.getId();
        if (!cotationRepository.existsByDemandeIdAndFournisseurId(idDemande, fournisseur.getId())) {
            throw new RegleMetierException("Envoyez d'abord la demande de cotation à « " + fournisseur.getNom()
                    + " » : une offre ne peut venir que d'un fournisseur consulté");
        }
        if (offreRepository.existsByDemandeIdAndFournisseurId(idDemande, fournisseur.getId())) {
            throw new RegleMetierException("Une offre de « " + fournisseur.getNom() + " » est déjà saisie pour cette demande");
        }
        if (f.getDelaiLivraison() == null || f.getDelaiLivraison() < 0) {
            throw new RegleMetierException("Indiquez le délai de livraison (en jours)");
        }
        if (f.getDelaiPaiement() == null || f.getDelaiPaiement() < 0) {
            throw new RegleMetierException("Indiquez le délai de paiement (en jours)");
        }
        if (f.getValiditeJours() != null && f.getValiditeJours() < 1) {
            throw new RegleMetierException("La durée de validité doit être d'au moins 1 jour");
        }

        OffreFournisseur offre = new OffreFournisseur();
        offre.setDemande(d);
        offre.setFournisseur(fournisseur);
        offre.setReferenceProforma(f.getReferenceProforma() == null || f.getReferenceProforma().isBlank()
                ? null : f.getReferenceProforma().trim());
        offre.setDelaiLivraison(f.getDelaiLivraison());
        offre.setDelaiPaiement(f.getDelaiPaiement());
        offre.setValiditeJours(f.getValiditeJours());
        offre.setCommentaire(f.getCommentaire());
        offre.setCanalReponse(canal);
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
                "Offre " + (u == null ? "déposée par le fournisseur " : "saisie (réponse par " + offre.getLibelleCanal().toLowerCase() + ") : ")
                        + fournisseur.getNom() + " — " + total.toPlainString() + " Ar, livraison " + offre.getDelaiLivraison()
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

    /** Offres avec leurs écarts, leur score multicritère ; l'offre « proposée » est la plus avantageuse selon les règles. */
    @Transactional(readOnly = true)
    public List<OffreComparee> comparer(Integer idDemande) {
        List<OffreFournisseur> offres = offres(idDemande);
        List<SelectionFournisseur.Critere> criteres = criteres(offres);
        SelectionFournisseur.Regles regles = parametres.regles();
        SelectionFournisseur.Poids poids = parametres.poids();
        Integer proposee = SelectionFournisseur.meilleure(criteres, regles);
        BigDecimal minTotal = criteres.stream().map(SelectionFournisseur.Critere::total).min(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        List<BigDecimal> scores = offres.stream().map(o -> SelectionFournisseur.score(critere(o), criteres, poids)).toList();
        BigDecimal meilleur = scores.stream().max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        List<OffreComparee> resultat = new java.util.ArrayList<>();
        for (int i = 0; i < offres.size(); i++) {
            OffreFournisseur o = offres.get(i);
            resultat.add(new OffreComparee(o, SelectionFournisseur.ecarts(critere(o), criteres, regles),
                    o.getId().equals(proposee), o.getMontantTotal().subtract(minTotal), scores.get(i),
                    scores.get(i).compareTo(meilleur) == 0));
        }
        return resultat;
    }

    /** Photographie de l'analyse (valeurs, écarts, seuils, pondérations, scores) conservée avec la décision. */
    private String photographie(Integer idDemande) {
        SelectionFournisseur.Regles r = parametres.regles();
        SelectionFournisseur.Poids p = parametres.poids();
        StringBuilder sb = new StringBuilder("Analyse du ").append(java.time.LocalDateTime.now()
                .format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))).append('\n')
                .append("Seuils : prix ").append(r.ecartPrixPct().stripTrailingZeros().toPlainString()).append(" %, livraison ")
                .append(r.ecartLivraison()).append(" j, paiement ").append(r.ecartPaiement()).append(" j — ordre ")
                .append(String.join(" > ", r.ordre())).append('\n')
                .append("Pondérations : prix ").append(p.prix()).append(" %, livraison ").append(p.livraison())
                .append(" %, paiement ").append(p.paiement()).append(" %\n");
        for (OffreComparee c : comparer(idDemande)) {
            var e = c.ecarts();
            sb.append("- ").append(c.offre().getFournisseur().getNom()).append(" : ")
                    .append(c.offre().getMontantTotal().toPlainString()).append(" Ar (écart ").append(c.ecartPrixMontant().toPlainString())
                    .append(" Ar, ").append(e.prixPct().toPlainString()).append(" %").append(e.prixHorsSeuil() ? " DÉPASSEMENT" : "")
                    .append("), livraison ").append(c.offre().getDelaiLivraison()).append(" j (écart ").append(e.livraisonJours())
                    .append(e.livraisonHorsSeuil() ? " DÉPASSEMENT" : "").append("), paiement ").append(c.offre().getDelaiPaiement())
                    .append(" j (écart ").append(e.paiementJours()).append(e.paiementHorsSeuil() ? " DÉPASSEMENT" : "")
                    .append("), score ").append(c.score().toPlainString())
                    .append(c.proposee() ? " [proposée par le système]" : "").append('\n');
        }
        return sb.toString().trim();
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
        d.setAnalyseSnapshot(photographie(idDemande));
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
