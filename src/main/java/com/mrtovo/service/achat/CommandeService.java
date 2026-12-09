package com.mrtovo.service.achat;

import com.mrtovo.entity.HistoriqueStatut;
import com.mrtovo.entity.achat.*;
import com.mrtovo.entity.reference.StatutBonCommande;
import com.mrtovo.exception.RessourceIntrouvableException;
import com.mrtovo.repository.achat.BonCommandeRepository;
import com.mrtovo.security.Roles;
import com.mrtovo.security.UtilisateurConnecte;
import com.mrtovo.service.ReferenceService;
import com.mrtovo.service.TraceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Bon de commande (BC) : émis une fois la demande validée par la direction générale. */
@Service
@RequiredArgsConstructor
@Transactional
public class CommandeService {

    private final BonCommandeRepository commandeRepository;
    private final ReferenceService references;
    private final TraceService traceService;

    @Transactional(readOnly = true)
    public BonCommande trouver(Integer id) {
        return commandeRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Bon de commande introuvable"));
    }

    @Transactional(readOnly = true)
    public List<BonCommande> lister(List<String> statuts) {
        return statuts == null || statuts.isEmpty()
                ? commandeRepository.findAllByOrderByDateEmissionDesc()
                : commandeRepository.findByStatutLibelleInOrderByDateEmissionDesc(statuts);
    }

    @Transactional(readOnly = true)
    public Optional<BonCommande> parDemande(Integer idDemande) {
        return commandeRepository.findByDemandeId(idDemande);
    }

    /** Le bon de commande est visible du service achats, de la finance (paiement) et de la direction. */
    public boolean peutVoir(UtilisateurConnecte u) {
        return u.aRole(Roles.ACHAT) || u.aRole(Roles.FINANCE) || u.aRole(Roles.DIRECTEUR);
    }

    /** Crée le BC depuis l'offre retenue : une ligne par article à acheter, au prix de l'offre. */
    public BonCommande emettre(DemandeAchat demande, UtilisateurConnecte u) {
        OffreFournisseur offre = demande.getOffreRetenue();
        BonCommande bc = new BonCommande();
        bc.setDemande(demande);
        bc.setOffre(offre);
        bc.setFournisseur(offre.getFournisseur());
        bc.setMontantTotal(offre.getMontantTotal());
        bc.setDelaiPaiement(offre.getDelaiPaiement());
        bc.setDateLivraisonPrevue(LocalDate.now().plusDays(offre.getDelaiLivraison()));
        bc.setStatut(references.parLibelle(StatutBonCommande.class, StatutBonCommande.EMIS));
        for (OffreFournisseurLigne ol : offre.getLignes()) {
            BonCommandeLigne l = new BonCommandeLigne();
            l.setBonCommande(bc);
            l.setArticle(ol.getLigne().getArticle());
            l.setQuantiteCommandee(ol.getLigne().getQuantiteAAcheter());
            l.setPrixUnitaire(ol.getPrixUnitaire());
            bc.getLignes().add(l);
        }
        commandeRepository.save(bc);
        bc.setNumero(String.format("BC-%d-%04d", LocalDate.now().getYear(), bc.getId()));
        traceService.tracer(HistoriqueStatut.BON_COMMANDE, bc.getId(), null, StatutBonCommande.EMIS, u,
                "Émis suite à la demande " + demande.getReference());
        return bc;
    }

    public void changerStatut(BonCommande bc, String nouveau, UtilisateurConnecte u, String commentaire) {
        String ancien = bc.getStatut().getLibelle();
        if (ancien.equals(nouveau) && (commentaire == null || commentaire.isBlank())) {
            return;
        }
        if (!ancien.equals(nouveau)) {
            bc.setStatut(references.parLibelle(StatutBonCommande.class, nouveau));
        }
        traceService.tracer(HistoriqueStatut.BON_COMMANDE, bc.getId(), ancien, nouveau, u, commentaire);
    }
}
