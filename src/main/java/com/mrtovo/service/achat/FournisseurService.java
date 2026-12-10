package com.mrtovo.service.achat;

import com.mrtovo.dto.achat.FournisseurForm;
import com.mrtovo.entity.achat.Fournisseur;
import com.mrtovo.exception.RegleMetierException;
import com.mrtovo.exception.RessourceIntrouvableException;
import com.mrtovo.repository.achat.FournisseurRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class FournisseurService {

    private final FournisseurRepository repository;
    private final com.mrtovo.repository.achat.CategorieArticleRepository categorieRepository;
    private final org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    @Transactional(readOnly = true)
    public List<Fournisseur> lister() {
        return repository.findAllByOrderByNomAsc();
    }

    public Fournisseur creer(FournisseurForm f) {
        String nom = f.getNom().trim();
        if (repository.existsByNomIgnoreCase(nom)) {
            throw new RegleMetierException("Le fournisseur « " + nom + " » existe déjà");
        }
        Fournisseur fournisseur = new Fournisseur();
        fournisseur.setNom(nom);
        fournisseur.setEmail(vide(f.getEmail()));
        fournisseur.setTelephone(vide(f.getTelephone()));
        fournisseur.setAdresse(vide(f.getAdresse()));
        if (vide(f.getMotDePasse()) != null) {
            if (fournisseur.getEmail() == null) {
                throw new RegleMetierException("Un accès à l'espace fournisseur demande une adresse e-mail (c'est l'identifiant de connexion)");
            }
            if (repository.findByEmailIgnoreCase(fournisseur.getEmail()).isPresent()) {
                throw new RegleMetierException("Cette adresse e-mail est déjà utilisée par un autre fournisseur");
            }
            fournisseur.setMotDePasse(passwordEncoder.encode(f.getMotDePasse().trim()));
        }
        fournisseur.setCategories(categories(f.getIdCategories()));
        return repository.save(fournisseur);
    }

    @Transactional(readOnly = true)
    public List<com.mrtovo.entity.achat.CategorieArticle> categories() {
        return categorieRepository.findAllByOrderByLibelleAsc();
    }

    private java.util.Set<com.mrtovo.entity.achat.CategorieArticle> categories(List<Integer> ids) {
        java.util.Set<com.mrtovo.entity.achat.CategorieArticle> resultat = new java.util.LinkedHashSet<>();
        if (ids != null) {
            ids.stream().filter(java.util.Objects::nonNull).distinct()
                    .forEach(id -> resultat.add(categorieRepository.findById(id)
                            .orElseThrow(() -> new RegleMetierException("Catégorie introuvable"))));
        }
        return resultat;
    }

    /** Remplace les catégories commercialisées par le fournisseur. */
    public void definirCategories(Integer id, List<Integer> idCategories) {
        Fournisseur f = repository.findById(id).orElseThrow(() -> new RessourceIntrouvableException("Fournisseur introuvable"));
        f.setCategories(categories(idCategories));
    }

    /**
     * Fournisseurs actifs compatibles avec la demande : ils commercialisent la catégorie de chaque article
     * à acheter (un article sans catégorie ne limite pas le choix).
     */
    @Transactional(readOnly = true)
    public List<Fournisseur> compatibles(com.mrtovo.entity.achat.DemandeAchat d) {
        java.util.Set<Integer> idsCategories = categoriesRequises(d);
        return repository.findByEstActifTrueOrderByNomAsc().stream().filter(f -> f.couvre(idsCategories)).toList();
    }

    @Transactional(readOnly = true)
    public java.util.Set<Integer> categoriesRequises(com.mrtovo.entity.achat.DemandeAchat d) {
        java.util.Set<Integer> ids = new java.util.LinkedHashSet<>();
        d.getLignes().stream().filter(l -> l.getQuantiteAAcheter() > 0 && l.getArticle().getCategorie() != null)
                .forEach(l -> ids.add(l.getArticle().getCategorie().getId()));
        return ids;
    }

    public void basculerActif(Integer id) {
        Fournisseur f = repository.findById(id).orElseThrow(() -> new RessourceIntrouvableException("Fournisseur introuvable"));
        f.setEstActif(!f.isEstActif());
    }

    private static String vide(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
