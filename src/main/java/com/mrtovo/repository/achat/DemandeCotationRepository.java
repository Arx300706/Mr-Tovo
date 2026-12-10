package com.mrtovo.repository.achat;

import com.mrtovo.entity.achat.DemandeCotation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DemandeCotationRepository extends JpaRepository<DemandeCotation, Integer> {

    List<DemandeCotation> findByDemandeIdOrderByDateEnvoiAscIdAsc(Integer idDemande);

    boolean existsByDemandeIdAndFournisseurId(Integer idDemande, Integer idFournisseur);
}
