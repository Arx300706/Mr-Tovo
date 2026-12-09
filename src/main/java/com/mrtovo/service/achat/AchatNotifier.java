package com.mrtovo.service.achat;

import com.mrtovo.entity.Departement;
import com.mrtovo.entity.Employe;
import com.mrtovo.entity.achat.DemandeAchat;
import com.mrtovo.repository.EmployeRepository;
import com.mrtovo.security.UtilisateurConnecte;
import com.mrtovo.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** Envoie les notifications du workflow d'achat aux bonnes personnes (jamais à l'auteur de l'action). */
@Component
@RequiredArgsConstructor
public class AchatNotifier {

    private final EmployeRepository employeRepository;
    private final NotificationService notificationService;

    @Transactional
    public void serviceAchats(UtilisateurConnecte auteur, String message, String lien) {
        envoyer(auteur, employeRepository.findByCodeDepartement(Departement.CODE_ACHATS), message, lien);
    }

    /** Chefs comptables, directeurs financiers et direction : tous peuvent valider sous le seuil. */
    @Transactional
    public void validateursSousSeuil(UtilisateurConnecte auteur, String message, String lien) {
        envoyer(auteur, Stream.of(employeRepository.findChefsComptables(), employeRepository.findDirecteursFinanciers(),
                employeRepository.findDirecteurs()).flatMap(List::stream).toList(), message, lien);
    }

    @Transactional
    public void validateursAuDessusSeuil(UtilisateurConnecte auteur, String message, String lien) {
        envoyer(auteur, Stream.of(employeRepository.findDirecteursFinanciers(),
                employeRepository.findDirecteurs()).flatMap(List::stream).toList(), message, lien);
    }

    @Transactional
    public void direction(UtilisateurConnecte auteur, String message, String lien) {
        envoyer(auteur, employeRepository.findDirecteurs(), message, lien);
    }

    @Transactional
    public void employe(UtilisateurConnecte auteur, Employe destinataire, String message, String lien) {
        envoyer(auteur, destinataire == null ? List.of() : List.of(destinataire), message, lien);
    }

    /** Supérieur hiérarchique du demandeur : manager du département, ou direction si le demandeur est ce manager. */
    @Transactional
    public void superieur(UtilisateurConnecte auteur, DemandeAchat demande, String message, String lien) {
        Employe manager = demande.getDepartement().getManagerActuel();
        if (manager == null || manager.getId().equals(demande.getDemandeur().getId())) {
            direction(auteur, message, lien);
        } else {
            employe(auteur, manager, message, lien);
        }
    }

    private void envoyer(UtilisateurConnecte auteur, List<Employe> destinataires, String message, String lien) {
        Map<Integer, Employe> uniques = new LinkedHashMap<>();
        destinataires.forEach(e -> uniques.putIfAbsent(e.getId(), e));
        uniques.values().stream()
                .filter(e -> auteur == null || !e.getId().equals(auteur.getId()))
                .forEach(e -> notificationService.notifierEmploye(e, message, lien));
    }
}
