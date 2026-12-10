package com.mrtovo.service.achat;

import com.mrtovo.dto.achat.DemandeAchatForm;
import com.mrtovo.entity.Besoin;
import com.mrtovo.entity.Employe;
import com.mrtovo.entity.HistoriqueStatut;
import com.mrtovo.entity.Poste;
import com.mrtovo.entity.achat.Article;
import com.mrtovo.entity.achat.BonCommande;
import com.mrtovo.entity.achat.DemandeAchat;
import com.mrtovo.entity.achat.DemandeAchatLigne;
import com.mrtovo.entity.achat.MouvementStock;
import com.mrtovo.entity.reference.StatutDemandeAchat;
import com.mrtovo.exception.RegleMetierException;
import com.mrtovo.exception.RessourceIntrouvableException;
import com.mrtovo.repository.BesoinRepository;
import com.mrtovo.repository.EmployeRepository;
import com.mrtovo.repository.achat.ArticleRepository;
import com.mrtovo.repository.achat.DemandeAchatRepository;
import com.mrtovo.security.Roles;
import com.mrtovo.security.UtilisateurConnecte;
import com.mrtovo.service.ReferenceService;
import com.mrtovo.service.TraceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Cycle de vie d'une demande d'achat :
 * <pre>
 * cree -> validee superieur -> (contrôle du stock)
 *           satisfaite par le stock                      (tout est en stock : aucun achat)
 *           consultation fournisseurs -> a valider comptable | a valider directeur financier
 *                                     -> a valider direction -> commandee (bon de commande émis)
 * </pre>
 * Matière première : lancée directement par le service achats (pas de validation du supérieur).
 */
@Service
@RequiredArgsConstructor
@Transactional
public class DemandeAchatService {

    private final DemandeAchatRepository demandeRepository;
    private final EmployeRepository employeRepository;
    private final ArticleRepository articleRepository;
    private final BesoinRepository besoinRepository;
    private final ReferenceService references;
    private final TraceService traceService;
    private final StockService stockService;
    private final CommandeService commandeService;
    private final AchatNotifier notifier;

    // ------------------------------------------------------------------ lecture

    @Transactional(readOnly = true)
    public DemandeAchat trouver(Integer id) {
        return demandeRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Demande d'achat introuvable"));
    }

    @Transactional(readOnly = true)
    public List<DemandeAchat> mesDemandes(UtilisateurConnecte u) {
        return demandeRepository.findByDemandeurIdOrderByDateCreationDesc(u.getId());
    }

    @Transactional(readOnly = true)
    public List<DemandeAchat> listerParStatut(String statut) {
        return statut == null || statut.isBlank()
                ? demandeRepository.findAllByOrderByDateCreationDesc()
                : demandeRepository.findByStatutLibelleOrderByDateCreationDesc(statut);
    }

    @Transactional(readOnly = true)
    public List<DemandeAchat> aValiderParSuperieur(UtilisateurConnecte u) {
        return demandeRepository.findByStatutLibelleOrderByDateCreationDesc(StatutDemandeAchat.CREE).stream()
                .filter(d -> peutValiderSuperieur(d, u)).toList();
    }

    @Transactional(readOnly = true)
    public List<DemandeAchat> aValiderFinance(UtilisateurConnecte u) {
        return demandeRepository.findByStatutLibelleInOrderByDateCreationDesc(
                        List.of(StatutDemandeAchat.A_VALIDER_COMPTABLE, StatutDemandeAchat.A_VALIDER_DAF)).stream()
                .filter(d -> peutValiderFinance(d, u)).toList();
    }

    @Transactional(readOnly = true)
    public List<DemandeAchat> aValiderParDirection() {
        return demandeRepository.findByStatutLibelleOrderByDateCreationDesc(StatutDemandeAchat.A_VALIDER_DIRECTION);
    }

    /** Qui peut consulter la demande : le demandeur, le service achats, la finance, la direction, le manager du département. */
    @Transactional(readOnly = true)
    public boolean peutVoir(DemandeAchat d, UtilisateurConnecte u) {
        return Objects.equals(d.getDemandeur().getId(), u.getId())
                || u.aRole(Roles.ACHAT) || u.aRole(Roles.FINANCE) || u.aRole(Roles.DIRECTEUR)
                || (u.aRole(Roles.MANAGER) && Objects.equals(d.getDepartement().getId(), u.getIdDepartement()));
    }

    // ------------------------------------------------------------------ droits de validation

