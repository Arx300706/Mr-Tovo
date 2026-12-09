package com.mrtovo.repository.achat;

import com.mrtovo.entity.achat.*;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BonCommandeRepository extends JpaRepository<BonCommande, Integer> {

    List<BonCommande> findAllByOrderByDateEmissionDesc();

    List<BonCommande> findByStatutLibelleInOrderByDateEmissionDesc(List<String> statuts);

    Optional<BonCommande> findByDemandeId(Integer idDemande);

    long countByStatutLibelleIn(List<String> statuts);
}
