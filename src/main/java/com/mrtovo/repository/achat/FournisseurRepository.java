package com.mrtovo.repository.achat;

import com.mrtovo.entity.achat.*;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FournisseurRepository extends JpaRepository<Fournisseur, Integer> {

    List<Fournisseur> findAllByOrderByNomAsc();

    List<Fournisseur> findByEstActifTrueOrderByNomAsc();

    boolean existsByNomIgnoreCase(String nom);

    java.util.Optional<Fournisseur> findByEmailIgnoreCase(String email);
}
