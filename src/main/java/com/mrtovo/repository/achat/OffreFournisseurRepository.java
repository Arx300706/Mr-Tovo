package com.mrtovo.repository.achat;

import com.mrtovo.entity.achat.*;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OffreFournisseurRepository extends JpaRepository<OffreFournisseur, Integer> {

    List<OffreFournisseur> findByDemandeIdOrderByDateSaisieAscIdAsc(Integer idDemande);

    List<OffreFournisseur> findByFournisseurIdOrderByDateSaisieDesc(Integer idFournisseur);

    boolean existsByDemandeIdAndFournisseurId(Integer idDemande, Integer idFournisseur);
}
