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
        return repository.save(fournisseur);
    }

    public void basculerActif(Integer id) {
        Fournisseur f = repository.findById(id).orElseThrow(() -> new RessourceIntrouvableException("Fournisseur introuvable"));
        f.setEstActif(!f.isEstActif());
    }

    private static String vide(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
