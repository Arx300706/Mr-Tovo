package com.mrtovo.service.achat;

import com.mrtovo.dto.achat.ParametresAchatForm;
import com.mrtovo.entity.achat.ParametreAchat;
import com.mrtovo.exception.RegleMetierException;
import com.mrtovo.repository.achat.ParametreAchatRepository;
import com.mrtovo.security.Roles;
import com.mrtovo.security.UtilisateurConnecte;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Paramètres du workflow d'achat : seuil de validation, écarts entre fournisseurs, priorités. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ParametreAchatService {

    private static final Map<String, String> DEFAUTS = Map.of(
            ParametreAchat.SEUIL_VALIDATION, "100000",
            ParametreAchat.NB_MIN_FOURNISSEURS, "3",
            ParametreAchat.ECART_PRIX_PCT, "5",
            ParametreAchat.ECART_LIVRAISON_JOURS, "3",
            ParametreAchat.ECART_PAIEMENT_JOURS, "7",
            ParametreAchat.ORDRE_PRIORITE, "PRIX,LIVRAISON,PAIEMENT",
            ParametreAchat.BLOCAGE_PAIEMENT_RECLAMATION, "true",
            ParametreAchat.POIDS_PRIX, "50",
            ParametreAchat.POIDS_LIVRAISON, "30",
            ParametreAchat.POIDS_PAIEMENT, "20");

    private final ParametreAchatRepository repository;

    public String valeur(String cle) {
        return repository.findById(cle).map(ParametreAchat::getValeur).orElse(DEFAUTS.get(cle));
    }

    public BigDecimal seuilValidation() {
        return new BigDecimal(valeur(ParametreAchat.SEUIL_VALIDATION));
    }

    public int nbMinFournisseurs() {
        return Integer.parseInt(valeur(ParametreAchat.NB_MIN_FOURNISSEURS));
    }

    public boolean blocagePaiementReclamation() {
        return Boolean.parseBoolean(valeur(ParametreAchat.BLOCAGE_PAIEMENT_RECLAMATION));
    }

    public SelectionFournisseur.Poids poids() {
        return new SelectionFournisseur.Poids(Integer.parseInt(valeur(ParametreAchat.POIDS_PRIX)),
                Integer.parseInt(valeur(ParametreAchat.POIDS_LIVRAISON)),
                Integer.parseInt(valeur(ParametreAchat.POIDS_PAIEMENT)));
    }

    public List<String> ordrePriorite() {
        return SelectionFournisseur.completer(List.of(valeur(ParametreAchat.ORDRE_PRIORITE).split(",")));
    }

    public SelectionFournisseur.Regles regles() {
        return new SelectionFournisseur.Regles(
                new BigDecimal(valeur(ParametreAchat.ECART_PRIX_PCT)),
                Integer.parseInt(valeur(ParametreAchat.ECART_LIVRAISON_JOURS)),
                Integer.parseInt(valeur(ParametreAchat.ECART_PAIEMENT_JOURS)),
                ordrePriorite());
    }

    public List<ParametreAchat> tous() {
        return repository.findAll().stream().sorted((a, b) -> a.getCle().compareTo(b.getCle())).toList();
    }

    public ParametresAchatForm formulaire() {
        ParametresAchatForm f = new ParametresAchatForm();
        f.setSeuilValidation(seuilValidation());
        f.setNbMinFournisseurs(nbMinFournisseurs());
        f.setEcartPrixPct(regles().ecartPrixPct());
        f.setEcartLivraisonJours(regles().ecartLivraison());
        f.setEcartPaiementJours(regles().ecartPaiement());
        List<String> ordre = ordrePriorite();
        f.setPriorite1(ordre.get(0));
        f.setPriorite2(ordre.get(1));
        f.setPriorite3(ordre.get(2));
        f.setBlocagePaiementReclamation(blocagePaiementReclamation());
        f.setPoidsPrix(poids().prix());
        f.setPoidsLivraison(poids().livraison());
        f.setPoidsPaiement(poids().paiement());
        return f;
    }

    /** Réservé à la direction financière (et à la direction générale). */
    @Transactional
    public void modifier(ParametresAchatForm f, UtilisateurConnecte u) {
        if (!u.aRole(Roles.DAF) && !u.aRole(Roles.DIRECTEUR)) {
            throw new RegleMetierException("Seule la direction financière peut modifier ces paramètres");
        }
        Set<String> priorites = new HashSet<>(List.of(f.getPriorite1(), f.getPriorite2(), f.getPriorite3()));
        if (priorites.size() != 3 || !priorites.containsAll(SelectionFournisseur.ORDRE_PAR_DEFAUT)) {
            throw new RegleMetierException("L'ordre de priorité doit contenir une seule fois chaque critère : prix, livraison, paiement");
        }
        if (f.getPoidsPrix() + f.getPoidsLivraison() + f.getPoidsPaiement() != 100) {
            throw new RegleMetierException("Les trois pondérations du score doivent faire 100 % au total");
        }
        ecrire(ParametreAchat.POIDS_PRIX, String.valueOf(f.getPoidsPrix()));
        ecrire(ParametreAchat.POIDS_LIVRAISON, String.valueOf(f.getPoidsLivraison()));
        ecrire(ParametreAchat.POIDS_PAIEMENT, String.valueOf(f.getPoidsPaiement()));
        ecrire(ParametreAchat.SEUIL_VALIDATION, f.getSeuilValidation().stripTrailingZeros().toPlainString());
        ecrire(ParametreAchat.NB_MIN_FOURNISSEURS, String.valueOf(f.getNbMinFournisseurs()));
        ecrire(ParametreAchat.ECART_PRIX_PCT, f.getEcartPrixPct().stripTrailingZeros().toPlainString());
        ecrire(ParametreAchat.ECART_LIVRAISON_JOURS, String.valueOf(f.getEcartLivraisonJours()));
        ecrire(ParametreAchat.ECART_PAIEMENT_JOURS, String.valueOf(f.getEcartPaiementJours()));
        ecrire(ParametreAchat.ORDRE_PRIORITE, f.getPriorite1() + "," + f.getPriorite2() + "," + f.getPriorite3());
        ecrire(ParametreAchat.BLOCAGE_PAIEMENT_RECLAMATION, String.valueOf(f.isBlocagePaiementReclamation()));
    }

    private void ecrire(String cle, String valeur) {
        ParametreAchat p = repository.findById(cle).orElseGet(() -> {
            ParametreAchat nouveau = new ParametreAchat();
            nouveau.setCle(cle);
            return nouveau;
        });
        p.setValeur(valeur);
        repository.save(p);
    }
}
