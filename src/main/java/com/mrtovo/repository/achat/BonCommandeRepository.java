package com.mrtovo.repository.achat;

import com.mrtovo.entity.achat.*;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BonCommandeRepository extends JpaRepository<BonCommande, Integer> {

    List<BonCommande> findAllByOrderByDateEmissionDesc();

    List<BonCommande> findByStatutLibelleInOrderByDateEmissionDesc(List<String> statuts);

    Optional<BonCommande> findByDemandeId(Integer idDemande);

    List<BonCommande> findByFournisseurIdOrderByDateEmissionDesc(Integer idFournisseur);

    long countByFournisseurIdAndStatutLibelleAndConfirmationFournisseur(Integer idFournisseur, String statut, String confirmation);

    long countByStatutLibelleIn(List<String> statuts);
}