    private boolean demandeurEstSonManager(DemandeAchat d) {
        Employe manager = d.getDepartement().getManagerActuel();
        return manager == null || manager.getId().equals(d.getDemandeur().getId());
    }

    /** Supérieur hiérarchique : manager du département, ou direction générale si le demandeur est lui-même ce manager. */
    @Transactional(readOnly = true)
    public boolean peutValiderSuperieur(DemandeAchat d, UtilisateurConnecte u) {
        if (!d.statutEst(StatutDemandeAchat.CREE) || d.estMatierePremiere()
                || d.getDemandeur().getId().equals(u.getId())) {
            return false;
        }
        if (u.aRole(Roles.DIRECTEUR)) {
            return true;
        }
        return u.aRole(Roles.MANAGER) && !demandeurEstSonManager(d)
                && Objects.equals(u.getIdDepartement(), d.getDepartement().getId());
    }

    /** Sous le seuil : chef comptable (ou direction financière) ; au-dessus : direction financière obligatoire. */
    @Transactional(readOnly = true)
    public boolean peutValiderFinance(DemandeAchat d, UtilisateurConnecte u) {
        if (d.statutEst(StatutDemandeAchat.A_VALIDER_COMPTABLE)) {
            return u.aRole(Roles.CHEF_COMPTABLE) || u.aRole(Roles.DAF) || u.aRole(Roles.DIRECTEUR);
        }
        if (d.statutEst(StatutDemandeAchat.A_VALIDER_DAF)) {
            return u.aRole(Roles.DAF) || u.aRole(Roles.DIRECTEUR);
        }
        return false;
    }

    @Transactional(readOnly = true)
    public boolean peutRefuser(DemandeAchat d, UtilisateurConnecte u) {
        return switch (d.getStatut().getLibelle()) {
            case StatutDemandeAchat.CREE -> peutValiderSuperieur(d, u);
            case StatutDemandeAchat.VALIDEE_SUPERIEUR, StatutDemandeAchat.CONSULTATION -> u.aRole(Roles.ACHAT);
            case StatutDemandeAchat.A_VALIDER_COMPTABLE, StatutDemandeAchat.A_VALIDER_DAF -> peutValiderFinance(d, u);
            case StatutDemandeAchat.A_VALIDER_DIRECTION -> u.aRole(Roles.DIRECTEUR);
            default -> false;
        };
    }

    // ------------------------------------------------------------------ création

    public DemandeAchat creer(DemandeAchatForm f, UtilisateurConnecte u) {
        boolean achat = u.aRole(Roles.ACHAT);
        Employe demandeur = employe(u.getId());
        String canal = DemandeAchat.SYSTEME;
        if (achat && f.getIdDemandeur() != null && !f.getIdDemandeur().equals(u.getId())) {
            demandeur = employe(f.getIdDemandeur());
            canal = DemandeAchat.EMAIL;
        }
        Poste poste = demandeur.getPosteActuel();
        if (poste == null || poste.getDepartement() == null) {
            throw new RegleMetierException("Le demandeur doit occuper un poste dans un département");
        }
        String type = f.getTypeAchat();
        if (!DemandeAchat.MATIERE_PREMIERE.equals(type) && !DemandeAchat.HORS_MATIERE_PREMIERE.equals(type)) {
            throw new RegleMetierException("Type d'achat invalide");
        }
        if (DemandeAchat.MATIERE_PREMIERE.equals(type) && !achat) {
            throw new RegleMetierException("Une demande de matière première est lancée directement par le service achats");
        }

        DemandeAchat d = new DemandeAchat();
        boolean matierePremiere = DemandeAchat.MATIERE_PREMIERE.equals(type);
        remplirLignes(d, f, matierePremiere);
        if (f.getIdBesoin() != null) {
            Besoin besoin = besoinRepository.findById(f.getIdBesoin())
                    .orElseThrow(() -> new RegleMetierException("Besoin en personnel introuvable"));
            if (!besoin.getDepartement().getId().equals(poste.getDepartement().getId())) {
                throw new RegleMetierException("Ce besoin en personnel appartient à un autre département");
            }
            d.setBesoin(besoin);
        }
        d.setDemandeur(demandeur);
        d.setDepartement(poste.getDepartement());
        d.setTypeAchat(type);
        d.setCanal(canal);
        d.setObjet(f.getObjet().trim());
        d.setMotif(f.getMotif().trim());
        d.setDateSouhaitee(f.getDateSouhaitee());
        d.setStatut(references.parLibelle(StatutDemandeAchat.class, StatutDemandeAchat.CREE));
        demandeRepository.save(d);
        d.setReference(String.format("DA-%d-%04d", LocalDate.now().getYear(), d.getId()));
        traceService.tracer(HistoriqueStatut.DEMANDE_ACHAT, d.getId(), null, StatutDemandeAchat.CREE, u,
                canal.equals(DemandeAchat.EMAIL) ? "Demande reçue par e-mail, saisie par " + u.getNomComplet() : null);

        String lien = lien(d);
        if (matierePremiere) {
            changerStatut(d, StatutDemandeAchat.VALIDEE_SUPERIEUR, u,
                    "Matière première : lancée directement par le service achats, sans validation du supérieur");
            notifier.serviceAchats(u, "Demande d'achat " + d.getReference() + " (matière première) : stock à contrôler.", lien);
        } else if (poste.isEstDirecteur()) {
            changerStatut(d, StatutDemandeAchat.VALIDEE_SUPERIEUR, u, "Demande de la direction générale : validée d'office");
            notifier.serviceAchats(u, "Demande d'achat " + d.getReference() + " : stock à contrôler.", lien);
        } else {
            notifier.superieur(u, d, "Demande d'achat " + d.getReference() + " de " + demandeur.getNomComplet()
                    + " à valider : " + d.getObjet(), lien);
        }
        if (!demandeur.getId().equals(u.getId())) {
            notifier.employe(u, demandeur, "Une demande d'achat a été saisie en votre nom : " + d.getReference(), lien);
        }
        return d;
    }

