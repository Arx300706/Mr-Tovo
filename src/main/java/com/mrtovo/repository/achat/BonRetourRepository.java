package com.mrtovo.repository.achat;

import com.mrtovo.entity.achat.*;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BonRetourRepository extends JpaRepository<BonRetour, Integer> {

    List<BonRetour> findByLigneCommandeBonCommandeIdOrderByDateCreationDescIdDesc(Integer idBonCommande);
}
