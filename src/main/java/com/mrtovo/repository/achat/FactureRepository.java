package com.mrtovo.repository.achat;

import com.mrtovo.entity.achat.*;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FactureRepository extends JpaRepository<Facture, Integer> {

    Optional<Facture> findByBonCommandeId(Integer idBonCommande);

    List<Facture> findAllByOrderByDateSaisieDesc();

    long countByStatutLibelle(String statut);
}
