package com.mrtovo.service.achat;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Envoi d'e-mails aux fournisseurs. Le serveur de messagerie se configure avec spring.mail.host
 * (voir application.properties) ; sans configuration, le message n'est pas envoyé et le statut
 * NON_CONFIGURE est enregistré pour que l'utilisateur le sache.
 */
@Service
@Slf4j
public class EmailService {

    public static final String ENVOYE = "ENVOYE";
    public static final String NON_CONFIGURE = "NON_CONFIGURE";
    public static final String SANS_ADRESSE = "SANS_ADRESSE";
    public static final String ECHEC = "ECHEC";

    private final ObjectProvider<JavaMailSender> expediteur;
    private final String adresseExpediteur;

    public EmailService(ObjectProvider<JavaMailSender> expediteur,
                        @Value("${app.mail.expediteur:achats@mrtovo.mg}") String adresseExpediteur) {
        this.expediteur = expediteur;
        this.adresseExpediteur = adresseExpediteur;
    }

    /** Renvoie le statut d'envoi à enregistrer (ENVOYE, NON_CONFIGURE, SANS_ADRESSE ou ECHEC). */
    public String envoyer(String destinataire, String sujet, String corps) {
        if (destinataire == null || destinataire.isBlank()) {
            return SANS_ADRESSE;
        }
        JavaMailSender sender = expediteur.getIfAvailable();
        if (sender == null) {
            log.warn("E-mail non envoyé (spring.mail.host non configuré) — à : {} — objet : {}", destinataire, sujet);
            return NON_CONFIGURE;
        }
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(adresseExpediteur);
            message.setTo(destinataire);
            message.setSubject(sujet);
            message.setText(corps);
            sender.send(message);
            return ENVOYE;
        } catch (Exception e) {
            log.error("Échec de l'envoi de l'e-mail à {}", destinataire, e);
            return ECHEC;
        }
    }
}
