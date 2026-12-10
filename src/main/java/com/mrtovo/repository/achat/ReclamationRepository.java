package com.mrtovo.repository.achat;

import com.mrtovo.entity.achat.*;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ReclamationRepository extends JpaRepository<Reclamation, Integer> {

    List<Reclamation> findAllByOrderByDateCreationDesc();

    List<Reclamation> findByStatutLibelleOrderByDateCreationDesc(String statut);

    List<Reclamation> findByLigneCommandeBonCommandeIdOrderByDateCreationDesc(Integer idBonCommande);

    List<Reclamation> findByLigneCommandeBonCommandeFournisseurIdOrderByDateCreationDesc(Integer idFournisseur);

    long countByLigneCommandeBonCommandeFournisseurIdAndStatutLibelleAndReponseFournisseurIsNull(Integer idFournisseur, String statut);

    long countByStatutLibelle(String statut);

    boolean existsByLigneCommandeBonCommandeIdAndStatutLibelle(Integer idBonCommande, String statut);
}