    /** Lignes de la demande : lignes vides ignorées, même article regroupé, article cohérent avec le type d'achat. */
    private void remplirLignes(DemandeAchat d, DemandeAchatForm f, boolean matierePremiere) {
        Map<Integer, Integer> quantites = new LinkedHashMap<>();
        for (DemandeAchatForm.LigneForm l : f.getLignes()) {
            if (l.getIdArticle() == null && l.getQuantite() == null) {
                continue;
            }
            if (l.getIdArticle() == null || l.getQuantite() == null || l.getQuantite() < 1) {
                throw new RegleMetierException("Chaque ligne doit avoir un article et une quantité d'au moins 1");
            }
            quantites.merge(l.getIdArticle(), l.getQuantite(), Integer::sum);
        }
        if (quantites.isEmpty()) {
            throw new RegleMetierException("Ajoutez au moins un article à la demande");
        }
        for (Map.Entry<Integer, Integer> e : quantites.entrySet()) {
            Article article = articleRepository.findById(e.getKey())
                    .orElseThrow(() -> new RegleMetierException("Article introuvable"));
            if (article.isEstMatierePremiere() != matierePremiere) {
                throw new RegleMetierException(article.isEstMatierePremiere()
                        ? "« " + article.getLibelle() + " » est une matière première : lancez une demande de type matière première"
                        : "« " + article.getLibelle() + " » n'est pas une matière première : il suit le circuit hors matière première");
            }
            DemandeAchatLigne ligne = new DemandeAchatLigne();
            ligne.setArticle(article);
            ligne.setQuantiteDemandee(e.getValue());
            d.ajouterLigne(ligne);
        }
    }

    // ------------------------------------------------------------------ correction demandée par le supérieur

    /** Le supérieur renvoie la demande à son auteur avec un commentaire obligatoire. */
    public void demanderCorrection(Integer id, String commentaire, UtilisateurConnecte u) {
        DemandeAchat d = trouver(id);
        if (!peutValiderSuperieur(d, u)) {
            throw new RegleMetierException("Vous ne pouvez pas traiter cette demande");
        }
        if (commentaire == null || commentaire.isBlank()) {
            throw new RegleMetierException("Indiquez ce qui doit être corrigé");
        }
        d.setCommentaireCorrection(commentaire.trim());
        changerStatut(d, StatutDemandeAchat.A_CORRIGER, u, "Correction demandée : " + commentaire.trim());
        notifier.employe(u, d.getDemandeur(), "Votre demande d'achat " + d.getReference() + " doit être corrigée : " + commentaire.trim(),
                "/espace/achats/" + d.getId() + "/corriger");
    }

    public boolean peutCorriger(DemandeAchat d, UtilisateurConnecte u) {
        return d.statutEst(StatutDemandeAchat.A_CORRIGER) && d.getDemandeur().getId().equals(u.getId());
    }

