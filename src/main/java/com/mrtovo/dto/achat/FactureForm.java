package com.mrtovo.dto.achat;

import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class FactureForm {

    private String numeroFacture;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate dateFacture = LocalDate.now();

    private BigDecimal montant;
}
