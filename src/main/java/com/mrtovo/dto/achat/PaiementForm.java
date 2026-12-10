package com.mrtovo.dto.achat;

import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Règlement d'une facture : montant (vide = tout le reste dû), date, mode et référence (virement, chèque…). */
@Data
public class PaiementForm {

    private BigDecimal montant;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate datePaiement;

    private String modePaiement = "VIREMENT";

    private String reference;
}