    /** Le demandeur corrige sa demande puis la soumet de nouveau à son supérieur. */
    public void corriger(Integer id, DemandeAchatForm f, UtilisateurConnecte u) {
        DemandeAchat d = trouver(id);
        if (!peutCorriger(d, u)) {
            throw new RegleMetierException("Cette demande n'est pas à corriger");
        }
        if (f.getObjet() == null || f.getObjet().isBlank() || f.getMotif() == null || f.getMotif().isBlank()) {
            throw new RegleMetierException("L'objet et la justification du besoin sont obligatoires");
        }
        d.getLignes().clear();
        demandeRepository.flush();
        remplirLignes(d, f, false);
        d.setObjet(f.getObjet().trim());
        d.setMotif(f.getMotif().trim());
        d.setDateSouhaitee(f.getDateSouhaitee());
        d.setCommentaireCorrection(null);
        changerStatut(d, StatutDemandeAchat.CREE, u, "Demande corrigée et soumise de nouveau");
        notifier.superieur(u, d, "Demande d'achat " + d.getReference() + " corrigée par " + d.getDemandeur().getNomComplet()
                + " : à valider de nouveau.", lien(d));
    }

    // ------------------------------------------------------------------ supérieur hiérarchique

    public void validerSuperieur(Integer id, String commentaire, UtilisateurConnecte u) {
        DemandeAchat d = trouver(id);
        if (!peutValiderSuperieur(d, u)) {
            throw new RegleMetierException("Vous ne pouvez pas valider cette demande");
        }
        changerStatut(d, StatutDemandeAchat.VALIDEE_SUPERIEUR, u, commentaire);
        notifier.employe(u, d.getDemandeur(), "Votre demande d'achat " + d.getReference() + " a été validée par votre supérieur.", lien(d));
        notifier.serviceAchats(u, "Demande d'achat " + d.getReference() + " validée : stock à contrôler.", lien(d));
    }

    // ------------------------------------------------------------------ contrôle du stock (service achats)

    /**
     * Le service achats consulte le stock réel. Ce qui est en stock est servi sans achat (et retiré du stock) ;
     * le reste passe à la consultation des fournisseurs.
     */
    public void controlerStock(Integer id, UtilisateurConnecte u) {
        DemandeAchat d = trouver(id);
        if (!d.statutEst(StatutDemandeAchat.VALIDEE_SUPERIEUR)) {
            throw new RegleMetierException("Le stock se contrôle sur une demande validée par le supérieur (statut actuel : « "
                    + d.getStatut().getLibelle() + " »)");
        }
        int totalAAcheter = 0;
        StringBuilder resume = new StringBuilder();
        for (DemandeAchatLigne l : d.getLignes()) {
            int servi = Math.min(l.getArticle().getQuantiteUtilisable(), l.getQuantiteDemandee());
            if (servi > 0) {
                stockService.mouvement(l.getArticle().getId(), MouvementStock.UTILISABLE, -servi,
                        StockService.SORTIE_DEMANDE, d.getReference(), u);
            }
            l.setQuantiteStock(servi);
            l.setQuantiteAAcheter(l.getQuantiteDemandee() - servi);
            totalAAcheter += l.getQuantiteAAcheter();
            resume.append(l.getArticle().getLibelle()).append(" : ").append(servi).append(" servi(s) du stock, ")
                    .append(l.getQuantiteAAcheter()).append(" à acheter. ");
        }
        d.setDateControleStock(LocalDateTime.now());
        if (totalAAcheter == 0) {
            changerStatut(d, StatutDemandeAchat.SATISFAITE_STOCK, u, "Tout est en stock : aucun achat. " + resume);
            notifier.employe(u, d.getDemandeur(), "Votre demande " + d.getReference() + " est satisfaite depuis le stock.", lien(d));
        } else {
            changerStatut(d, StatutDemandeAchat.CONSULTATION, u, resume.toString().trim());
        }
    }

    // ------------------------------------------------------------------ validation finance puis direction

    public void validerFinance(Integer id, String commentaire, UtilisateurConnecte u) {
        DemandeAchat d = trouver(id);
        if (!peutValiderFinance(d, u)) {
            throw new RegleMetierException(d.statutEst(StatutDemandeAchat.A_VALIDER_DAF)
                    ? "Au-dessus du seuil, la validation de la direction financière est obligatoire"
                    : "Vous ne pouvez pas valider cette demande");
        }
        changerStatut(d, StatutDemandeAchat.A_VALIDER_DIRECTION, u, commentaire);
        notifier.direction(u, "Demande d'achat " + d.getReference() + " validée par la finance : décision de la direction attendue.", lien(d));
    }

