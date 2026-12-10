package com.mrtovo.service.achat;

import com.mrtovo.dto.achat.ReceptionForm;
import com.mrtovo.entity.Employe;
import com.mrtovo.entity.achat.*;
import com.mrtovo.entity.reference.StatutBonCommande;
import com.mrtovo.exception.RegleMetierException;
import com.mrtovo.exception.RessourceIntrouvableException;
import com.mrtovo.repository.EmployeRepository;
import com.mrtovo.repository.achat.BonCommandeLigneRepository;
import com.mrtovo.repository.achat.BonReceptionRepository;
import com.mrtovo.repository.achat.BonRetourRepository;
import com.mrtovo.security.UtilisateurConnecte;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * Réception des marchandises (BR / BL) et gestion des écarts : reliquat, surplus, retours, quarantaine.
 * Deux stocks sont alimentés : utilisable (conforme) et quarantaine (substitution ou produit douteux).
 */
@Service
@RequiredArgsConstructor
@Transactional
public class ReceptionService {

    private final CommandeService commandeService;
    private final BonReceptionRepository receptionRepository;
    private final BonRetourRepository retourRepository;
    private final BonCommandeLigneRepository ligneRepository;
    private final EmployeRepository employeRepository;
    private final StockService stockService;
    private final FactureService factureService;
    private final AchatNotifier notifier;

    @Transactional(readOnly = true)
    public List<BonReception> receptions(Integer idBonCommande) {
        return receptionRepository.findByBonCommandeIdOrderByDateCreationAscIdAsc(idBonCommande);
    }

    @Transactional(readOnly = true)
    public List<BonRetour> retours(Integer idBonCommande) {
        return retourRepository.findByLigneCommandeBonCommandeIdOrderByDateCreationDescIdDesc(idBonCommande);
    }

    public BonReception receptionner(Integer idBonCommande, ReceptionForm f, UtilisateurConnecte u) {
        BonCommande bc = commandeService.trouver(idBonCommande);
        if (!bc.statutEst(StatutBonCommande.EMIS) && !bc.statutEst(StatutBonCommande.PARTIELLEMENT_RECU)) {
            throw new RegleMetierException("Ce bon de commande n'attend plus de réception (statut : « " + bc.getStatut().getLibelle() + " »)");
        }
        if (!u.aRole(com.mrtovo.security.Roles.MAGASINIER)) {
            throw new RegleMetierException("Seul le magasinier enregistre les réceptions");
        }
        if (BonCommande.REFUSEE.equals(bc.getConfirmationFournisseur())) {
            throw new RegleMetierException("Le fournisseur a refusé ce bon de commande : aucune livraison n'est attendue");
        }
        if (f.getDateReception() == null || f.getDateReception().isAfter(LocalDate.now())) {
            throw new RegleMetierException("La date de réception est obligatoire et ne peut pas être dans le futur");
        }
        Employe receptionnaire = employeRepository.findById(u.getId())
                .orElseThrow(() -> new RegleMetierException("Employé introuvable"));

        BonReception br = new BonReception();
        br.setBonCommande(bc);
        br.setReceptionnaire(receptionnaire);
        br.setDateReception(f.getDateReception());
        br.setNumeroBl(blank(f.getNumeroBl()));
        br.setCommentaire(blank(f.getCommentaire()));

        boolean ecartBl = false;
        for (ReceptionForm.LigneForm lf : f.getLignes()) {
            BonCommandeLigne ligne = bc.getLignes().stream().filter(l -> l.getId().equals(lf.getIdLigne())).findFirst()
                    .orElseThrow(() -> new RegleMetierException("Ligne de commande inconnue"));
            int comptee = nz(lf.getQuantiteComptee());
            if (comptee == 0 && lf.getQuantiteBl() == null) {
                continue;
            }
            CalculReception c = CalculReception.calculer(ligne.reliquat(), comptee,
                    nz(lf.getQuantiteNonConforme()), nz(lf.getQuantiteQuarantaine()));
            if (lf.getQuantiteBl() != null && lf.getQuantiteBl() != comptee) {
                ecartBl = true;
            }
            BonReceptionLigne rl = new BonReceptionLigne();
            rl.setBonReception(br);
            rl.setLigneCommande(ligne);
            rl.setQuantiteBl(lf.getQuantiteBl());
            rl.setQuantiteComptee(comptee);
            rl.setQuantiteAcceptee(c.acceptee());
            rl.setQuantiteQuarantaine(c.quarantaine());
            rl.setQuantiteNonConforme(c.nonConforme());
            rl.setQuantiteSurplus(c.surplus());
            rl.setCommentaire(blank(lf.getCommentaire()));
            br.getLignes().add(rl);
        }
        if (br.getLignes().isEmpty()) {
            throw new RegleMetierException("Saisissez au moins une quantité reçue ou inscrite sur le bon de livraison");
        }
        br.setEcartBl(ecartBl);
        receptionRepository.save(br);
        br.setNumero(String.format("BR-%d-%04d", LocalDate.now().getYear(), br.getId()));

        for (BonReceptionLigne rl : br.getLignes()) {
            BonCommandeLigne ligne = rl.getLigneCommande();
            Integer idArticle = ligne.getArticle().getId();
            ligne.setQuantiteRecue(ligne.getQuantiteRecue() + rl.getQuantiteAcceptee());
            ligne.setQuantiteQuarantaine(ligne.getQuantiteQuarantaine() + rl.getQuantiteQuarantaine());
            ligne.setQuantiteSurplus(ligne.getQuantiteSurplus() + rl.getQuantiteSurplus());
            ligne.setQuantiteRetournee(ligne.getQuantiteRetournee() + rl.getQuantiteNonConforme() + rl.getQuantiteSurplus());
            stockService.mouvement(idArticle, MouvementStock.UTILISABLE, rl.getQuantiteAcceptee(),
                    StockService.ENTREE_RECEPTION, br.getNumero(), u);
            stockService.mouvement(idArticle, MouvementStock.QUARANTAINE, rl.getQuantiteQuarantaine(),
                    StockService.ENTREE_QUARANTAINE, br.getNumero(), u);
            creerRetour(ligne, rl.getQuantiteNonConforme(), BonRetour.NON_CONFORME, br, null, u);
            creerRetour(ligne, rl.getQuantiteSurplus(), BonRetour.SURPLUS, br, null, u);
        }
        String resume = "Réception " + br.getNumero() + (br.getNumeroBl() != null ? " (BL " + br.getNumeroBl() + ")" : " (sans BL)")
                + (ecartBl ? " — ÉCART entre le BL et le BR" : "");
        recalculerStatut(bc, u, resume);
        return br;
    }

