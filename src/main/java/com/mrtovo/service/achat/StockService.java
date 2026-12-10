package com.mrtovo.service.achat;

import com.mrtovo.dto.achat.ArticleForm;
import com.mrtovo.entity.achat.Article;
import com.mrtovo.entity.achat.MouvementStock;
import com.mrtovo.exception.RegleMetierException;
import com.mrtovo.exception.RessourceIntrouvableException;
import com.mrtovo.repository.achat.ArticleRepository;
import com.mrtovo.repository.achat.MouvementStockRepository;
import com.mrtovo.security.UtilisateurConnecte;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Stock en temps réel : deux stocks par article (utilisable et quarantaine) et un journal des mouvements. */
@Service
@RequiredArgsConstructor
@Transactional
public class StockService {

    public static final String ENTREE_INITIALE = "ENTREE_INITIALE";
    public static final String ENTREE_MANUELLE = "ENTREE_MANUELLE";
    public static final String SORTIE_DEMANDE = "SORTIE_DEMANDE";
    public static final String RETOUR_STOCK = "RETOUR_STOCK";
    public static final String ENTREE_RECEPTION = "ENTREE_RECEPTION";
    public static final String ENTREE_QUARANTAINE = "ENTREE_QUARANTAINE";
    public static final String LIBERATION = "LIBERATION";
    public static final String RETOUR_FOURNISSEUR = "RETOUR_FOURNISSEUR";

    private final com.mrtovo.repository.achat.CategorieArticleRepository categorieRepository;
    private final ArticleRepository articleRepository;
    private final MouvementStockRepository mouvementRepository;

    @Transactional(readOnly = true)
    public List<Article> articles() {
        return articleRepository.findAllByOrderByLibelleAsc();
    }

    @Transactional(readOnly = true)
    public List<MouvementStock> journal() {
        return mouvementRepository.findTop40ByOrderByDateDescIdDesc();
    }

    public Article creer(ArticleForm f, UtilisateurConnecte u) {
        String code = f.getCode().trim().toUpperCase();
        if (articleRepository.existsByCodeIgnoreCase(code)) {
            throw new RegleMetierException("Le code « " + code + " » existe déjà");
        }
        Article a = new Article();
        a.setCode(code);
        a.setLibelle(f.getLibelle().trim());
        a.setUnite(f.getUnite().trim());
        a.setEstMatierePremiere(f.isEstMatierePremiere());
        if (f.getIdCategorie() != null) {
            a.setCategorie(categorieRepository.findById(f.getIdCategorie())
                    .orElseThrow(() -> new RegleMetierException("Catégorie introuvable")));
        }
        articleRepository.save(a);
        if (f.getStockInitial() != null && f.getStockInitial() > 0) {
            mouvement(a.getId(), MouvementStock.UTILISABLE, f.getStockInitial(), ENTREE_INITIALE, "Création de l'article", u);
        }
        return a;
    }

    /** Entrée en stock hors réception (inventaire, don, report…). */
    public void entrer(Integer idArticle, int quantite, String motif, UtilisateurConnecte u) {
        if (quantite <= 0) {
            throw new RegleMetierException("La quantité entrée doit être positive");
        }
        mouvement(idArticle, MouvementStock.UTILISABLE, quantite, ENTREE_MANUELLE,
                motif == null || motif.isBlank() ? "Entrée manuelle" : motif.trim(), u);
    }

    /**
     * Applique un mouvement (positif = entrée, négatif = sortie) sur l'un des deux stocks de l'article.
     * La ligne de l'article est verrouillée pendant la transaction ; le stock ne peut jamais devenir négatif.
     */
    public void mouvement(Integer idArticle, String stock, int delta, String type, String reference, UtilisateurConnecte u) {
        if (delta == 0) {
            return;
        }
        Article a = articleRepository.verrouiller(idArticle)
                .orElseThrow(() -> new RessourceIntrouvableException("Article introuvable"));
        boolean utilisable = MouvementStock.UTILISABLE.equals(stock);
        int actuel = utilisable ? a.getQuantiteUtilisable() : a.getQuantiteQuarantaine();
        if (actuel + delta < 0) {
            throw new RegleMetierException("Stock " + (utilisable ? "utilisable" : "en quarantaine") + " insuffisant pour « "
                    + a.getLibelle() + " » : " + actuel + " disponible(s), " + (-delta) + " demandé(s)");
        }
        if (utilisable) {
            a.setQuantiteUtilisable(actuel + delta);
        } else {
            a.setQuantiteQuarantaine(actuel + delta);
        }
        MouvementStock m = new MouvementStock();
        m.setArticle(a);
        m.setStock(stock);
        m.setQuantite(delta);
        m.setType(type);
        m.setReference(reference);
        m.setAuteur(u == null ? "Système" : u.getNomComplet());
        mouvementRepository.save(m);
    }
}