    /** La direction générale tranche en dernier ressort ; sa validation émet le bon de commande. */
    public BonCommande validerDirection(Integer id, String commentaire, UtilisateurConnecte u) {
        DemandeAchat d = trouver(id);
        if (!d.statutEst(StatutDemandeAchat.A_VALIDER_DIRECTION) || !u.aRole(Roles.DIRECTEUR)) {
            throw new RegleMetierException("Seule la direction générale peut valider cette demande à ce stade");
        }
        BonCommande bc = commandeService.emettre(d, u);
        changerStatut(d, StatutDemandeAchat.COMMANDEE, u,
                (commentaire == null || commentaire.isBlank() ? "" : commentaire.trim() + " — ") + "Bon de commande " + bc.getNumero() + " émis");
        notifier.employe(u, d.getDemandeur(), "Votre demande " + d.getReference() + " est validée : bon de commande " + bc.getNumero() + " émis.", lien(d));
        notifier.serviceAchats(u, "Bon de commande " + bc.getNumero() + " émis à " + bc.getFournisseur().getNom() + ".",
                "/achats/commandes/" + bc.getId());
        return bc;
    }

    /** La direction écarte le choix : retour en consultation pour de nouvelles offres (motif obligatoire). */
    public void rejeterConsultation(Integer id, String motif, UtilisateurConnecte u) {
        DemandeAchat d = trouver(id);
        if (!d.statutEst(StatutDemandeAchat.A_VALIDER_DIRECTION) || !u.aRole(Roles.DIRECTEUR)) {
            throw new RegleMetierException("Seule la direction générale peut rejeter la consultation à ce stade");
        }
        if (motif == null || motif.isBlank()) {
            throw new RegleMetierException("Indiquez le motif : le service achats doit savoir ce qu'il faut revoir");
        }
        d.setOffreRetenue(null);
        d.setMontantRetenu(null);
        d.setJustificationChoix(null);
        changerStatut(d, StatutDemandeAchat.CONSULTATION, u, "Consultation rejetée par la direction, nouvelle consultation demandée : " + motif.trim());
        notifier.serviceAchats(u, "La direction a rejeté le choix pour " + d.getReference() + " : " + motif.trim(), lien(d));
    }

    // ------------------------------------------------------------------ refus

    public void refuser(Integer id, String motif, UtilisateurConnecte u) {
        DemandeAchat d = trouver(id);
        if (motif == null || motif.isBlank()) {
            throw new RegleMetierException("Indiquez le motif du refus");
        }
        if (!peutRefuser(d, u)) {
            throw new RegleMetierException("Vous ne pouvez pas refuser cette demande à ce stade");
        }
        if (d.stockControle()) {
            // Les quantités déjà servies depuis le stock y retournent
            for (DemandeAchatLigne l : d.getLignes()) {
                stockService.mouvement(l.getArticle().getId(), MouvementStock.UTILISABLE, l.getQuantiteStock(),
                        StockService.RETOUR_STOCK, d.getReference() + " refusée", u);
            }
        }
        changerStatut(d, StatutDemandeAchat.REFUSEE, u, motif.trim());
        notifier.employe(u, d.getDemandeur(), "Votre demande d'achat " + d.getReference() + " a été refusée : " + motif.trim(), lien(d));
    }

    // ------------------------------------------------------------------ outils partagés

    /** Changement de statut tracé (utilisé aussi par la consultation des fournisseurs). */
    public void changerStatut(DemandeAchat d, String nouveau, UtilisateurConnecte u, String commentaire) {
        String ancien = d.getStatut().getLibelle();
        d.setStatut(references.parLibelle(StatutDemandeAchat.class, nouveau));
        traceService.tracer(HistoriqueStatut.DEMANDE_ACHAT, d.getId(), ancien, nouveau, u,
                commentaire == null || commentaire.isBlank() ? null : commentaire.trim());
    }

    public static String lien(DemandeAchat d) {
        return "/achats/demandes/" + d.getId();
    }

    private Employe employe(Integer id) {
        return employeRepository.findById(id).orElseThrow(() -> new RegleMetierException("Employé introuvable"));
    }
}
