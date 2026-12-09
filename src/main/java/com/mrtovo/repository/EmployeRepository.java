package com.mrtovo.repository;

import com.mrtovo.entity.Employe;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface EmployeRepository extends JpaRepository<Employe, Integer> {

    @Query("select e from Employe e left join fetch e.posteActuel p left join fetch p.departement where e.matricule = :matricule")
    Optional<Employe> findByMatricule(String matricule);

    boolean existsByMatricule(String matricule);

    /** Employés d'un département (par code), pour les notifications du workflow d'achat. */
    @Query("select e from Employe e where e.posteActuel.departement.code = :code")
    List<Employe> findByCodeDepartement(String code);

    @Query("select e from Employe e where e.posteActuel.estChefComptable = true")
    List<Employe> findChefsComptables();

    @Query("select e from Employe e where e.posteActuel.estDirecteur = true")
    List<Employe> findDirecteurs();

    /** Directeurs financiers : managers du département Finance. */
    @Query("select e from Employe e where e.posteActuel.estManager = true and e.posteActuel.departement.code = 'FIN'")
    List<Employe> findDirecteursFinanciers();
}
