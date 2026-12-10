package com.mrtovo.service.achat;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.mrtovo.entity.achat.Fournisseur;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Met en forme la facture proforma d'un fournisseur en PDF, à partir des données de son offre.
 * La proforma n'est qu'une offre chiffrée : ce n'est pas une facture définitive et elle ne déclenche aucun paiement.
 */
@Service
public class ProformaPdfService {

    /** Une ligne de l'offre : article, quantités et prix. */
    public record Ligne(String designation, String unite, int quantiteDemandee, Integer quantiteDisponible, BigDecimal prixUnitaire) {
        public BigDecimal montant() {
            return prixUnitaire.multiply(BigDecimal.valueOf(quantiteDemandee));
        }
    }

    /** Toutes les données imprimées sur la proforma. */
    public record Proforma(String numero, LocalDate date, String referenceCotation, String objet, LocalDate livraisonSouhaitee,
                           Fournisseur fournisseur, List<Ligne> lignes, BigDecimal total, int delaiLivraison, int delaiPaiement,
                           Integer validiteJours, String conditions) {
    }

    private static final DateTimeFormatter FORMAT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    /** Séparateurs fixes : la police du PDF ne sait pas afficher les espaces insécables de la locale. */
    private static final DecimalFormat FORMAT_MONTANT = new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(Locale.US));
    private static final Color GRIS = new Color(0xEE, 0xEE, 0xEE);

    public byte[] generer(Proforma p) {
        Font titre = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 20);
        Font section = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11);
        Font gras = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10);
        Font texte = FontFactory.getFont(FontFactory.HELVETICA, 10);
        Font petit = FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 8.5f);

        ByteArrayOutputStream sortie = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 45, 45, 45, 45);
        try {
            PdfWriter.getInstance(document, sortie);
            document.open();

            Paragraph entete = new Paragraph("FACTURE PROFORMA", titre);
            entete.setAlignment(Element.ALIGN_CENTER);
            document.add(entete);
            Paragraph sous = new Paragraph("Offre commerciale : ce document n'est pas une facture définitive et ne vaut pas demande de paiement.", petit);
            sous.setAlignment(Element.ALIGN_CENTER);
            sous.setSpacingAfter(14);
            document.add(sous);

            PdfPTable references = new PdfPTable(new float[]{1, 1, 1});
            references.setWidthPercentage(100);
            references.setSpacingAfter(12);
            references.addCell(cellule("N° de proforma", p.numero(), gras, texte));
            references.addCell(cellule("Date de création", p.date().format(FORMAT_DATE), gras, texte));
            references.addCell(cellule("Demande de cotation", p.referenceCotation(), gras, texte));
            document.add(references);

            PdfPTable parties = new PdfPTable(new float[]{1, 1});
            parties.setWidthPercentage(100);
            parties.setSpacingAfter(12);
            Fournisseur f = p.fournisseur();
            parties.addCell(partie("Fournisseur", f.getNom(), List.of(
                    ligne("Adresse", f.getAdresse()), ligne("E-mail", f.getEmail()), ligne("Téléphone", f.getTelephone())), section, texte));
            parties.addCell(partie("Client", "Mr Tovo", List.of(
                    ligne("Service", "Achats et Approvisionnement"), ligne("Objet", p.objet()),
                    ligne("Livraison souhaitée", p.livraisonSouhaitee() == null ? null : p.livraisonSouhaitee().format(FORMAT_DATE))), section, texte));
            document.add(parties);

            document.add(new Paragraph("Articles proposés", section));
            PdfPTable tableau = new PdfPTable(new float[]{4.2f, 1.3f, 1.4f, 1.8f, 2f});
            tableau.setWidthPercentage(100);
            tableau.setSpacingBefore(4);
            tableau.setSpacingAfter(8);
            for (String h : new String[]{"Article", "Qté demandée", "Qté disponible", "Prix unitaire (Ar)", "Montant (Ar)"}) {
                PdfPCell c = new PdfPCell(new Phrase(h, gras));
                c.setBackgroundColor(GRIS);
                c.setPadding(5);
                c.setHorizontalAlignment(h.equals("Article") ? Element.ALIGN_LEFT : Element.ALIGN_RIGHT);
                tableau.addCell(c);
            }
            for (Ligne l : p.lignes()) {
                tableau.addCell(texteCell(l.designation(), texte, Element.ALIGN_LEFT));
                tableau.addCell(texteCell(l.quantiteDemandee() + " " + l.unite(), texte, Element.ALIGN_RIGHT));
                tableau.addCell(texteCell(l.quantiteDisponible() == null ? "-" : String.valueOf(l.quantiteDisponible()), texte, Element.ALIGN_RIGHT));
                tableau.addCell(texteCell(montant(l.prixUnitaire()), texte, Element.ALIGN_RIGHT));
                tableau.addCell(texteCell(montant(l.montant()), texte, Element.ALIGN_RIGHT));
            }
            PdfPCell libelleTotal = new PdfPCell(new Phrase("MONTANT TOTAL DE L'OFFRE", gras));
            libelleTotal.setColspan(4);
            libelleTotal.setPadding(6);
            libelleTotal.setHorizontalAlignment(Element.ALIGN_RIGHT);
            libelleTotal.setBackgroundColor(GRIS);
            tableau.addCell(libelleTotal);
            PdfPCell valeurTotal = new PdfPCell(new Phrase(montant(p.total()) + " Ar", gras));
            valeurTotal.setPadding(6);
            valeurTotal.setHorizontalAlignment(Element.ALIGN_RIGHT);
            valeurTotal.setBackgroundColor(GRIS);
            tableau.addCell(valeurTotal);
            document.add(tableau);

            document.add(new Paragraph("Conditions commerciales", section));
            PdfPTable conditions = new PdfPTable(new float[]{1.6f, 4f});
            conditions.setWidthPercentage(100);
            conditions.setSpacingBefore(4);
            conditions.setSpacingAfter(10);
            condition(conditions, "Délai de livraison", p.delaiLivraison() + " jour(s)", gras, texte);
            condition(conditions, "Délai de paiement", p.delaiPaiement() == 0 ? "Paiement comptant" : p.delaiPaiement() + " jour(s)", gras, texte);
            condition(conditions, "Validité de l'offre", p.validiteJours() == null ? "Non précisée"
                    : p.validiteJours() + " jour(s) à compter du " + p.date().format(FORMAT_DATE)
                    + " (jusqu'au " + p.date().plusDays(p.validiteJours()).format(FORMAT_DATE) + ")", gras, texte);
            condition(conditions, "Conditions et observations", p.conditions() == null || p.conditions().isBlank() ? "Aucune" : p.conditions().trim(), gras, texte);
            document.add(conditions);

            Paragraph avis = new Paragraph("Cette facture proforma est établie à titre d'offre de prix en réponse à la demande de cotation "
                    + p.referenceCotation() + ". Elle n'engage aucun paiement : seule la facture définitive, émise après réception de la "
                    + "marchandise, pourra être réglée.", petit);
            avis.setSpacingBefore(6);
            document.add(avis);
        } catch (DocumentException e) {
            throw new IllegalStateException("Impossible de générer la facture proforma", e);
        } finally {
            document.close();
        }
        return sortie.toByteArray();
    }

    private static String ligne(String libelle, String valeur) {
        return valeur == null || valeur.isBlank() ? null : libelle + " : " + valeur;
    }

    private static PdfPCell partie(String role, String nom, List<String> lignes, Font section, Font texte) {
        PdfPCell c = new PdfPCell();
        c.setPadding(8);
        c.addElement(new Paragraph(role, section));
        c.addElement(new Paragraph(nom, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10)));
        lignes.stream().filter(java.util.Objects::nonNull).forEach(l -> c.addElement(new Paragraph(l, texte)));
        return c;
    }

    private static PdfPCell cellule(String libelle, String valeur, Font gras, Font texte) {
        PdfPCell c = new PdfPCell();
        c.setPadding(6);
        c.addElement(new Paragraph(libelle, gras));
        c.addElement(new Paragraph(valeur, texte));
        return c;
    }

    private static void condition(PdfPTable table, String libelle, String valeur, Font gras, Font texte) {
        PdfPCell gauche = new PdfPCell(new Phrase(libelle, gras));
        gauche.setPadding(5);
        gauche.setBackgroundColor(GRIS);
        PdfPCell droite = new PdfPCell(new Phrase(valeur, texte));
        droite.setPadding(5);
        table.addCell(gauche);
        table.addCell(droite);
    }

    private static PdfPCell texteCell(String valeur, Font texte, int alignement) {
        PdfPCell c = new PdfPCell(new Phrase(valeur, texte));
        c.setPadding(5);
        c.setHorizontalAlignment(alignement);
        return c;
    }

    private static String montant(BigDecimal m) {
        return FORMAT_MONTANT.format(m);
    }
}
