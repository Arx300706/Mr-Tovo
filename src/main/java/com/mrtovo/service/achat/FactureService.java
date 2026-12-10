package com.mrtovo.service.achat;

import com.mrtovo.dto.achat.FactureForm;
import com.mrtovo.entity.HistoriqueStatut;
import com.mrtovo.entity.achat.BonCommande;
import com.mrtovo.dto.achat.PaiementForm;
import com.mrtovo.entity.achat.Facture;
import com.mrtovo.entity.achat.PaiementFacture;
import com.mrtovo.entity.reference.StatutBonCommande;
import com.mrtovo.entity.reference.StatutFacture;
import com.mrtovo.entity.reference.StatutReclamation;
import com.mrtovo.exception.RegleMetierException;
import com.mrtovo.exception.RessourceIntrouvableException;
import com.mrtovo.repository.achat.FactureRepository;
import com.mrtovo.repository.achat.ReclamationRepository;
import com.mrtovo.security.Roles;
import com.mrtovo.security.UtilisateurConnecte;
import com.mrtovo.service.ReferenceService;
import com.mrtovo.service.TraceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Contrôle de la facture avant paiement : la marchandise commandée est arrivée, la facture existe,
 * elle correspond à ce qui a été commandé et reçu, et aucune réclamation n'est ouverte.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class FactureService {

    /** Résultat d'une vérification avant paiement. */
    public record Controle(String libelle, boolean ok, String detail) {
    }

    private final FactureRepository factureRepository;
    private final ReclamationRepository reclamationRepository;
    private final CommandeService commandeService;
    private final ParametreAchatService parametres;
    private final ReferenceService references;
    private final TraceService traceService;
    private final AchatNotifier notifier;

    @Transactional(readOnly = true)
    public Optional<Facture> parBonCommande(Integer idBonCommande) {
        return factureRepository.findByBonCommandeId(idBonCommande);
    }

    @Transactional(readOnly = true)
    public List<Facture> lister() {
        return factureRepository.findAllByOrderByDateSaisieDesc();
    }

    @Transactional(readOnly = true)
    public Facture trouver(Integer id) {
        return factureRepository.findById(id).orElseThrow(() -> new RessourceIntrouvableException("Facture introuvable"));
    }

    public Facture enregistrer(Integer idBonCommande, FactureForm f, UtilisateurConnecte u) {
        BonCommande bc = commandeService.trouver(idBonCommande);
        if (f.getNumeroFacture() == null || f.getNumeroFacture().isBlank()) {
            throw new RegleMetierException("Indiquez le numéro de la facture");
        }
        if (f.getMontant() == null || f.getMontant().signum() <= 0) {
            throw new RegleMetierException("Indiquez le montant de la facture");
        }
        if (f.getDateFacture() == null || f.getDateFacture().isAfter(LocalDate.now())) {
            throw new RegleMetierException("La date de la facture est obligatoire et ne peut pas être dans le futur");
        }
        Facture facture = factureRepository.findByBonCommandeId(idBonCommande).orElse(null);
        String ancien = null;
        if (facture == null) {
            facture = new Facture();
            facture.setBonCommande(bc);
            facture.setStatut(references.parLibelle(StatutFacture.class, StatutFacture.ENREGISTREE));
        } else if (facture.reglementCommence()) {
            throw new RegleMetierException("Le règlement de la facture est commencé : elle ne peut plus être modifiée");
        } else {
            ancien = facture.getStatut().getLibelle();
        }
        facture.setNumeroFacture(f.getNumeroFacture().trim());
        facture.setDateFacture(f.getDateFacture());
        facture.setMontant(f.getMontant());
        factureRepository.save(facture);
        traceService.tracer(HistoriqueStatut.FACTURE, facture.getId(), ancien, StatutFacture.ENREGISTREE, u,
                "Facture " + facture.getNumeroFacture() + " enregistrée pour " + bc.getNumero());
        appliquerControle(facture, u);
        return facture;
    }

    /** Relance le contrôle (par exemple après une réception ou la clôture d'une réclamation). */
    public void recontroler(Integer idFacture, UtilisateurConnecte u) {
        Facture f = trouver(idFacture);
        if (f.reglementCommence()) {
            throw new RegleMetierException("Le règlement de la facture est commencé");
        }
        appliquerControle(f, u);
    }

    /** Avoir émis par le fournisseur (remise, retour, réclamation acceptée) : déduit du montant dû. */
    public void enregistrerAvoir(Integer idFacture, String numero, java.math.BigDecimal montant, UtilisateurConnecte u) {
        Facture f = trouver(idFacture);
        if (f.reglementCommence()) {
            throw new RegleMetierException("Le règlement de la facture est commencé : l'avoir ne peut plus être modifié");
        }
        if (numero == null || numero.isBlank()) {
            throw new RegleMetierException("Indiquez le numéro de l'avoir");
        }
        if (montant == null || montant.signum() <= 0 || montant.compareTo(f.getMontant()) > 0) {
            throw new RegleMetierException("Le montant de l'avoir doit être positif et ne peut dépasser le montant de la facture");
        }
        f.setNumeroAvoir(numero.trim());
        f.setMontantAvoir(montant);
        traceService.tracer(HistoriqueStatut.FACTURE, f.getId(), f.getStatut().getLibelle(), f.getStatut().getLibelle(), u,
                "Avoir " + numero.trim() + " de " + montant.toPlainString() + " Ar enregistré (montant net : " + f.montantNet().toPlainString() + " Ar)");
        appliquerControle(f, u);
    }

    /** Remet à jour la facture d'un bon de commande, si elle existe et n'est pas payée. */
    public void recontrolerSiExiste(BonCommande bc, UtilisateurConnecte u) {
        factureRepository.findByBonCommandeId(bc.getId())
                .filter(f -> !f.reglementCommence())
                .ifPresent(f -> appliquerControle(f, u));
    }

    /**
     * Paiement (total ou partiel) : seulement si tous les contrôles passent à l'instant du paiement.
     * Sans montant, le reste dû est réglé en entier. L'avoir du fournisseur est déjà déduit du montant dû.
     */
    public void payer(Integer idFacture, PaiementForm form, UtilisateurConnecte u) {
        if (!u.aRole(Roles.FINANCE)) {
            throw new RegleMetierException("Le paiement est réservé à la finance");
        }
        Facture f = trouver(idFacture);
        if (f.statutEst(StatutFacture.PAYEE)) {
            throw new RegleMetierException("La facture est déjà soldée");
        }
        List<Controle> controles = controler(f.getBonCommande(), f);
        List<String> echecs = controles.stream().filter(c -> !c.ok()).map(c -> c.libelle() + " (" + c.detail() + ")").toList();
        if (!echecs.isEmpty()) {
            if (!f.reglementCommence()) {
                appliquerControle(f, u);
            }
            throw new RegleMetierException("Paiement impossible : " + String.join(" ; ", echecs));
        }
        java.math.BigDecimal reste = f.resteDu();
        java.math.BigDecimal montant = form == null || form.getMontant() == null ? reste : form.getMontant();
        if (montant.signum() <= 0 || montant.compareTo(reste) > 0) {
            throw new RegleMetierException("Le montant payé doit être positif et ne peut dépasser le reste dû (" + reste.toPlainString() + " Ar)");
        }
        String mode = form == null || form.getModePaiement() == null || form.getModePaiement().isBlank() ? "VIREMENT" : form.getModePaiement();
        if (!PaiementFacture.MODES.contains(mode)) {
            throw new RegleMetierException("Mode de paiement invalide");
        }
        LocalDate date = form == null || form.getDatePaiement() == null ? LocalDate.now() : form.getDatePaiement();
        if (date.isAfter(LocalDate.now())) {
            throw new RegleMetierException("La date de paiement ne peut pas être dans le futur");
        }
        PaiementFacture p = new PaiementFacture();
        p.setFacture(f);
        p.setMontant(montant);
        p.setDatePaiement(date);
        p.setModePaiement(mode);
        p.setReference(form == null || form.getReference() == null || form.getReference().isBlank() ? null : form.getReference().trim());
        p.setAuteur(u.getNomComplet());
        f.getPaiements().add(p);

        BonCommande bc = f.getBonCommande();
        boolean solde = montant.compareTo(reste) == 0;
        changerStatut(f, solde ? StatutFacture.PAYEE : StatutFacture.PARTIELLEMENT_PAYEE, u,
                "Paiement de " + montant.toPlainString() + " Ar à " + bc.getFournisseur().getNom() + " (" + p.getLibelleMode() + ")"
                        + (solde ? " — facture soldée" : " — reste " + reste.subtract(montant).toPlainString() + " Ar"));
        if (solde) {
            f.setDatePaiement(LocalDateTime.now());
            commandeService.changerStatut(bc, StatutBonCommande.PAYE, u, "Facture " + f.getNumeroFacture() + " soldée");
            notifier.serviceAchats(u, "Facture " + f.getNumeroFacture() + " du bon de commande " + bc.getNumero() + " soldée.",
                    "/achats/commandes/" + bc.getId());
        }
    }

    /** Les quatre vérifications, sans rien modifier. {@code facture} peut être null (pas encore de facture). */
    @Transactional(readOnly = true)
    public List<Controle> controler(BonCommande bc, Facture facture) {
        List<Controle> controles = new ArrayList<>();
        boolean arrive = bc.statutEst(StatutBonCommande.RECU) || bc.statutEst(StatutBonCommande.PAYE);
        int reliquat = bc.getLignes().stream().mapToInt(l -> l.reliquat() + l.getQuantiteQuarantaine()).sum();
        controles.add(new Controle("La marchandise commandée est arrivée", arrive,
                arrive ? "toutes les lignes sont reçues" : "il reste " + reliquat + " produit(s) à livrer ou en quarantaine"));
        controles.add(new Controle("Une facture existe", facture != null,
                facture != null ? "facture " + facture.getNumeroFacture() : "aucune facture enregistrée"));
        if (facture != null) {
            boolean egal = facture.montantNet().compareTo(bc.montantDu()) == 0;
            controles.add(new Controle("La facture correspond à ce qui a été commandé et reçu", egal,
                    "facturé " + facture.getMontant().toPlainString() + " Ar"
                            + (facture.getMontantAvoir().signum() > 0 ? " − avoir " + facture.getMontantAvoir().toPlainString() + " Ar = " + facture.montantNet().toPlainString() + " Ar" : "")
                            + ", dû " + bc.montantDu().toPlainString() + " Ar"));
        } else {
            controles.add(new Controle("La facture correspond à ce qui a été commandé et reçu", false, "pas de facture à comparer"));
        }
        if (parametres.blocagePaiementReclamation()) {
            boolean ouverte = reclamationRepository.existsByLigneCommandeBonCommandeIdAndStatutLibelleNot(bc.getId(), StatutReclamation.RESOLUE);
            controles.add(new Controle("Aucune réclamation ouverte", !ouverte,
                    ouverte ? "le paiement est bloqué tant que la réclamation n'est pas résolue" : "aucune réclamation en cours"));
        } else {
            controles.add(new Controle("Aucune réclamation ouverte", true, "blocage du paiement désactivé dans les paramètres"));
        }
        return controles;
    }

    private void appliquerControle(Facture f, UtilisateurConnecte u) {
        List<Controle> controles = controler(f.getBonCommande(), f);
        boolean conforme = controles.stream().allMatch(Controle::ok);
        f.setResultatControle(String.join("\n", controles.stream()
                .map(c -> (c.ok() ? "✔ " : "✘ ") + c.libelle() + " : " + c.detail()).toList()));
        String cible = conforme ? StatutFacture.CONFORME : StatutFacture.NON_CONFORME;
        if (!f.getStatut().getLibelle().equals(cible)) {
            changerStatut(f, cible, u, conforme ? "Tous les contrôles sont passés : prête pour le paiement"
                    : "Contrôle non conforme : " + controles.stream().filter(c -> !c.ok()).map(Controle::libelle).toList());
        }
    }

    private void changerStatut(Facture f, String nouveau, UtilisateurConnecte u, String commentaire) {
        String ancien = f.getStatut().getLibelle();
        f.setStatut(references.parLibelle(StatutFacture.class, nouveau));
        traceService.tracer(HistoriqueStatut.FACTURE, f.getId(), ancien, nouveau, u, commentaire);
    }
}