    /** Décision sur une quantité en quarantaine : la libérer (stock utilisable) ou la renvoyer au fournisseur. */
    public void traiterQuarantaine(Integer idLigne, int quantite, boolean liberer, UtilisateurConnecte u) {
        BonCommandeLigne ligne = ligneRepository.findById(idLigne)
                .orElseThrow(() -> new RessourceIntrouvableException("Ligne de commande introuvable"));
        BonCommande bc = ligne.getBonCommande();
        if (bc.statutEst(StatutBonCommande.PAYE)) {
            throw new RegleMetierException("Ce bon de commande est déjà payé");
        }
        if (quantite < 1 || quantite > ligne.getQuantiteQuarantaine()) {
            throw new RegleMetierException("Quantité invalide : " + ligne.getQuantiteQuarantaine() + " en quarantaine");
        }
        Integer idArticle = ligne.getArticle().getId();
        ligne.setQuantiteQuarantaine(ligne.getQuantiteQuarantaine() - quantite);
        stockService.mouvement(idArticle, MouvementStock.QUARANTAINE, -quantite,
                liberer ? StockService.LIBERATION : StockService.RETOUR_FOURNISSEUR, bc.getNumero(), u);
        if (liberer) {
            ligne.setQuantiteRecue(ligne.getQuantiteRecue() + quantite);
            stockService.mouvement(idArticle, MouvementStock.UTILISABLE, quantite, StockService.LIBERATION, bc.getNumero(), u);
        } else {
            ligne.setQuantiteRetournee(ligne.getQuantiteRetournee() + quantite);
            creerRetour(ligne, quantite, BonRetour.QUARANTAINE_REJET, null, null, u);
        }
        recalculerStatut(bc, u, (liberer ? "Quarantaine libérée : " : "Quarantaine rejetée : ") + quantite + " × " + ligne.getArticle().getLibelle());
    }

    /** Crée un bon de retour (quantité > 0 seulement) ; le numéro est dérivé de son identifiant. */
    public BonRetour creerRetour(BonCommandeLigne ligne, int quantite, String motif, BonReception br,
                                 Reclamation reclamation, UtilisateurConnecte u) {
        if (quantite <= 0) {
            return null;
        }
        BonRetour r = new BonRetour();
        r.setLigneCommande(ligne);
        r.setQuantite(quantite);
        r.setMotif(motif);
        r.setBonReception(br);
        r.setReclamation(reclamation);
        r.setAuteur(u == null ? "Système" : u.getNomComplet());
        retourRepository.save(r);
        r.setNumero(String.format("RET-%d-%04d", LocalDate.now().getYear(), r.getId()));
        return r;
    }

    /**
     * Reçu = tout est arrivé, accepté et sans quarantaine en attente (reliquat nul) ;
     * sinon partiellement reçu. Les produits manquants constituent le reliquat.
     */
    public void recalculerStatut(BonCommande bc, UtilisateurConnecte u, String commentaire) {
        boolean complet = bc.getLignes().stream().allMatch(l -> l.reliquat() == 0 && l.getQuantiteQuarantaine() == 0);
        commandeService.changerStatut(bc, complet ? StatutBonCommande.RECU : StatutBonCommande.PARTIELLEMENT_RECU, u, commentaire);
        // La facture déjà saisie est recontrôlée : la marchandise est peut-être arrivée (ou repartie en retour)
        factureService.recontrolerSiExiste(bc, u);
        if (complet && bc.getDemande() != null) {
            notifier.employe(u, bc.getDemande().getDemandeur(),
                    "La marchandise de votre demande " + bc.getDemande().getReference() + " est arrivée.", "/achats/demandes/" + bc.getDemande().getId());
        }
    }

    private static int nz(Integer v) {
        return v == null ? 0 : v;
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
