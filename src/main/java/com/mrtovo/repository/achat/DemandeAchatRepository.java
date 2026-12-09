package com.mrtovo.repository.achat;

import com.mrtovo.entity.achat.*;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DemandeAchatRepository extends JpaRepository<DemandeAchat, Integer> {

    List<DemandeAchat> findAllByOrderByDateCreationDesc();

    List<DemandeAchat> findByStatutLibelleOrderByDateCreationDesc(String statut);

    List<DemandeAchat> findByStatutLibelleInOrderByDateCreationDesc(List<String> statuts);

    List<DemandeAchat> findByDemandeurIdOrderByDateCreationDesc(Integer idDemandeur);

    long countByStatutLibelle(String statut);

    long countByStatutLibelleIn(List<String> statuts);
}
