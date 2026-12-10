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

    /** Suivi d'un fournisseur consulté : état de sa réponse et offre éventuelle. */
    public record Suivi(DemandeCotation cotation, OffreFournisseur offre, String libelle) {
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
    private final FournisseurService fournisseurService;
    private final ProformaPdfService proformaPdfService;
    private final com.mrtovo.service.NotificationService notificationService;

    @Transactional(readOnly = true)
    public List<OffreFournisseur> offres(Integer idDemande) {
        return offreRepository.findByDemandeIdOrderByDateSaisieAscIdAsc(idDemande);
    }

    @Transactional(readOnly = true)
    public OffreFournisseur offre(Integer idOffre) {
        return offreRepository.findById(idOffre).orElseThrow(() -> new RessourceIntrouvableException("Offre introuvable"));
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
        List<Fournisseur> compatibles = fournisseurService.compatibles(d);
        if (compatibles.size() < minimum) {
            throw new RegleMetierException("Seulement " + compatibles.size() + " fournisseur(s) compatible(s) avec les articles à acheter "
                    + "pour un minimum de " + minimum + " : ajoutez des fournisseurs ou leurs catégories dans le menu Fournisseurs");
        }
        List<Fournisseur> fournisseurs = ids.stream().map(id -> fournisseurRepository.findById(id)
                .filter(Fournisseur::isEstActif)
                .orElseThrow(() -> new RegleMetierException("Fournisseur introuvable ou inactif"))).toList();
        for (Fournisseur f : fournisseurs) {
            if (compatibles.stream().noneMatch(c -> c.getId().equals(f.getId()))) {
                throw new RegleMetierException("« " + f.getNom() + " » ne commercialise pas les articles à acheter");
            }
        }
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
            notificationService.notifierFournisseur(f, "Nouvelle demande de cotation " + d.getReference() + " : " + d.getObjet()
                    + (d.getDateSouhaitee() != null ? " (livraison souhaitée le "
                    + d.getDateSouhaitee().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")) + ")" : ""),
                    "/fournisseur/cotations/" + d.getId());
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
        if (d.getDateSouhaitee() != null) {
            sb.append("\nDate de livraison souhaitée : ")
                    .append(d.getDateSouhaitee().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))).append('\n');
        }
        sb.append("\nMerci de déposer votre offre dans votre espace fournisseur : quantité disponible, prix unitaire, délai de livraison, ")
                .append("délai de paiement, numéro et PDF de votre proforma.\n")
                .append("\nCordialement,\n").append(u.getNomComplet()).append(" — Service achats, Mr Tovo\n");
        return sb.toString();
    }

    /**
     * Le fournisseur dépose lui-même sa proforma depuis son espace. L'identité vient de la session : on ne
     * l'accepte jamais depuis le formulaire, et il faut que la demande de cotation lui ait bien été adressée.
     */
    public OffreFournisseur deposerDepuisPortail(Integer idDemande, Integer idFournisseur, OffreForm f) {
        DemandeAchat d = demandeService.trouver(idDemande);
        Fournisseur fournisseur = fournisseurRepository.findById(idFournisseur)
                .orElseThrow(() -> new RessourceIntrouvableException("Fournisseur introuvable"));
        DemandeCotation cotation = cotationRepository.findByDemandeIdOrderByDateEnvoiAscIdAsc(idDemande).stream()
                .filter(c -> c.getFournisseur().getId().equals(idFournisseur)).findFirst()
                .orElseThrow(() -> new RessourceIntrouvableException("Consultation introuvable"));
        verifierConsultation(d);
        if (cotation.estRefusee()) {
            throw new RegleMetierException("Vous avez refusé cette demande de cotation");
        }
        // Importation manuelle d'un PDF : facultative, vérifiée si elle est fournie
        var importe = f.getProforma();
        String nomImporte = null;
        byte[] contenuImporte = null;
        if (importe != null && !importe.isEmpty()) {
            if (importe.getSize() > 5L * 1024 * 1024) {
                throw new RegleMetierException("Le PDF importé ne doit pas dépasser 5 Mo");
            }
            nomImporte = importe.getOriginalFilename() == null ? "proforma.pdf" : importe.getOriginalFilename();
            try {
                contenuImporte = importe.getBytes();
            } catch (java.io.IOException e) {
                throw new RegleMetierException("Le fichier n'a pas pu être lu : réessayez");
            }
            boolean entetePdf = contenuImporte.length > 4 && contenuImporte[0] == '%' && contenuImporte[1] == 'P'
                    && contenuImporte[2] == 'D' && contenuImporte[3] == 'F';
            if (!nomImporte.toLowerCase().endsWith(".pdf") || !entetePdf) {
                throw new RegleMetierException("Le fichier importé doit être un PDF");
            }
        }
        OffreFournisseur offre = enregistrerOffre(d, fournisseur, f, "PORTAIL", null);
        // Le PDF est toujours (re)généré à partir des données définitives de l'offre enregistrée
        offre.setProformaPdf(proformaPdfService.generer(donneesProforma(offre)));
        offre.setProformaNom(offre.getReferenceProforma() + ".pdf");
        if (contenuImporte != null) {
            offre.setProformaImporteNom(nomImporte.length() > 200 ? nomImporte.substring(nomImporte.length() - 200) : nomImporte);
            offre.setProformaImportePdf(contenuImporte);
        }
        cotation.setDateReponse(java.time.LocalDateTime.now());
        notifier.serviceAchats(null, fournisseur.getNom() + " a envoyé son offre (proforma " + offre.getReferenceProforma()
                + ") pour la demande " + d.getReference() + ".", DemandeAchatService.lien(d));
        return offre;
    }

    /** Numéro unique de proforma : une seule offre par fournisseur et par demande, donc un numéro stable avant et après l'envoi. */
    public static String numeroProforma(DemandeAchat d, Fournisseur f) {
        return String.format("PF-%d-%04d-%03d", d.getDateCreation() == null ? java.time.LocalDate.now().getYear()
                : d.getDateCreation().getYear(), d.getId(), f.getId());
    }

    private ProformaPdfService.Proforma donneesProforma(OffreFournisseur o) {
        List<ProformaPdfService.Ligne> lignes = o.getLignes().stream()
                .map(ol -> new ProformaPdfService.Ligne(ol.getLigne().getArticle().getDesignation(), ol.getLigne().getArticle().getUnite(),
                        ol.getLigne().getQuantiteAAcheter(), ol.getQuantiteDisponible(), ol.getPrixUnitaire())).toList();
        return new ProformaPdfService.Proforma(o.getReferenceProforma(), java.time.LocalDate.now(), o.getDemande().getReference(),
                o.getDemande().getObjet(), o.getDemande().getDateSouhaitee(), o.getFournisseur(), lignes, o.getMontantTotal(),
                o.getDelaiLivraison(), o.getDelaiPaiement(), o.getValiditeJours(), o.getCommentaire());
    }

    /**
     * Aperçu de la proforma à partir du formulaire en cours, <b>sans rien enregistrer</b> : le fournisseur peut la
     * visualiser et la télécharger avant d'envoyer son offre.
     */
    @Transactional(readOnly = true)
    public byte[] apercuProforma(Integer idDemande, Integer idFournisseur, OffreForm f) {
        DemandeAchat d = demandeService.trouver(idDemande);
        Fournisseur fournisseur = fournisseurRepository.findById(idFournisseur)
                .orElseThrow(() -> new RessourceIntrouvableException("Fournisseur introuvable"));
        DemandeCotation cotation = cotationRepository.findByDemandeIdOrderByDateEnvoiAscIdAsc(idDemande).stream()
                .filter(c -> c.getFournisseur().getId().equals(idFournisseur)).findFirst()
                .orElseThrow(() -> new RessourceIntrouvableException("Consultation introuvable"));
        verifierConsultation(d);
        if (cotation.estRefusee()) {
            throw new RegleMetierException("Vous avez refusé cette demande de cotation");
        }
        verifierConditions(f);
        List<ProformaPdfService.Ligne> lignes = new java.util.ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (DemandeAchatLigne l : d.getLignes()) {
            if (l.getQuantiteAAcheter() <= 0) {
                continue;
            }
            BigDecimal prix = prixSaisi(l, f);
            Integer dispo = disponibleSaisie(l, f);
            lignes.add(new ProformaPdfService.Ligne(l.getArticle().getDesignation(), l.getArticle().getUnite(),
                    l.getQuantiteAAcheter(), dispo, prix));
            total = total.add(prix.multiply(BigDecimal.valueOf(l.getQuantiteAAcheter())));
        }
        return proformaPdfService.generer(new ProformaPdfService.Proforma(numeroProforma(d, fournisseur), java.time.LocalDate.now(),
                d.getReference(), d.getObjet(), d.getDateSouhaitee(), fournisseur, lignes, total, f.getDelaiLivraison(),
                f.getDelaiPaiement(), f.getValiditeJours(), f.getCommentaire()));
    }

    private void verifierConditions(OffreForm f) {
        if (f.getDelaiLivraison() == null || f.getDelaiLivraison() < 0) {
            throw new RegleMetierException("Indiquez le délai de livraison (en jours)");
        }
        if (f.getDelaiPaiement() == null || f.getDelaiPaiement() < 0) {
            throw new RegleMetierException("Indiquez le délai de paiement (en jours)");
        }
        if (f.getValiditeJours() != null && f.getValiditeJours() < 1) {
            throw new RegleMetierException("La durée de validité doit être d'au moins 1 jour");
        }
    }

    private BigDecimal prixSaisi(DemandeAchatLigne l, OffreForm f) {
        BigDecimal prix = f.getPrix().get(l.getId());
        if (prix == null || prix.signum() < 0) {
            throw new RegleMetierException("Indiquez le prix unitaire de « " + l.getArticle().getLibelle() + " »");
        }
        return prix;
    }

    private Integer disponibleSaisie(DemandeAchatLigne l, OffreForm f) {
        Integer dispo = f.getDisponible().get(l.getId());
        if (dispo == null || dispo < 0) {
            throw new RegleMetierException("Indiquez la quantité disponible de « " + l.getArticle().getLibelle() + " »");
        }
        return dispo;
    }

    /** Le fournisseur décline la demande de cotation (motif obligatoire). */
    public void refuserCotation(Integer idDemande, Integer idFournisseur, String motif) {
        DemandeAchat d = demandeService.trouver(idDemande);
        DemandeCotation c = cotationRepository.findByDemandeIdOrderByDateEnvoiAscIdAsc(idDemande).stream()
                .filter(x -> x.getFournisseur().getId().equals(idFournisseur)).findFirst()
                .orElseThrow(() -> new RessourceIntrouvableException("Consultation introuvable"));
        verifierConsultation(d);
        if (offreRepository.existsByDemandeIdAndFournisseurId(idDemande, idFournisseur)) {
            throw new RegleMetierException("Vous avez déjà envoyé une offre : elle ne peut plus être refusée");
        }
        if (c.estRefusee()) {
            throw new RegleMetierException("Vous avez déjà refusé cette demande");
        }
        if (motif == null || motif.isBlank()) {
            throw new RegleMetierException("Indiquez le motif du refus");
        }
        c.setStatut(DemandeCotation.REFUSEE);
        c.setMotifRefus(motif.trim());
        c.setDateReponse(java.time.LocalDateTime.now());
        traceService.tracer(HistoriqueStatut.DEMANDE_ACHAT, d.getId(), d.getStatut().getLibelle(), d.getStatut().getLibelle(), null,
                c.getFournisseur().getNom() + " a refusé la demande de cotation : " + motif.trim());
        notifier.serviceAchats(null, c.getFournisseur().getNom() + " a refusé la demande de cotation " + d.getReference() + " : " + motif.trim(),
                DemandeAchatService.lien(d));
    }

    /** Première ouverture de la demande par le fournisseur : le suivi passe à « en attente de réponse ». */
    public void marquerConsultee(Integer idDemande, Integer idFournisseur) {
        cotationRepository.findByDemandeIdOrderByDateEnvoiAscIdAsc(idDemande).stream()
                .filter(c -> c.getFournisseur().getId().equals(idFournisseur) && c.getDateConsultation() == null)
                .forEach(c -> c.setDateConsultation(java.time.LocalDateTime.now()));
    }

    /** Suivi de chaque fournisseur consulté (envoyée, en attente, offre reçue, refusée). */
    @Transactional(readOnly = true)
    public List<Suivi> suivi(Integer idDemande) {
        List<OffreFournisseur> offres = offres(idDemande);
        return cotations(idDemande).stream().map(c -> {
            OffreFournisseur o = offres.stream().filter(x -> x.getFournisseur().getId().equals(c.getFournisseur().getId()))
                    .findFirst().orElse(null);
            return new Suivi(c, o, c.libelleSuivi(o != null));
        }).toList();
    }

    @Transactional(readOnly = true)
    public List<OffreFournisseur> offresValides(Integer idDemande) {
        return offres(idDemande).stream().filter(OffreFournisseur::estValide).toList();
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
        verifierConditions(f);

        OffreFournisseur offre = new OffreFournisseur();
        offre.setDemande(d);
        offre.setFournisseur(fournisseur);
        // Offre déposée dans l'espace fournisseur : numéro de proforma généré, unique ; sinon numéro éventuellement connu
        offre.setReferenceProforma("PORTAIL".equals(canal) ? numeroProforma(d, fournisseur)
                : (f.getReferenceProforma() == null || f.getReferenceProforma().isBlank() ? null : f.getReferenceProforma().trim()));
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
            BigDecimal prix = prixSaisi(l, f);
            Integer dispo = disponibleSaisie(l, f);
            OffreFournisseurLigne ol = new OffreFournisseurLigne();
            ol.setOffre(offre);
            ol.setLigne(l);
            ol.setPrixUnitaire(prix);
            ol.setQuantiteDisponible(dispo);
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

    /** Offres avec leurs écarts, leur score multicritère ; l'offre « proposée » est la plus avantageuse selon les règles. */
    @Transactional(readOnly = true)
    public List<OffreComparee> comparer(Integer idDemande) {
        List<OffreFournisseur> offres = offresValides(idDemande);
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
        List<OffreFournisseur> offres = offresValides(idDemande);
        int minimum = parametres.nbMinFournisseurs();
        if (offres.size() < minimum) {
            throw new RegleMetierException("Il faut au moins " + minimum + " offres valides pour comparer et choisir ("
                    + offres.size() + " reçue(s) : une offre est valide si le fournisseur peut livrer toute la quantité)");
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
